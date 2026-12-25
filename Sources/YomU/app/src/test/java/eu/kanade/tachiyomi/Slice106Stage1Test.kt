package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.data.updater.PendingAppUpdate
import eu.kanade.tachiyomi.data.updater.hasAvailablePendingUpdate
import eu.kanade.tachiyomi.data.updater.parseAvailablePendingUpdate
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.manga.AltSourceUpdateHint
import eu.kanade.tachiyomi.ui.manga.encodeAltSourceHints
import eu.kanade.tachiyomi.ui.manga.mergeAltSourceHints
import eu.kanade.tachiyomi.ui.manga.parseAltSourceHints
import eu.kanade.tachiyomi.ui.manga.pruneAltSourceHint
import eu.kanade.tachiyomi.ui.manga.selectCandidateSourcesForBetterCheck
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class Slice106Stage1Test {

    @Test
    fun `parseAvailablePendingUpdate returns update only when newer`() {
        val raw = Json.encodeToString(
            PendingAppUpdate.serializer(),
            PendingAppUpdate(
                version = "1.0.6",
                info = "Fixes",
                downloadLink = "https://example.com/app.apk",
                releaseLink = "https://example.com/release",
                downloadDigest = "sha256:abc",
                preRelease = false,
            ),
        )
        assertNotNull(parseAvailablePendingUpdate(raw, "1.0.5"))
        assertTrue(hasAvailablePendingUpdate(raw, "1.0.5"))
        assertNull(parseAvailablePendingUpdate(raw, "1.0.6"))
        assertFalse(hasAvailablePendingUpdate(raw, "1.0.6"))
        assertNull(parseAvailablePendingUpdate(raw, "1.0.7"))
        assertNull(parseAvailablePendingUpdate("", "1.0.5"))
        assertNull(parseAvailablePendingUpdate("{bad json", "1.0.5"))
    }

    @Test
    fun `alt source hints round trip, merge, sort desc, and auto-prune when caught up`() {
        val old = mapOf(
            1L to listOf(
                AltSourceUpdateHint(1L, "Alpha", 10L, "SrcA", 20, 15, 100L),
                AltSourceUpdateHint(1L, "Alpha", 20L, "SrcB", 18, 15, 100L),
            ),
        )
        val encoded = encodeAltSourceHints(old)
        val decoded = parseAltSourceHints(encoded)
        assertEquals(listOf(10L, 20L), decoded[1L]?.map { it.sourceId })

        val fresh = listOf(
            AltSourceUpdateHint(1L, "Alpha", 30L, "SrcC", 25, 18, 200L),
        )
        val merged = mergeAltSourceHints(decoded, fresh, mapOf(1L to 18))
        // SrcB had 18 chapters and current caught up to 18 -> pruned!
        assertEquals(listOf(30L, 10L), merged[1L]?.map { it.sourceId })

        val prunedOne = pruneAltSourceHint(merged, 1L, 30L)
        assertEquals(listOf(10L), prunedOne[1L]?.map { it.sourceId })

        val prunedAll = pruneAltSourceHint(prunedOne, 1L)
        assertTrue(prunedAll.isEmpty())
        assertEquals("", encodeAltSourceHints(prunedAll))
    }

    private fun fakeSource(id: Long, name: String, lang: String): CatalogueSource = object : CatalogueSource {
        override val id: Long = id
        override val name: String = name
        override val lang: String = lang
        override val supportsLatest: Boolean = false
        override suspend fun getMangaDetails(manga: SManga): SManga = manga
        override suspend fun getChapterList(manga: SManga): List<SChapter> = emptyList()
        override suspend fun getPageList(chapter: SChapter): List<Page> = emptyList()
        override suspend fun getPopularManga(page: Int): MangasPage = MangasPage(emptyList(), false)
        override suspend fun getSearchManga(page: Int, query: String, filters: FilterList): MangasPage = MangasPage(emptyList(), false)
        override suspend fun getLatestUpdates(page: Int): MangasPage = MangasPage(emptyList(), false)
        override fun getFilterList(): FilterList = FilterList()
    }

    @Test
    fun `selectCandidateSourcesForBetterCheck includes currentLang even if disabled, prioritizes preferred, caps at 12`() {
        val sources = (1L..15L).map { idx -> fakeSource(idx, "Source$idx", "ru") }
        val result = selectCandidateSourcesForBetterCheck(
            allSources = sources,
            currentSourceId = 1L,
            currentLang = "ru",
            enabledLanguages = setOf("en"),
            hiddenSourceIds = emptySet(),
            pinnedSourceIds = setOf("14"),
            preferredSourceIds = setOf("13"),
        )
        assertEquals(12, result.size)
        assertEquals(14L, result[0].id)
        assertEquals(13L, result[1].id)
    }
}
