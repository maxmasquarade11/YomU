package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.library.altSourceNotificationId
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.manga.selectConfiguredExtraUpdateSources
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class Slice107Stage3BTest {

    @Test
    fun `ReaderChapter ref and unref keep loaded state until count hits zero and clamp extra unrefs`() {
        val rc = ReaderChapter(Chapter.create().apply { name = "Ch. 1" })
        rc.state = ReaderChapter.State.Loaded(emptyList())

        rc.ref()
        rc.ref()
        rc.unref()
        assertTrue(rc.state is ReaderChapter.State.Loaded)

        rc.unref()
        assertTrue(rc.state is ReaderChapter.State.Wait)

        // Extra unref must not push internal count negative.
        rc.unref()
        rc.state = ReaderChapter.State.Loaded(emptyList())
        rc.ref()
        assertTrue(rc.state is ReaderChapter.State.Loaded)
        rc.unref()
        assertTrue(rc.state is ReaderChapter.State.Wait)
    }

    @Test
    fun `altSourceNotificationId stays in dedicated range without colliding with summary ids`() {
        val ids = listOf(
            altSourceNotificationId(1L, 100L),
            altSourceNotificationId(2L, 200L),
            altSourceNotificationId(null, -1L),
            altSourceNotificationId(Long.MAX_VALUE, Long.MIN_VALUE),
        )
        for (id in ids) {
            assertTrue(id in 200_000..299_999, "id out of range: $id")
            assertNotEquals(Notifications.ID_ALT_SOURCE_UPDATES, id)
            assertNotEquals(Notifications.ID_NEW_CHAPTERS, id)
        }
    }

    @Test
    fun `selectConfiguredExtraUpdateSources excludes hidden sources and disabled languages`() {
        val s1 = fakeSource(10L, "Alpha", "en")
        val s2 = fakeSource(20L, "Beta", "ru")
        val s3 = fakeSource(30L, "Gamma", "ja")
        val selected = setOf("10", "20", "30")

        val result = selectConfiguredExtraUpdateSources(
            allSources = listOf(s1, s2, s3),
            currentSourceId = 1L,
            selectedSourceIds = selected,
            hiddenSourceIds = setOf("20"),
            enabledLanguages = setOf("en", "ru"),
        )
        assertEquals(listOf(10L), result.map { it.id })
    }

    private fun fakeSource(id: Long, name: String, lang: String) = object : CatalogueSource {
        override val id: Long = id
        override val name: String = name
        override val lang: String = lang
        override val supportsLatest: Boolean = false
        override suspend fun getPopularManga(page: Int): MangasPage = throw UnsupportedOperationException()
        override suspend fun getSearchManga(page: Int, query: String, filters: FilterList): MangasPage = throw UnsupportedOperationException()
        override suspend fun getLatestUpdates(page: Int): MangasPage = throw UnsupportedOperationException()
        override fun getFilterList(): FilterList = FilterList()
        override suspend fun getMangaDetails(manga: SManga): SManga = throw UnsupportedOperationException()
        override suspend fun getChapterList(manga: SManga): List<SChapter> = throw UnsupportedOperationException()
    }
}
