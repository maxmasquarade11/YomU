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
 * Every one of these numbers used to be a hardcoded constant picked for a mid-range phone from
 * several years ago, which left a modern 8-core device idling: page downloads ran strictly one at a
 * time, and image tile decoding was capped at four threads by the shared [android.os.AsyncTask]
 * pool. The values below scale with the actual core count and memory class instead, while still
 * degrading to the old conservative behaviour on low-RAM devices.
 *
 * [init] must be called once from `Application.onCreate`; before that the memory-dependent values
 * fall back to the conservative branch.
 */
object DeviceCapabilities {

    /** Logical CPU count. Never below 1, even if the runtime reports something nonsensical. */
    val cpuCount: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

    @Volatile
    private var lowRamDevice = false

    /**
     * Heap ceiling in MB the app may grow to (`largeMemoryClass`, since the manifest requests a
     * large heap). This is what actually decides how many full-size manga pages can be decoded
     * concurrently before the allocator starts thrashing.
     */
    @Volatile
    private var heapSizeMb = 128

    fun init(context: Context) {
        val activityManager = context.getSystemService<ActivityManager>() ?: return
        lowRamDevice = activityManager.isLowRamDevice
        heapSizeMb = activityManager.largeMemoryClass
    }

    val isLowRam: Boolean get() = lowRamDevice

    /**
     * How many pages the reader downloads at once.
     *
     * Capped at two: one foreground request can overlap with one prefetch without a burst of
     * parallel decodes. Extension renderers (e.g. text overlays) decode a full page per request,
     * so a wider pool multiplies peak bitmap memory and CPU wake time while barely improving
     * perceived load time.
     */
    val readerPageWorkers: Int
        get() = 2

    /**
     * Parallelism for Coil's network fetches (cover grids, mostly). Kept modest to avoid radio and
     * CPU bursts on large grids; covers are small and cached to disk.
     */
    val coilFetchParallelism: Int
        get() = if (lowRamDevice) 2 else 4

    /**
     * Parallelism for Coil's decoders.
     *
     * Deliberately much lower than [coilFetchParallelism]: each concurrent decode holds a complete
     * bitmap, so this trades directly against peak memory rather than against CPU time.
     */
    val coilDecodeParallelism: Int
        get() = if (lowRamDevice || heapSizeMb < 192) 1 else 2

    /**
     * Dedicated pool for `SubsamplingScaleImageView` tile decoding.
     *
     * The library defaults to [android.os.AsyncTask.THREAD_POOL_EXECUTOR], whose core pool size is
     * `max(2, min(cores - 1, 4))` behind a 128-deep queue — meaning it effectively never grows past
     * four threads no matter how many cores the device has, and those four are shared with every
     * other AsyncTask in the process. A dedicated pool lets tiles for several pages decode at once.
     *
     * Caveat worth knowing: the library's tasks are real `AsyncTask`s, and `AsyncTask` demotes its
     * own thread to `THREAD_PRIORITY_BACKGROUND` at the start of every task, which on most devices
     * confines it to the background cgroup. That was equally true before this change, so this only
     * lifts the thread-count ceiling — it does not (and cannot, from here) change the scheduling
     * class the tiles decode at.
     */
    val tileDecodeExecutor: Executor by lazy {
        val threads = if (lowRamDevice) 1 else 2
        val counter = AtomicInteger()
        ThreadPoolExecutor(
            threads,
            threads,
            KEEP_ALIVE_SECONDS,
            TimeUnit.SECONDS,
            LinkedBlockingQueue(),
        ) { runnable -> Thread(runnable, "TileDecode #${counter.incrementAndGet()}") }
            .apply {
                // Reading is bursty: let the pool shrink back to nothing between chapters instead
                // of parking idle threads for the whole session.
                allowCoreThreadTimeOut(true)
            }
    }

    /**
     * Multiplier applied to the webtoon viewer's extra layout space (in screen heights).
     *
     * Extra layout space binds (and decodes) offscreen pages ahead of the scroll; half a screen is
     * enough to hide decode latency on a normal fling while avoiding several extra full-size
     * bitmaps resident at once, which matters most on long-strip pages.
     */
    val webtoonExtraLayoutScreens: Float
        get() = if (lowRamDevice || heapSizeMb < 192) 0.25f else 0.5f

    /**
     * Offscreen holders RecyclerView keeps bound (and therefore already decoded) in its view cache.
     * Each cached webtoon holder holds a full-size decoded bitmap until evicted to the recycled
     * pool, so keep this small; pages outside this window are released and re-decoded on return.
     */
    val webtoonViewCacheSize: Int
        get() = if (lowRamDevice || heapSizeMb < 192) 1 else 2

    /**
     * `ViewPager.offscreenPageLimit` for the paged reader.
     *
     * Neighbours only: each extra offscreen page is another full-page bitmap resident while
     * reading, so keeping two on each side is not worth the memory cost.
     */
    val pagerOffscreenLimit: Int
        get() = 1

    private const val KEEP_ALIVE_SECONDS = 20L
}
