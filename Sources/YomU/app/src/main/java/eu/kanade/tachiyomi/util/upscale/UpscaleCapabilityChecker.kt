package eu.kanade.tachiyomi.util.upscale

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.util.Locale

object UpscaleCapabilityChecker {

    private const val MIB = 1024L * 1024L
    private const val GIB = 1024L * MIB

    const val MIN_RAM_8GB_CLASS_BYTES = 7_200L * MIB
    const val MIN_RAM_12GB_CLASS_BYTES = 10_500L * MIB
    const val MIN_VULKAN_VERSION = 0x00401000 // Vulkan 1.1
    const val MIN_FALLBACK_CPU_CORES = 8
    const val MIN_FALLBACK_PRIME_FREQ_KHZ = 2_800_000L
    const val MIN_FALLBACK_UNKNOWN_FREQ_SDK = 34

    // Native probe bitmask returned by NativeUpscaler.probeVulkan()
    const val VULKAN_PROBE_HAS_GPU = 1 shl 0
    const val VULKAN_PROBE_FP16_STORAGE = 1 shl 1
    const val VULKAN_PROBE_FP16_ARITHMETIC = 1 shl 2

    private const val ARM64_ABI = "arm64-v8a"
    private const val CPU_SYSFS_DIR = "/sys/devices/system/cpu"

    enum class IneligibleReason {
        UNSUPPORTED_ABI,
        LOW_RAM_DEVICE,
        INSUFFICIENT_RAM,
        NO_VULKAN_SUPPORT,
        LOW_PERFORMANCE_SOC,
        NO_VULKAN_FP16,
    }

    enum class MatchSource {
        SOC_ALLOWLIST,
        HIGH_SPEC_FALLBACK,
    }

    sealed interface UpscaleEligibility {
        val profile: DeviceHardwareProfile
        val formattedRamGb: Int
        val detectedSocLabel: String

        data class Eligible(
            override val profile: DeviceHardwareProfile,
            override val formattedRamGb: Int,
            override val detectedSocLabel: String,
            val gpuAiAvailable: Boolean,
            val gpuUnavailableReason: IneligibleReason?,
            val matchSource: MatchSource,
        ) : UpscaleEligibility

        data class Ineligible(
            override val profile: DeviceHardwareProfile,
            override val formattedRamGb: Int,
            override val detectedSocLabel: String,
            val reason: IneligibleReason,
        ) : UpscaleEligibility
    }

    internal sealed interface SoftwareGateResult {
        data class Passed(val matchSource: MatchSource) : SoftwareGateResult
        data class Rejected(val reason: IneligibleReason) : SoftwareGateResult
    }

    private val DENYLIST_PATTERNS = listOf(
        // Qualcomm budget & mid-range
        Regex("""\bSM4\d{3}\b"""),
        Regex("""\bSM6\d{3}\b"""),
        Regex("""\bSM71\d{2}\b"""),
        Regex("""\bSM72\d{2}\b"""),
        Regex("""\bSM73\d{2}\b"""),
        Regex("""\bSM7435\b"""), // Snapdragon 7s Gen 2
        Regex("""\bSM7450\b"""), // Snapdragon 7 Gen 1
        Regex("""\bSM7635\b"""), // Snapdragon 7s Gen 3
        Regex("""\bSDM\d+[A-Z0-9]*\b"""),
        Regex("""\bMSM\d+[A-Z0-9]*\b"""),
        Regex("""\bQCM\d+[A-Z0-9]*\b"""),
        Regex("""\b(BENGAL|HOLI|BLAIR|PARROT|GARNET|VOLCANO)\b"""),
        // MediaTek budget & mid-range (all Helio + Dimensity 6xxx/70xx-73xx/legacy 700-1080)
        Regex("""\bMT67\d{2}[A-Z0-9]*\b"""),
        Regex("""\bMT683\d[A-Z0-9]*\b"""),
        Regex("""\bMT685\d[A-Z0-9]*\b"""),
        Regex("""\bMT687\d[A-Z0-9]*\b"""),
        Regex("""\bMT688\d[A-Z0-9]*\b"""),
        Regex("""\bHELIO\b"""),
        Regex("""\bDIMENSITY\s*(6\d{3}|70\d{2}|71\d{2}|72\d{2}|73\d{2}|700|800|810|900|920|1080)\b"""),
        // Samsung Exynos budget & mid-range
        Regex("""\bS5E85\d{2}\b"""),
        Regex("""\bS5E88\d{2}\b"""),
        Regex("""\bEXYNOS\s*(8\d{2}|96\d{2}|98\d{2}|12\d{2}|13\d{2}|14\d{2}|15\d{2})\b"""),
        // Unisoc / Spreadtrum / Google Tensor G1
        Regex("""\bUMS\d+[A-Z0-9]*\b"""),
        Regex("""\bT[678]\d{2}\b"""),
        Regex("""\bSC98\d+[A-Z0-9]*\b"""),
        Regex("""\bGS101\b"""),
    )

