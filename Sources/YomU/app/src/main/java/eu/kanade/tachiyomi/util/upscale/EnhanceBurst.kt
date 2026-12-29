package eu.kanade.tachiyomi.util.upscale

import java.util.concurrent.TimeUnit

object EnhanceBurst {

    const val ENTER_MS = 400L
    const val EXIT_MS = 200L
    const val RESUME_WINDOW_MS = 1500L

    @Volatile
    internal var clockMs: () -> Long = { TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) }

    @Volatile
    private var lastTurnMs: Long = Long.MIN_VALUE / 2

    @Volatile
    private var inBurst: Boolean = false

    fun onTurn() {
        val now = clockMs()
        val delta = now - lastTurnMs
        if (delta in 0L..ENTER_MS) {
            inBurst = true
        }
        lastTurnMs = now
    }

    fun allows(isVisiblePage: Boolean): Boolean {
        val now = clockMs()
        val idleMs = now - lastTurnMs
        if (inBurst && idleMs >= EXIT_MS) {
            inBurst = false
        }
        if (inBurst) {
            return false
        }
        return isVisiblePage || idleMs >= EXIT_MS
    }

    fun isInBurst(): Boolean {
        val now = clockMs()
        if (inBurst && now - lastTurnMs >= EXIT_MS) {
            inBurst = false
        }
        return inBurst
    }

    fun shouldResumeAfterIdle(): Boolean {
        val idleMs = clockMs() - lastTurnMs
        return !isInBurst() && idleMs in EXIT_MS..RESUME_WINDOW_MS
    }

    fun reset() {
        lastTurnMs = Long.MIN_VALUE / 2
        inBurst = false
    }
}
