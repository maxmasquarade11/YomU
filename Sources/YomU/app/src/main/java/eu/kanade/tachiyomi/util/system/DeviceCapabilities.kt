package eu.kanade.tachiyomi.util.system

import android.app.ActivityManager
import android.content.Context
import androidx.core.content.getSystemService
import java.util.concurrent.Executor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Single place where the app decides how much work it is willing to do in parallel.
 *
 * Values scale with the actual core count, heap ceiling, and total RAM while degrading to
 * conservative limits on low-RAM or <6 GB devices.
 *
 * [init] must be called once from `Application.onCreate`; before that the memory-dependent values
 * fall back to the conservative branch.
 */
object DeviceCapabilities {

    private const val MIB = 1024L * 1024L
    internal const val RAM_6GB_CLASS_BYTES = 5_000L * MIB
    internal const val RAM_8GB_CLASS_BYTES = 7_200L * MIB
    internal const val RAM_12GB_CLASS_BYTES = 10_500L * MIB

    internal data class Profile(
        val readerPageWorkers: Int,
        val coilFetchParallelism: Int,
        val coilDecodeParallelism: Int,
        val tileDecodeThreads: Int,
        val webtoonExtraLayoutScreens: Float,
        val webtoonViewCacheSize: Int,
    )

    /** Logical CPU count. Never below 1, even if the runtime reports something nonsensical. */
    val cpuCount: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

    @Volatile
    private var lowRamDevice = false

    @Volatile
    private var heapSizeMb = 128

    @Volatile
    private var detectedTotalRamBytes = 0L

    @Volatile
    private var profile: Profile = computeProfile(
        isLowRam = false,
        heapSizeMb = 128,
        totalRamBytes = 0L,
        cpuCount = cpuCount,
    )

    fun init(context: Context) {
        val activityManager = context.getSystemService<ActivityManager>() ?: return
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        lowRamDevice = activityManager.isLowRamDevice
        heapSizeMb = activityManager.largeMemoryClass
        detectedTotalRamBytes = memInfo.totalMem
        profile = computeProfile(
            isLowRam = lowRamDevice,
            heapSizeMb = heapSizeMb,
            totalRamBytes = detectedTotalRamBytes,
            cpuCount = cpuCount,
        )
    }

    internal fun computeProfile(
        isLowRam: Boolean,
        heapSizeMb: Int,
        totalRamBytes: Long,
        cpuCount: Int,
    ): Profile {
        val isConstrained = isLowRam ||
            heapSizeMb < 192 ||
            (totalRamBytes in 1L until RAM_6GB_CLASS_BYTES)
        if (isConstrained) {
            return Profile(
                readerPageWorkers = 2,
                coilFetchParallelism = 2,
                coilDecodeParallelism = 1,
                tileDecodeThreads = 1,
                webtoonExtraLayoutScreens = 0.25f,
                webtoonViewCacheSize = 1,
            )
        }
        val is12GbClass = totalRamBytes >= RAM_12GB_CLASS_BYTES
        val is8GbClass = totalRamBytes >= RAM_8GB_CLASS_BYTES
        return when {
            is12GbClass && cpuCount >= 8 -> Profile(
                readerPageWorkers = 3,
                coilFetchParallelism = 6,
                coilDecodeParallelism = 4,
                tileDecodeThreads = 4,
                webtoonExtraLayoutScreens = 1.0f,
                webtoonViewCacheSize = 4,
            )
            is8GbClass && cpuCount >= 6 -> Profile(
                readerPageWorkers = 3,
                coilFetchParallelism = 6,
                coilDecodeParallelism = 3,
                tileDecodeThreads = 4,
                webtoonExtraLayoutScreens = 0.75f,
                webtoonViewCacheSize = 3,
            )
            else -> Profile(
                readerPageWorkers = 2,
                coilFetchParallelism = 4,
                coilDecodeParallelism = 2,
                tileDecodeThreads = 2,
                webtoonExtraLayoutScreens = 0.5f,
                webtoonViewCacheSize = 2,
            )
        }
    }

    internal fun configureForTests(
        isLowRam: Boolean,
        heapSizeMb: Int,
        totalRamBytes: Long,
        cpuCount: Int = this.cpuCount,
    ) {
        lowRamDevice = isLowRam
        this.heapSizeMb = heapSizeMb
        detectedTotalRamBytes = totalRamBytes
        profile = computeProfile(isLowRam, heapSizeMb, totalRamBytes, cpuCount)
    }

    val isLowRam: Boolean get() = lowRamDevice
    val totalRamBytes: Long get() = detectedTotalRamBytes

    val readerPageWorkers: Int
        get() = profile.readerPageWorkers

    val coilFetchParallelism: Int
        get() = profile.coilFetchParallelism

    val coilDecodeParallelism: Int
        get() = profile.coilDecodeParallelism

    val tileDecodeExecutor: Executor by lazy {
        val threads = profile.tileDecodeThreads
        val counter = AtomicInteger()
        ThreadPoolExecutor(
            threads,
            threads,
            KEEP_ALIVE_SECONDS,
            TimeUnit.SECONDS,
            LinkedBlockingQueue(),
        ) { runnable -> Thread(runnable, "TileDecode #${counter.incrementAndGet()}") }
            .apply {
                allowCoreThreadTimeOut(true)
            }
    }

    val webtoonExtraLayoutScreens: Float
        get() = profile.webtoonExtraLayoutScreens

    val webtoonViewCacheSize: Int
        get() = profile.webtoonViewCacheSize

    val pagerOffscreenLimit: Int
        get() = 1

    private const val KEEP_ALIVE_SECONDS = 20L
}
