package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.data.updater.clampCustomLibraryUpdateHours
import eu.kanade.tachiyomi.data.updater.shouldCheckForUpdatesNow
import eu.kanade.tachiyomi.data.updater.shouldShowPendingUpdateDialog
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.manga.encodeNotifiedChapterMap
import eu.kanade.tachiyomi.ui.manga.parseNotifiedChapterMap
import eu.kanade.tachiyomi.ui.manga.selectConfiguredExtraUpdateSources
import eu.kanade.tachiyomi.ui.manga.shouldNotifyAlternativeChapter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class Slice105FeaturesTest {

    private fun fakeSource(id: Long, name: String, lang: String = "ru"): CatalogueSource {
        return object : CatalogueSource {
            override val id: Long = id
            override val name: String = name
            override val lang: String = lang
            override val supportsLatest: Boolean = false
            override suspend fun getMangaDetails(manga: SManga): SManga = manga
            override suspend fun getChapterList(manga: SManga): List<SChapter> = emptyList()
            override suspend fun getPageList(chapter: SChapter) = emptyList<eu.kanade.tachiyomi.source.model.Page>()
            override suspend fun getPopularManga(page: Int): MangasPage = MangasPage(emptyList(), false)
            override suspend fun getSearchManga(page: Int, query: String, filters: FilterList): MangasPage = MangasPage(emptyList(), false)
            override suspend fun getLatestUpdates(page: Int): MangasPage = MangasPage(emptyList(), false)
            override fun getFilterList(): FilterList = FilterList()
        }
    }

    @Test
    fun `selectConfiguredExtraUpdateSources returns empty when nothing selected`() {
        val sources = listOf(fakeSource(1L, "Alpha"), fakeSource(2L, "Beta"))
        val selected = selectConfiguredExtraUpdateSources(
            allSources = sources,
            currentSourceId = 1L,
            selectedSourceIds = emptySet(),
        )
        assertTrue(selected.isEmpty())
    }

    @Test
    fun `selectConfiguredExtraUpdateSources excludes current and local and sorts by name`() {
        val sources = listOf(
            fakeSource(LocalSource.ID, "Local"),
            fakeSource(1L, "Current"),
            fakeSource(2L, "zeta"),
            fakeSource(3L, "Alpha"),
            fakeSource(4L, "Unselected"),
        )
        val selected = selectConfiguredExtraUpdateSources(
            allSources = sources,
            currentSourceId = 1L,
            selectedSourceIds = setOf(LocalSource.ID.toString(), "1", "2", "3"),
        )
        assertEquals(listOf("Alpha", "zeta"), selected.map { it.name })
    }

    @Test
    fun `notified chapter map round trips and ignores malformed entries`() {
        val parsed = parseNotifiedChapterMap(setOf("10:20:55", "bad", "1:2:abc", "7:8:9:10"))
        assertEquals(mapOf((10L to 20L) to 55), parsed)
        assertEquals(setOf("10:20:55"), encodeNotifiedChapterMap(parsed))
    }

    @Test
    fun `shouldNotifyAlternativeChapter deduplicates previously notified counts`() {
        assertFalse(shouldNotifyAlternativeChapter(currentCount = 10, remoteCount = 10, lastNotifiedCount = null))
        assertTrue(shouldNotifyAlternativeChapter(currentCount = 10, remoteCount = 12, lastNotifiedCount = null))
        assertFalse(shouldNotifyAlternativeChapter(currentCount = 10, remoteCount = 12, lastNotifiedCount = 12))
        assertFalse(shouldNotifyAlternativeChapter(currentCount = 10, remoteCount = 11, lastNotifiedCount = 12))
        assertTrue(shouldNotifyAlternativeChapter(currentCount = 10, remoteCount = 13, lastNotifiedCount = 12))
    }

    @Test
    fun `clampCustomLibraryUpdateHours accepts only 1 to 168`() {
        assertNull(clampCustomLibraryUpdateHours(""))
        assertNull(clampCustomLibraryUpdateHours("0"))
        assertEquals(1, clampCustomLibraryUpdateHours("1"))
        assertEquals(4, clampCustomLibraryUpdateHours(" 4 "))
        assertEquals(168, clampCustomLibraryUpdateHours("168"))
        assertNull(clampCustomLibraryUpdateHours("169"))
        assertNull(clampCustomLibraryUpdateHours("abc"))
    }

    @Test
    fun `shouldCheckForUpdatesNow respects throttle unless user prompted`() {
        val interval = 12L * 60 * 60 * 1000
        assertTrue(shouldCheckForUpdatesNow(nowMs = 100, lastCheckMs = 0, minIntervalMs = interval, isUserPrompt = true))
        assertFalse(shouldCheckForUpdatesNow(nowMs = interval - 1, lastCheckMs = 0, minIntervalMs = interval, isUserPrompt = false))
        assertTrue(shouldCheckForUpdatesNow(nowMs = interval, lastCheckMs = 0, minIntervalMs = interval, isUserPrompt = false))
    }

    @Test
    fun `shouldShowPendingUpdateDialog checks version order and last prompted`() {
        assertTrue(shouldShowPendingUpdateDialog("1.0.5", "1.0.4", ""))
        assertFalse(shouldShowPendingUpdateDialog("1.0.5", "1.0.4", "1.0.5"))
        assertFalse(shouldShowPendingUpdateDialog("1.0.4", "1.0.4", ""))
        assertFalse(shouldShowPendingUpdateDialog("1.0.3", "1.0.4", ""))
        assertFalse(shouldShowPendingUpdateDialog("", "1.0.4", ""))
        assertFalse(shouldShowPendingUpdateDialog("not-a-version", "1.0.4", ""))
    }
}
