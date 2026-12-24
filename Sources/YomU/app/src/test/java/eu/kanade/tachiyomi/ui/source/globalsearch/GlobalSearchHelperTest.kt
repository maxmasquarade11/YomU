package eu.kanade.tachiyomi.ui.source.globalsearch

import eu.kanade.tachiyomi.data.database.models.create
import eu.kanade.tachiyomi.domain.manga.models.Manga
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class GlobalSearchHelperTest {

    private fun fakeManga(id: Long, title: String): Manga {
        return Manga.create(pathUrl = "/m/$id", title = title, source = 1L).apply {
            this.id = id
        }
    }

    @Test
    fun `pickBestMatchingSearchManga inspects top 3 and prefers exact match`() {
        val m1 = fakeManga(1L, "Naruto Shippuden")
        val m2 = fakeManga(2L, "Naruto")
        val m3 = fakeManga(3L, "Boruto")
        val m4 = fakeManga(4L, "Naruto")

        assertEquals(m2, pickBestMatchingSearchManga("naruto", listOf(m1, m2, m3, m4)))
        assertEquals(m1, pickBestMatchingSearchManga("   ", listOf(m1, m2)))
        assertNull(pickBestMatchingSearchManga("naruto", emptyList()))
    }

    @Test
    fun `compareGlobalSearchItems orders by results then chapter count then pin then name`() {
        val items = listOf(
            GlobalSearchSortKey(1L, hasResults = false, chapterCount = 500, isPinned = true, loadTime = 1L, sortName = "a"),
            GlobalSearchSortKey(2L, hasResults = true, chapterCount = null, isPinned = true, loadTime = 1L, sortName = "b"),
            GlobalSearchSortKey(3L, hasResults = true, chapterCount = 80, isPinned = true, loadTime = 2L, sortName = "c"),
            GlobalSearchSortKey(4L, hasResults = true, chapterCount = 150, isPinned = false, loadTime = 5L, sortName = "d"),
        )

        val sortedByChapters = items.sortedWith { a, b -> compareGlobalSearchItems(a, b, sortByChapters = true) }
        assertEquals(listOf(4L, 3L, 2L, 1L), sortedByChapters.map { it.sourceId })

        val sortedLegacy = items.sortedWith { a, b -> compareGlobalSearchItems(a, b, sortByChapters = false) }
        assertEquals(listOf(2L, 3L, 4L, 1L), sortedLegacy.map { it.sourceId })
    }
}
