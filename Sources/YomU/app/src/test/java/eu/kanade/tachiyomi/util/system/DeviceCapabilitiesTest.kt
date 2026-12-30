package eu.kanade.tachiyomi.util.system

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DeviceCapabilitiesTest {

    private val mib = 1024L * 1024L

    @Test
    fun `returns conservative limits for low-ram and under-6gb devices`() {
        val lowRam = DeviceCapabilities.computeProfile(
            isLowRam = true,
            heapSizeMb = 512,
            totalRamBytes = 8_000L * mib,
            cpuCount = 8,
        )
        assertEquals(2, lowRam.readerPageWorkers)
        assertEquals(1, lowRam.coilDecodeParallelism)
        assertEquals(1, lowRam.tileDecodeThreads)
        assertEquals(0.25f, lowRam.webtoonExtraLayoutScreens)
        assertEquals(1, lowRam.webtoonViewCacheSize)

        val under6Gb = DeviceCapabilities.computeProfile(
            isLowRam = false,
            heapSizeMb = 256,
            totalRamBytes = 4_096L * mib,
            cpuCount = 8,
        )
        assertEquals(lowRam, under6Gb)
    }

    @Test
    fun `scales limits cleanly across mid-range, 8gb, and 12gb tiers`() {
        val mid = DeviceCapabilities.computeProfile(
            isLowRam = false,
            heapSizeMb = 256,
            totalRamBytes = 6_000L * mib,
            cpuCount = 8,
        )
        assertEquals(2, mid.readerPageWorkers)
        assertEquals(2, mid.coilDecodeParallelism)
        assertEquals(2, mid.tileDecodeThreads)
        assertEquals(0.5f, mid.webtoonExtraLayoutScreens)
        assertEquals(2, mid.webtoonViewCacheSize)

        val ram8Gb = DeviceCapabilities.computeProfile(
            isLowRam = false,
            heapSizeMb = 512,
            totalRamBytes = 7_500L * mib,
            cpuCount = 8,
        )
        assertEquals(3, ram8Gb.readerPageWorkers)
        assertEquals(6, ram8Gb.coilFetchParallelism)
        assertEquals(3, ram8Gb.coilDecodeParallelism)
        assertEquals(4, ram8Gb.tileDecodeThreads)
        assertEquals(0.75f, ram8Gb.webtoonExtraLayoutScreens)
        assertEquals(3, ram8Gb.webtoonViewCacheSize)

        val ram12Gb = DeviceCapabilities.computeProfile(
            isLowRam = false,
            heapSizeMb = 512,
            totalRamBytes = 11_500L * mib,
            cpuCount = 8,
        )
        assertEquals(3, ram12Gb.readerPageWorkers)
        assertEquals(6, ram12Gb.coilFetchParallelism)
        assertEquals(4, ram12Gb.coilDecodeParallelism)
        assertEquals(4, ram12Gb.tileDecodeThreads)
        assertEquals(1.0f, ram12Gb.webtoonExtraLayoutScreens)
        assertEquals(4, ram12Gb.webtoonViewCacheSize)
    }
}