    private val ALLOWLIST_PATTERNS = listOf(
        // Qualcomm Snapdragon Flagship / 7+ / 7 Gen 3+
        Regex("""\bSM8250\b"""), // 865 / 870
        Regex("""\bSM8350\b"""), // 888 / 888+
        Regex("""\bSM8450\b"""), // 8 Gen 1
        Regex("""\bSM8475\b"""), // 8+ Gen 1
        Regex("""\bSM8550\b"""), // 8 Gen 2
        Regex("""\bSM8635\b"""), // 8s Gen 3
        Regex("""\bSM8650\b"""), // 8 Gen 3
        Regex("""\bSM8735\b"""), // 8s Gen 4
        Regex("""\bSM8750\b"""), // 8 Elite
        Regex("""\bSM8[89]\d{2}\b"""), // Future 8-series
        Regex("""\bQCS8550\b"""),
        Regex("""\b(KONA|LAHAINA|TARO|KALAMA|PINEAPPLE|SUN)\b"""),
        Regex("""\bSM7475\b"""), // 7+ Gen 2
        Regex("""\bSM7550\b"""), // 7 Gen 3
        Regex("""\bSM7675\b"""), // 7+ Gen 3
        Regex("""\bSM7750\b"""),
        Regex("""\bSM7[89]\d{2}\b"""),
        Regex("""\bSNAPDRAGON\s*(865|870|888|8\s*GEN|8\+\s*GEN|8S\s*GEN|8\s*ELITE|7\+\s*GEN|7\s*GEN\s*[3-9])\b"""),
        // MediaTek Dimensity 8100+ / 9000+
        Regex("""\bMT6895[A-Z0-9]*\b"""), // 8100 / 8000
        Regex("""\bMT6896[A-Z0-9]*\b"""), // 8200
        Regex("""\bMT6897[A-Z0-9]*\b"""), // 8300
        Regex("""\bMT6899[A-Z0-9]*\b"""), // 8400
        Regex("""\bMT6983[A-Z0-9]*\b"""), // 9000 / 9000+
        Regex("""\bMT6985[A-Z0-9]*\b"""), // 9200 / 9200+
        Regex("""\bMT6989[A-Z0-9]*\b"""), // 9300 / 9300+
        Regex("""\bMT699\d[A-Z0-9]*\b"""), // 9400+ / future 9000-series
        Regex("""\bDIMENSITY\s*(8[1-9]\d{2}|9\d{3})\b"""),
        // Samsung Exynos Flagship (2200+)
        Regex("""\bS5E99\d{2}\b"""),
        Regex("""\bEXYNOS\s*2[2-9]\d{2}\b"""),
        // Google Tensor G2+
        Regex("""\b(GS201|ZUMA|LAGUNA)\b"""),
        Regex("""\bTENSOR\s*G[2-9]\b"""),
        // HiSilicon Kirin 9000+
        Regex("""\bKIRIN\s*90(00|10|20|30)[A-Z0-9]*\b"""),
    )

    @Volatile
    private var cachedProfile: DeviceHardwareProfile? = null

    @Volatile
    private var cachedEligibility: UpscaleEligibility? = null

    @Volatile
    internal var vulkanProbeFn: (() -> Int)? = null

