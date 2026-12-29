package eu.kanade.tachiyomi.util.upscale

object EnhanceTimings {

    const val MAX_PENDING = 64

    enum class Status {
        ENHANCED,
        SKIPPED,
        INTERRUPTED,
    }

    data class Entry(
        val pageIndex: Int,
        val status: Status,
        val engineLabel: String,
        val inferenceMs: Long,
        val outWidth: Int,
        val outHeight: Int,
    )

    private val lock = Any()
    private val entries = object : LinkedHashMap<Int, Entry>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Entry>?): Boolean =
            size > MAX_PENDING
    }

    fun recordEnhanced(
        pageIndex: Int,
        engineLabel: String,
        inferenceMs: Long,
        outWidth: Int,
        outHeight: Int,
    ) {
        if (pageIndex < 0) return
        synchronized(lock) {
            entries[pageIndex] = Entry(
                pageIndex = pageIndex,
                status = Status.ENHANCED,
                engineLabel = engineLabel,
                inferenceMs = inferenceMs.coerceAtLeast(0L),
                outWidth = outWidth,
                outHeight = outHeight,
            )
        }
    }

    fun markSkipped(pageIndex: Int, reasonLabel: String = "") {
        if (pageIndex < 0) return
        synchronized(lock) {
            entries[pageIndex] = Entry(
                pageIndex = pageIndex,
                status = Status.SKIPPED,
                engineLabel = reasonLabel,
                inferenceMs = 0L,
                outWidth = 0,
                outHeight = 0,
            )
        }
    }

    fun markInterrupted(pageIndex: Int) {
        if (pageIndex < 0) return
        synchronized(lock) {
            if (entries[pageIndex]?.status == Status.SKIPPED) return
            entries[pageIndex] = Entry(
                pageIndex = pageIndex,
                status = Status.INTERRUPTED,
                engineLabel = "",
                inferenceMs = 0L,
                outWidth = 0,
                outHeight = 0,
            )
        }
    }

    fun isSkipped(pageIndex: Int): Boolean {
        if (pageIndex < 0) return false
        return synchronized(lock) {
            entries[pageIndex]?.status == Status.SKIPPED
        }
    }

    fun hasInterrupted(pageIndex: Int): Boolean {
        if (pageIndex < 0) return false
        return synchronized(lock) {
            entries[pageIndex]?.status == Status.INTERRUPTED
        }
    }

    fun consumeInterrupted(pageIndex: Int): Boolean {
        if (pageIndex < 0) return false
        return synchronized(lock) {
            if (entries[pageIndex]?.status == Status.INTERRUPTED) {
                entries.remove(pageIndex)
                true
            } else {
                false
            }
        }
    }

    fun get(pageIndex: Int): Entry? {
        if (pageIndex < 0) return null
        return synchronized(lock) { entries[pageIndex] }
    }

    fun size(): Int = synchronized(lock) { entries.size }

    fun clear() {
        synchronized(lock) { entries.clear() }
    }
}
