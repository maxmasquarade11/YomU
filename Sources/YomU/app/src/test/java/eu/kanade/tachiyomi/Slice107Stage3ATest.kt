package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.ui.manga.AltSourceUpdateHint
import eu.kanade.tachiyomi.ui.manga.buildBestAltSourceMigrationMap
import eu.kanade.tachiyomi.ui.manga.pruneAltSourceHint
import eu.kanade.tachiyomi.ui.manga.pruneAltSourceHintsNotInFavorites
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class Slice107Stage3ATest {

    private fun hint(mangaId: Long, sourceId: Long, current: Int, remote: Int) = AltSourceUpdateHint(
        mangaId = mangaId,
        mangaTitle = "Manga $mangaId",
        sourceId = sourceId,
        sourceName = "Source $sourceId",
        currentChapterCount = current,
        remoteChapterCount = remote,
        detectedAtMs = 100L,
    )

    @Test
    fun `buildBestAltSourceMigrationMap picks highest chapter delta per manga and skips empty lists`() {
        val hints = mapOf(
            1L to listOf(hint(1L, 10L, 50, 55), hint(1L, 20L, 50, 72)),
            2L to emptyList(),
            3L to listOf(hint(3L, 30L, 10, 12)),
        )
        assertEquals(mapOf(1L to 20L, 3L to 30L), buildBestAltSourceMigrationMap(hints))
    }

    @Test
    fun `pruneAltSourceHintsNotInFavorites drops migrated or unfavorited manga ids`() {
        val hints = mapOf(
            1L to listOf(hint(1L, 10L, 5, 8)),
            2L to listOf(hint(2L, 20L, 5, 9)),
        )
        val pruned = pruneAltSourceHintsNotInFavorites(hints, setOf(2L))
        assertEquals(setOf(2L), pruned.keys)
    }

    @Test
    fun `pruneAltSourceHint removes last migrated manga leaving empty map`() {
        val hints = mapOf(1L to listOf(hint(1L, 10L, 5, 8)))
        assertTrue(pruneAltSourceHint(hints, 1L).isEmpty())
    }
}
