package eu.kanade.tachiyomi.util.upscale

import eu.kanade.tachiyomi.util.upscale.UpscaleCapabilityChecker.IneligibleReason
import eu.kanade.tachiyomi.util.upscale.UpscaleCapabilityChecker.MatchSource
import eu.kanade.tachiyomi.util.upscale.UpscaleCapabilityChecker.SoftwareGateResult
import eu.kanade.tachiyomi.util.upscale.UpscaleCapabilityChecker.UpscaleEligibility
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UpscaleCapabilityCheckerTest {

    private val mib = 1024L * 1024L
    private val vulkan11 = 0x00401000
    private val vulkan10 = 0x00400000
    private val vulkan13 = 0x00403000

    private fun baseProfile(
        isArm64: Boolean = true,
        isLowRamDevice: Boolean = false,
        ramMib: Long = 8_000L,
        cpuCoreCount: Int = 8,
        maxCpuFreqKhz: Long = 3_200_000L,
        sdkInt: Int = 34,
        socManufacturer: String = "Qualcomm",
        socModel: String = "SM8650",
        hardware: String = "qcom",
        board: String = "pineapple",
        vulkanVersion: Int = vulkan13,
    ) = DeviceHardwareProfile(
        isArm64 = isArm64,
        isLowRamDevice = isLowRamDevice,
        totalRamBytes = ramMib * mib,
        cpuCoreCount = cpuCoreCount,
        maxCpuFreqKhz = maxCpuFreqKhz,
        sdkInt = sdkInt,
        socManufacturer = socManufacturer,
        socModel = socModel,
        hardware = hardware,
        board = board,
        vulkanVersion = vulkanVersion,
    )

    @Test
    fun `rejects non arm64 device`() {
        val result = UpscaleCapabilityChecker.evaluateSoftwareGate(baseProfile(isArm64 = false))
        assertEquals(SoftwareGateResult.Rejected(IneligibleReason.UNSUPPORTED_ABI), result)
    }

    @Test
    fun `rejects low ram flag`() {
        val result = UpscaleCapabilityChecker.evaluateSoftwareGate(baseProfile(isLowRamDevice = true))
        assertEquals(SoftwareGateResult.Rejected(IneligibleReason.LOW_RAM_DEVICE), result)
    }

    @Test
    fun `rejects 4gb and 6gb devices even with flagship soc`() {
        assertEquals(
            SoftwareGateResult.Rejected(IneligibleReason.INSUFFICIENT_RAM),
            UpscaleCapabilityChecker.evaluateSoftwareGate(baseProfile(ramMib = 3_800L)),
        )
        assertEquals(
            SoftwareGateResult.Rejected(IneligibleReason.INSUFFICIENT_RAM),
            UpscaleCapabilityChecker.evaluateSoftwareGate(baseProfile(ramMib = 5_800L)),
        )
    }

    @Test
    fun `accepts real 8gb device reporting 7_4 gib with allowlisted soc`() {
        val result = UpscaleCapabilityChecker.evaluateSoftwareGate(
            baseProfile(ramMib = 7_400L, socModel = "SM8550"),
        )
        assertEquals(SoftwareGateResult.Passed(MatchSource.SOC_ALLOWLIST), result)
    }

    @Test
    fun `rejects vulkan 1_0 or missing vulkan`() {
        assertEquals(
            SoftwareGateResult.Rejected(IneligibleReason.NO_VULKAN_SUPPORT),
            UpscaleCapabilityChecker.evaluateSoftwareGate(baseProfile(vulkanVersion = vulkan10)),
        )
        assertEquals(
            SoftwareGateResult.Rejected(IneligibleReason.NO_VULKAN_SUPPORT),
            UpscaleCapabilityChecker.evaluateSoftwareGate(baseProfile(vulkanVersion = 0)),
        )
    }

    @Test
    fun `denylist blocks budget soc even with 12gb or 16gb ram`() {
        val deniedSocs = listOf(
            "MT6789", // Helio G99
            "Helio G100",
            "SM6375", // SD 695
            "SM6450", // SD 6 Gen 1
            "SM4450", // SD 4 Gen 2
            "SM7435", // SD 7s Gen 2
            "SM7450", // SD 7 Gen 1
            "SM7635", // SD 7s Gen 3
            "MT6877", // Dimensity 900/1080
            "Dimensity 7050",
            "Dimensity 7300",
            "S5E8835", // Exynos 1380
            "Exynos 1480",
            "UMS9230", // Unisoc T606
            "GS101", // Tensor G1
        )
        for (soc in deniedSocs) {
            val result = UpscaleCapabilityChecker.evaluateSoftwareGate(
                baseProfile(ramMib = 15_500L, socModel = soc, hardware = soc, board = "generic"),
            )
            assertEquals(
                SoftwareGateResult.Rejected(IneligibleReason.LOW_PERFORMANCE_SOC),
                result,
                "Expected denylist rejection for $soc",
            )
        }
    }

    @Test
    fun `allowlist accepts flagship and 7 plus socs with 8gb ram`() {
        val allowedSocs = listOf(
            "SM8250", // SD 865/870
            "SM8350", // SD 888
            "SM8450", // SD 8 Gen 1
            "SM8475", // SD 8+ Gen 1
            "SM8550", // SD 8 Gen 2
            "SM8635", // SD 8s Gen 3
            "SM8650", // SD 8 Gen 3
            "SM8750", // SD 8 Elite
            "SM7475", // SD 7+ Gen 2
            "SM7550", // SD 7 Gen 3
            "SM7675", // SD 7+ Gen 3
            "MT6895", // Dimensity 8100
            "MT6897", // Dimensity 8300
            "MT6983", // Dimensity 9000
            "MT6989", // Dimensity 9300
            "MT6991", // Dimensity 9400
            "S5E9925", // Exynos 2200
            "S5E9945", // Exynos 2400
            "GS201", // Tensor G2
            "zuma", // Tensor G3/G4
            "Kirin 9000S",
        )
        for (soc in allowedSocs) {
            val result = UpscaleCapabilityChecker.evaluateSoftwareGate(
                baseProfile(ramMib = 7_500L, socModel = soc, hardware = "unknown", board = "unknown", vulkanVersion = vulkan11),
            )
            assertEquals(
                SoftwareGateResult.Passed(MatchSource.SOC_ALLOWLIST),
                result,
                "Expected allowlist pass for $soc",
            )
        }
    }

    @Test
    fun `fallback accepts unknown 12gb 8core 3_2ghz soc`() {
        val result = UpscaleCapabilityChecker.evaluateSoftwareGate(
            baseProfile(
                ramMib = 11_200L,
                cpuCoreCount = 8,
                maxCpuFreqKhz = 3_200_000L,
                socModel = "FUTURE9999",
                hardware = "futurehw",
                board = "futureboard",
            ),
        )
        assertEquals(SoftwareGateResult.Passed(MatchSource.HIGH_SPEC_FALLBACK), result)
    }

    @Test
    fun `fallback rejects unknown 12gb soc below 2_8ghz or below 8 cores`() {
        assertEquals(
            SoftwareGateResult.Rejected(IneligibleReason.LOW_PERFORMANCE_SOC),
            UpscaleCapabilityChecker.evaluateSoftwareGate(
                baseProfile(
                    ramMib = 11_200L,
                    cpuCoreCount = 8,
                    maxCpuFreqKhz = 2_400_000L,
                    socModel = "MIDCHIP",
                    hardware = "midhw",
                    board = "midboard",
                ),
            ),
        )
        assertEquals(
            SoftwareGateResult.Rejected(IneligibleReason.LOW_PERFORMANCE_SOC),
            UpscaleCapabilityChecker.evaluateSoftwareGate(
                baseProfile(
                    ramMib = 11_200L,
                    cpuCoreCount = 6,
                    maxCpuFreqKhz = 3_200_000L,
                    socModel = "HEXACHIP",
                    hardware = "hexahw",
                    board = "hexaboard",
                ),
            ),
        )
    }

    @Test
    fun `fallback handles sysfs blocked frequency only on api 34 plus`() {
        assertEquals(
            SoftwareGateResult.Passed(MatchSource.HIGH_SPEC_FALLBACK),
            UpscaleCapabilityChecker.evaluateSoftwareGate(
                baseProfile(
                    ramMib = 11_200L,
                    maxCpuFreqKhz = 0L,
                    sdkInt = 34,
                    socModel = "FUTURE9999",
                    hardware = "futurehw",
                    board = "futureboard",
                ),
            ),
        )
        assertEquals(
            SoftwareGateResult.Rejected(IneligibleReason.LOW_PERFORMANCE_SOC),
            UpscaleCapabilityChecker.evaluateSoftwareGate(
                baseProfile(
                    ramMib = 11_200L,
                    maxCpuFreqKhz = 0L,
                    sdkInt = 33,
                    socModel = "FUTURE9999",
                    hardware = "futurehw",
                    board = "futureboard",
                ),
            ),
        )
    }

    @Test
    fun `native vulkan probe is never called when software gate fails`() {
        var probed = false
        val result = UpscaleCapabilityChecker.evaluateWithProbe(baseProfile(ramMib = 5_800L)) {
            probed = true
            UpscaleCapabilityChecker.VULKAN_PROBE_HAS_GPU or UpscaleCapabilityChecker.VULKAN_PROBE_FP16_STORAGE
        }
        assertFalse(probed)
        assertTrue(result is UpscaleEligibility.Ineligible)
    }

    @Test
    fun `eligible without fp16 storage marks gpu unavailable`() {
        val result = UpscaleCapabilityChecker.evaluateWithProbe(baseProfile()) {
            UpscaleCapabilityChecker.VULKAN_PROBE_HAS_GPU
        }
        assertTrue(result is UpscaleEligibility.Eligible)
        val eligible = result as UpscaleEligibility.Eligible
        assertFalse(eligible.gpuAiAvailable)
        assertEquals(IneligibleReason.NO_VULKAN_FP16, eligible.gpuUnavailableReason)
    }

    @Test
    fun `formatRamGb rounds real device totalMem to marketing tier`() {
        assertEquals(4, UpscaleCapabilityChecker.formatRamGb(3_700L * mib))
        assertEquals(6, UpscaleCapabilityChecker.formatRamGb(5_600L * mib))
        assertEquals(8, UpscaleCapabilityChecker.formatRamGb(7_400L * mib))
        assertEquals(12, UpscaleCapabilityChecker.formatRamGb(11_200L * mib))
        assertEquals(16, UpscaleCapabilityChecker.formatRamGb(15_300L * mib))
    }
}
