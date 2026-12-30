package eu.kanade.tachiyomi.util.upscale

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class UpscaledPageCacheTest {

    @Test
    fun `evicts least recently used entries when byte budget exceeded`() {
        val cache = ByteBudgetLruCache<String, ByteArray>(
            maxBytes = 10L,
            sizeOf = { it.size.toLong() },
        )
        cache.put("a", ByteArray(4))
        cache.put("b", ByteArray(4))
        // Touch "a" so "b" becomes LRU.
        cache.get("a")
        cache.put("c", ByteArray(4))

        assertNull(cache.get("b"))
        assertEquals(4, cache.get("a")?.size)
        assertEquals(4, cache.get("c")?.size)
        assertEquals(8L, cache.currentBytes())
        assertEquals(2, cache.size())
    }

    @Test
    fun `skips invalid entries and updates accounting`() {
        var validFlag = true
        val cache = ByteBudgetLruCache<String, ByteArray>(
            maxBytes = 16L,
            sizeOf = { it.size.toLong() },
            isValid = { validFlag },
        )
        cache.put("a", ByteArray(6))
        validFlag = false
        assertNull(cache.get("a"))
        assertEquals(0L, cache.currentBytes())
        assertEquals(0, cache.size())
    }

    @Test
    fun `removeIf removes only matching entries and ignores oversized items`() {
        val cache = ByteBudgetLruCache<Pair<Long, Int>, ByteArray>(
            maxBytes = 10L,
            sizeOf = { it.size.toLong() },
        )
        cache.put(1L to 0, ByteArray(4))
        cache.put(2L to 0, ByteArray(4))
        cache.put(3L to 0, ByteArray(12)) // oversized, ignored

        cache.removeIf { it.first != 2L }

        assertNull(cache.get(1L to 0))
        assertEquals(4, cache.get(2L to 0)?.size)
        assertEquals(4L, cache.currentBytes())
        cache.clear()
        assertEquals(0, cache.size())
        assertEquals(0L, cache.currentBytes())
    }

    @Test
    fun `computes RAM tier budgets correctly`() {
        val mib = 1024L * 1024L
        assertEquals(0L, UpscaledPageCache.computeBudgetBytes(4_096L * mib))
        assertEquals(0L, UpscaledPageCache.computeBudgetBytes(6_000L * mib))
        assertEquals(UpscaledPageCache.BUDGET_8GB_BYTES, UpscaledPageCache.computeBudgetBytes(7_400L * mib))
        assertEquals(UpscaledPageCache.BUDGET_12GB_BYTES, UpscaledPageCache.computeBudgetBytes(11_000L * mib))
    }
}
