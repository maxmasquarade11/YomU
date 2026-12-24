package eu.kanade.tachiyomi.ui.manga

import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.source.model.SManga
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class BetterSourceHelperTest {

    private fun fakeSource(id: Long, name: String, lang: String): CatalogueSource {
        val source = mockk<CatalogueSource>()
        every { source.id } returns id
        every { source.name } returns name
        every { source.lang } returns lang
        return source
    }

    private fun fakeSManga(title: String, url: String = "/m/$title"): SManga {
        return SManga.create().apply {
            this.title = title
            this.url = url
        }
    }

    @Test
    fun `selectCandidateSourcesForBetterCheck excludes current local hidden and prefers same lang pinned`() {
        val sources = listOf(
            fakeSource(1L, "Current", "ru"),
            fakeSource(LocalSource.ID, "Local", "other"),
            fakeSource(2L, "Hidden", "ru"),
            fakeSource(3L, "BetaRu", "ru"),
            fakeSource(4L, "PinnedRu", "ru"),
            fakeSource(5L, "AlphaRu", "ru"),
            fakeSource(6L, "EngSource", "en"),
            fakeSource(7L, "DisabledFr", "fr"),
        )

        val picked = selectCandidateSourcesForBetterCheck(
            allSources = sources,
            currentSourceId = 1L,
            currentLang = "ru",
            enabledLanguages = setOf("ru", "en"),
            hiddenSourceIds = setOf("2"),
            pinnedSourceIds = setOf("4"),
            maxCandidates = 6,
        )

        assertEquals(listOf(4L, 5L, 3L), picked.map { it.id })
    }

    @Test
    fun `selectCandidateSourcesForBetterCheck falls back to other enabled languages when same lang empty`() {
        val sources = listOf(
            fakeSource(1L, "Current", "ru"),
            fakeSource(6L, "EngSource", "en"),
        )

        val picked = selectCandidateSourcesForBetterCheck(
            allSources = sources,
            currentSourceId = 1L,
            currentLang = "ru",
            enabledLanguages = setOf("ru", "en"),
            hiddenSourceIds = emptySet(),
            pinnedSourceIds = emptySet(),
        )

        assertEquals(listOf(6L), picked.map { it.id })
    }

    @Test
    fun `findBestTitleMatch prefers exact match and filters low similarity`() {
        val exact = fakeSManga("Solo Leveling")
        val near = fakeSManga("Solo Leveling: Ragnarok")
        val unrelated = fakeSManga("One Piece")

        assertEquals(exact, findBestTitleMatch("solo leveling", listOf(near, exact, unrelated)))
        assertNull(findBestTitleMatch("Berserk", listOf(unrelated)))
        assertNull(findBestTitleMatch("   ", listOf(exact)))
    }

    @Test
    fun `rankBetterSourceAlternatives filters strictly greater and sorts by count latest pin name`() {
        val s1 = fakeSource(1L, "Alpha", "ru")
        val s2 = fakeSource(2L, "Beta", "ru")
        val s3 = fakeSource(3L, "Gamma", "ru")
        val s4 = fakeSource(4L, "Pinned", "ru")

        val ranked = rankBetterSourceAlternatives(
            alternatives = listOf(
                BetterSourceAlternative(s1, fakeSManga("M"), chapterCount = 50, extraChapters = 0, latestChapterNumber = 50f),
                BetterSourceAlternative(s2, fakeSManga("M"), chapterCount = 70, extraChapters = 20, latestChapterNumber = 68f),
                BetterSourceAlternative(s3, fakeSManga("M"), chapterCount = 70, extraChapters = 20, latestChapterNumber = 70f),
                BetterSourceAlternative(s4, fakeSManga("M"), chapterCount = 65, extraChapters = 15, latestChapterNumber = 65f),
            ),
            currentChapterCount = 50,
            pinnedSourceIds = setOf("4"),
        )

        assertEquals(listOf(3L, 2L, 4L), ranked.map { it.source.id })
    }
}
