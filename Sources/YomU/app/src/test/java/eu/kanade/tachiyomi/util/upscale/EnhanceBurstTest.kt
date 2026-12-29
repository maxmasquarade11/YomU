package eu.kanade.tachiyomi.util.upscale

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class EnhanceBurstTest {

    private var nowMs = 1_000L

    @BeforeEach
    fun setUp() {
        nowMs = 1_000L
        EnhanceBurst.clockMs = { nowMs }
        EnhanceBurst.reset()
    }

    @AfterEach
    fun tearDown() {
        EnhanceBurst.reset()
        EnhanceBurst.clockMs = { System.nanoTime() / 1_000_000L }
    }

    @Test
    fun `single turn does not enter burst for visible page`() {
        EnhanceBurst.onTurn()
        assertFalse(EnhanceBurst.isInBurst())
        assertTrue(EnhanceBurst.allows(isVisiblePage = true))
        assertFalse(EnhanceBurst.allows(isVisiblePage = false))
    }

    @Test
    fun `rapid turns within ENTER_MS activate burst and exit after EXIT_MS`() {
        EnhanceBurst.onTurn()
        nowMs += EnhanceBurst.ENTER_MS - 50L
        EnhanceBurst.onTurn()
        assertTrue(EnhanceBurst.isInBurst())
        assertFalse(EnhanceBurst.allows(isVisiblePage = true))

        nowMs += EnhanceBurst.EXIT_MS
        assertFalse(EnhanceBurst.isInBurst())
        assertTrue(EnhanceBurst.allows(isVisiblePage = true))
        assertTrue(EnhanceBurst.allows(isVisiblePage = false))
    }

    @Test
    fun `shouldResumeAfterIdle only holds inside exit to resume window`() {
        EnhanceBurst.onTurn()
        nowMs += 100L
        EnhanceBurst.onTurn()
        assertFalse(EnhanceBurst.shouldResumeAfterIdle())

        nowMs += EnhanceBurst.EXIT_MS + 100L
        assertTrue(EnhanceBurst.shouldResumeAfterIdle())

        nowMs += EnhanceBurst.RESUME_WINDOW_MS
        assertFalse(EnhanceBurst.shouldResumeAfterIdle())
    }

    @Test
    fun `isWithinVisibleWindow allows neighbors within radius and rejects distant pages`() {
        assertTrue(NativeUpscaler.isWithinVisibleWindow(pageIndex = 5, visibleIndex = 5, radius = 1))
        assertTrue(NativeUpscaler.isWithinVisibleWindow(pageIndex = 6, visibleIndex = 5, radius = 1))
        assertTrue(NativeUpscaler.isWithinVisibleWindow(pageIndex = 4, visibleIndex = 5, radius = 1))
        assertFalse(NativeUpscaler.isWithinVisibleWindow(pageIndex = 7, visibleIndex = 5, radius = 1))
        assertTrue(NativeUpscaler.isWithinVisibleWindow(pageIndex = 7, visibleIndex = 5, radius = 2))
        assertFalse(NativeUpscaler.isWithinVisibleWindow(pageIndex = 8, visibleIndex = 5, radius = 2))
        assertTrue(NativeUpscaler.isWithinVisibleWindow(pageIndex = 20, visibleIndex = -1, radius = 1))
        assertTrue(NativeUpscaler.isWithinVisibleWindow(pageIndex = -1, visibleIndex = 5, radius = 1))
    }
}