    fun check(context: Context): UpscaleEligibility {
        cachedEligibility?.let { return it }
        return synchronized(this) {
            cachedEligibility?.let { return it }
            val profile = collectProfile(context.applicationContext)
            val result = evaluateWithProbe(profile) {
                vulkanProbeFn?.invoke() ?: NativeUpscaler.probeVulkan()
            }
            cachedEligibility = result
            result
        }
    }

    /**
     * Checks software gate only without triggering native library loading.
     * Useful for startup paths where we want to avoid dlopen before confirming eligibility.
     */
    fun isSoftwareEligible(context: Context): Boolean {
        val profile = collectProfile(context.applicationContext)
        return evaluateSoftwareGate(profile) is SoftwareGateResult.Passed
    }

    internal fun evaluateWithProbe(
        profile: DeviceHardwareProfile,
        probeVulkan: () -> Int,
    ): UpscaleEligibility {
        val ramGb = formatRamGb(profile.totalRamBytes)
        val socLabel = detectSocLabel(profile)
        return when (val gate = evaluateSoftwareGate(profile)) {
            is SoftwareGateResult.Rejected -> UpscaleEligibility.Ineligible(
                profile = profile,
                formattedRamGb = ramGb,
                detectedSocLabel = socLabel,
                reason = gate.reason,
            )
            is SoftwareGateResult.Passed -> {
                val mask = probeVulkan()
                val hasGpu = (mask and VULKAN_PROBE_HAS_GPU) != 0
                val hasFp16Storage = (mask and VULKAN_PROBE_FP16_STORAGE) != 0
                val gpuAiAvailable = hasGpu && hasFp16Storage
                UpscaleEligibility.Eligible(
                    profile = profile,
                    formattedRamGb = ramGb,
                    detectedSocLabel = socLabel,
                    gpuAiAvailable = gpuAiAvailable,
                    gpuUnavailableReason = if (gpuAiAvailable) null else IneligibleReason.NO_VULKAN_FP16,
                    matchSource = gate.matchSource,
                )
            }
        }
    }

    internal fun evaluateSoftwareGate(profile: DeviceHardwareProfile): SoftwareGateResult {
        if (!profile.isArm64) {
            return SoftwareGateResult.Rejected(IneligibleReason.UNSUPPORTED_ABI)
        }
        if (profile.isLowRamDevice) {
            return SoftwareGateResult.Rejected(IneligibleReason.LOW_RAM_DEVICE)
        }
        if (profile.totalRamBytes < MIN_RAM_8GB_CLASS_BYTES) {
            return SoftwareGateResult.Rejected(IneligibleReason.INSUFFICIENT_RAM)
        }
        if (profile.vulkanVersion < MIN_VULKAN_VERSION) {
            return SoftwareGateResult.Rejected(IneligibleReason.NO_VULKAN_SUPPORT)
        }

        val candidates = listOf(profile.socModel, profile.hardware, profile.board)
            .map { it.trim().uppercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }

        // Explicit denylist takes precedence even over 12/16 GB RAM.
        if (candidates.any { text -> DENYLIST_PATTERNS.any { it.containsMatchIn(text) } }) {
            return SoftwareGateResult.Rejected(IneligibleReason.LOW_PERFORMANCE_SOC)
        }

        // Known flagship / high-performance SoCs qualify starting at the 8 GB RAM class.
        if (candidates.any { text -> ALLOWLIST_PATTERNS.any { it.containsMatchIn(text) } }) {
            return SoftwareGateResult.Passed(MatchSource.SOC_ALLOWLIST)
        }

        // Heuristic fallback for unknown/future flagships (already excluded from denylist).
        val freqOk = profile.maxCpuFreqKhz >= MIN_FALLBACK_PRIME_FREQ_KHZ ||
            (profile.maxCpuFreqKhz == 0L && profile.sdkInt >= MIN_FALLBACK_UNKNOWN_FREQ_SDK)
        if (profile.totalRamBytes >= MIN_RAM_12GB_CLASS_BYTES &&
            profile.cpuCoreCount >= MIN_FALLBACK_CPU_CORES &&
            freqOk
        ) {
            return SoftwareGateResult.Passed(MatchSource.HIGH_SPEC_FALLBACK)
        }

        return SoftwareGateResult.Rejected(IneligibleReason.LOW_PERFORMANCE_SOC)
    }

