package eu.kanade.tachiyomi.ui.library

import eu.kanade.tachiyomi.data.database.models.Category
import eu.kanade.tachiyomi.data.database.models.LibraryManga
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LibraryCategoryIndexTest {

    private fun header(catId: Int): LibraryHeaderItem {
        val category = Category.create("Cat $catId").apply { id = catId }
        return LibraryHeaderItem({ category }, catId)
    }

    private fun item(mangaId: Long?, categoryId: Int): LibraryItem {
        val manga = LibraryManga(category = categoryId).apply { id = mangaId }
        return LibraryItem(manga, header(categoryId), null)
    }

    @Test
    fun `indexes multi-category manga and skips null or blank entries`() {
        val items = listOf(
            item(mangaId = 1L, categoryId = 10),
            item(mangaId = 1L, categoryId = 20),
            item(mangaId = 2L, categoryId = 10),
            item(mangaId = null, categoryId = 10),
            LibraryItem(LibraryManga.createBlank(30), header(30), null),
        )

        val index = buildMangaCategoryIndex(items)

        assertEquals(setOf(10, 20), index[1L])
        assertEquals(setOf(10), index[2L])
        assertFalse(index.containsKey(Long.MIN_VALUE))
        assertEquals(2, index.size)
    }

    @Test
    fun `flattens hidden collapsed category containers`() {
        val nested = listOf(
            item(mangaId = 5L, categoryId = 40),
            item(mangaId = 1L, categoryId = 40),
        )
        val hiddenContainer = LibraryItem(
            LibraryManga.createHide(40, "Hidden", nested),
            header(40),
            null,
        )
        val items = listOf(
            item(mangaId = 1L, categoryId = 10),
            hiddenContainer,
        )

        val index = buildMangaCategoryIndex(items)

        assertEquals(setOf(10, 40), index[1L])
        assertEquals(setOf(40), index[5L])
        assertTrue(index[Long.MIN_VALUE] == null)
    }

    @Test
    fun `empty list produces empty index`() {
        assertTrue(buildMangaCategoryIndex(emptyList()).isEmpty())
    }
}
