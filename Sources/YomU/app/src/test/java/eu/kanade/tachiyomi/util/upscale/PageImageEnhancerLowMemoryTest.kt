package eu.kanade.tachiyomi.util.upscale

import android.content.Context
import io.mockk.mockk
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PageImageEnhancerLowMemoryTest {

    @AfterEach
    fun tearDown() {
        PageImageEnhancer.resetLowMemoryCacheForTests()
    }

    @Test
    fun `caches low memory probe within TTL and honors onTrimMemory`() {
        val context = mockk<Context>(relaxed = true)
        var now = 1_000L
        var probeCount = 0
        var probeResult = false

        PageImageEnhancer.clockMs = { now }
        PageImageEnhancer.lowMemoryProbeOverride = {
            probeCount++
            probeResult
        }

        assertFalse(PageImageEnhancer.isSystemLowMemory(context))
        now += 500L
        assertFalse(PageImageEnhancer.isSystemLowMemory(context))
        assertEquals(1, probeCount)

        // Immediate trim flag takes effect without waiting for TTL.
        PageImageEnhancer.onTrimMemory(true)
        assertTrue(PageImageEnhancer.isSystemLowMemory(context))
        assertEquals(1, probeCount)

        // After TTL expires, probe re-runs and clears flag when system reports normal.
        now += PageImageEnhancer.LOW_MEMORY_CACHE_TTL_MS
        assertFalse(PageImageEnhancer.isSystemLowMemory(context))
        assertEquals(2, probeCount)

        probeResult = true
        now += PageImageEnhancer.LOW_MEMORY_CACHE_TTL_MS
        assertTrue(PageImageEnhancer.isSystemLowMemory(context))
        assertEquals(3, probeCount)
    }
}
