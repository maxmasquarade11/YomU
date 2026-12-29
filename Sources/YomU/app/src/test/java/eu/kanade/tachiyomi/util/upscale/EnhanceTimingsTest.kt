package eu.kanade.tachiyomi.util.upscale

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class EnhanceTimingsTest {

    @BeforeEach
    fun setUp() {
        EnhanceTimings.clear()
    }

    @Test
    fun `tracks enhanced skipped and interrupted states`() {
        EnhanceTimings.recordEnhanced(1, "GPU", 240L, 1600, 2400)
        assertEquals(240L, EnhanceTimings.get(1)?.inferenceMs)
        assertEquals(EnhanceTimings.Status.ENHANCED, EnhanceTimings.get(1)?.status)

        EnhanceTimings.markSkipped(2, "limit")
        assertTrue(EnhanceTimings.isSkipped(2))
        // Skipped is permanent and cannot be overwritten by interrupted.
        EnhanceTimings.markInterrupted(2)
        assertTrue(EnhanceTimings.isSkipped(2))
        assertFalse(EnhanceTimings.hasInterrupted(2))

        EnhanceTimings.markInterrupted(3)
        assertTrue(EnhanceTimings.hasInterrupted(3))
        assertTrue(EnhanceTimings.consumeInterrupted(3))
        assertFalse(EnhanceTimings.hasInterrupted(3))
        assertNull(EnhanceTimings.get(3))
    }

    @Test
    fun `caps pending entries at MAX_PENDING`() {
        for (i in 0 until EnhanceTimings.MAX_PENDING + 20) {
            EnhanceTimings.recordEnhanced(i, "CPU", 50L, 1000, 1500)
        }
        assertEquals(EnhanceTimings.MAX_PENDING, EnhanceTimings.size())
        assertNull(EnhanceTimings.get(0))
        assertEquals(EnhanceTimings.Status.ENHANCED, EnhanceTimings.get(EnhanceTimings.MAX_PENDING + 19)?.status)
    }
}
