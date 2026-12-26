package eu.kanade.tachiyomi.ui.source.browse

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BrowseSourceDedupeTest {

    private data class StubManga(val id: Long?, val title: String)

    @Test
    fun deduplicatesWithinSinglePagePreservingFirstOccurrenceOrder() {
        val incoming = listOf(
            StubManga(1138L, "first"),
            StubManga(42L, "second"),
            StubManga(1138L, "duplicate"),
            StubManga(99L, "third"),
            StubManga(42L, "duplicate2"),
        )

        val result = filterUniqueById(emptySet(), incoming) { it.id }

        assertEquals(
            listOf(StubManga(1138L, "first"), StubManga(42L, "second"), StubManga(99L, "third")),
            result,
        )
    }

    @Test
    fun deduplicatesIncomingItemsAlreadyPresentFromEarlierPages() {
        val existing = setOf(10L, 1138L)
        val incoming = listOf(
            StubManga(1138L, "overlap"),
            StubManga(11L, "new1"),
            StubManga(10L, "overlap2"),
            StubManga(12L, "new2"),
        )

        val result = filterUniqueById(existing, incoming) { it.id }

        assertEquals(
            listOf(StubManga(11L, "new1"), StubManga(12L, "new2")),
            result,
        )
    }

    @Test
    fun excludesItemsWithNullIds() {
        val incoming = listOf(
            StubManga(null, "missing-id"),
            StubManga(5L, "valid"),
            StubManga(null, "missing-id-2"),
        )

        val result = filterUniqueById(emptySet(), incoming) { it.id }

        assertEquals(listOf(StubManga(5L, "valid")), result)
    }

    @Test
    fun allowsPreviouslySeenIdsOnFreshPageOneReset() {
        val incoming = listOf(StubManga(1138L, "reloaded"))

        val result = filterUniqueById(emptySet(), incoming) { it.id }

        assertEquals(listOf(StubManga(1138L, "reloaded")), result)
    }
}