    fun collectProfile(context: Context): DeviceHardwareProfile {
        cachedProfile?.let { return it }
        return synchronized(this) {
            cachedProfile?.let { return it }
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            val totalRam = if (am != null) {
                am.getMemoryInfo(memInfo)
                memInfo.totalMem
            } else {
                0L
            }
            val isLowRam = am?.isLowRamDevice ?: false
            val isArm64 = Build.SUPPORTED_64_BIT_ABIS.any { it == ARM64_ABI }
            val coreCount = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
            val maxFreqKhz = readMaxCpuFreqKhz(coreCount)
            val socManufacturer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Build.SOC_MANUFACTURER.orEmpty()
            } else {
                ""
            }
            val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Build.SOC_MODEL.orEmpty()
            } else {
                ""
            }
            val vulkanVersion = readVulkanVersion(context.packageManager)

            val profile = DeviceHardwareProfile(
                isArm64 = isArm64,
                isLowRamDevice = isLowRam,
                totalRamBytes = totalRam,
                cpuCoreCount = coreCount,
                maxCpuFreqKhz = maxFreqKhz,
                sdkInt = Build.VERSION.SDK_INT,
                socManufacturer = socManufacturer,
                socModel = socModel,
                hardware = Build.HARDWARE.orEmpty(),
                board = Build.BOARD.orEmpty(),
                vulkanVersion = vulkanVersion,
            )
            cachedProfile = profile
            profile
        }
    }

    fun formatRamGb(totalRamBytes: Long): Int {
        if (totalRamBytes <= 0L) return 0
        val mib = totalRamBytes / MIB
        return when {
            mib >= 22_000L -> 24
            mib >= 16_800L -> 18
            mib >= 14_200L -> 16
            mib >= 10_500L -> 12
            mib >= 7_200L -> 8
            mib >= 5_000L -> 6
            mib >= 3_200L -> 4
            mib >= 2_200L -> 3
            else -> ((totalRamBytes + 512L * MIB) / GIB).toInt().coerceAtLeast(1)
        }
    }

    fun formatVulkanVersion(version: Int): String {
        if (version <= 0) return "—"
        val major = (version ushr 22) and 0x7F
        val minor = (version ushr 12) and 0x3FF
        return "$major.$minor"
    }

    internal fun detectSocLabel(profile: DeviceHardwareProfile): String {
        val soc = profile.socModel.trim()
        if (soc.isNotEmpty() && !soc.equals("unknown", ignoreCase = true)) {
            return soc
        }
        val hw = profile.hardware.trim()
        if (hw.isNotEmpty() && !hw.equals("unknown", ignoreCase = true)) {
            return hw
        }
        val board = profile.board.trim()
        return if (board.isNotEmpty()) board else "Unknown"
    }

    private fun readMaxCpuFreqKhz(coreCount: Int): Long {
        var maxFreq = 0L
        val upperBound = coreCount.coerceAtMost(32)
        for (i in 0 until upperBound) {
            val freq = runCatching {
                val file = File("$CPU_SYSFS_DIR/cpu$i/cpufreq/cpuinfo_max_freq")
                if (!file.exists()) return@runCatching 0L
                file.useLines { lines -> lines.firstOrNull()?.trim()?.toLongOrNull() ?: 0L }
            }.getOrDefault(0L)
            if (freq > maxFreq) {
                maxFreq = freq
            }
        }
        return maxFreq
    }

    private fun readVulkanVersion(pm: PackageManager): Int {
        return runCatching {
            val feature = pm.systemAvailableFeatures.firstOrNull {
                it?.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION
            }
            feature?.version ?: 0
        }.getOrDefault(0)
    }

    internal fun resetCacheForTests() {
        synchronized(this) {
            cachedProfile = null
            cachedEligibility = null
        }
    }
}
