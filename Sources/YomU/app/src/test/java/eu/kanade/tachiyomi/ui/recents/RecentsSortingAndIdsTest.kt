package eu.kanade.tachiyomi.ui.recents

import eu.kanade.tachiyomi.data.database.models.ChapterHistory
import eu.kanade.tachiyomi.data.database.models.ChapterImpl
import eu.kanade.tachiyomi.data.database.models.HistoryImpl
import eu.kanade.tachiyomi.data.database.models.MangaChapterHistory
import eu.kanade.tachiyomi.data.database.models.MangaImpl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RecentsSortingAndIdsTest {

    @Test
    fun historyChapterComparatorSortsDescendingWithNullHistoryLast() {
        val newest = ChapterHistory(
            ChapterImpl().apply { id = 1L },
            HistoryImpl().apply { last_read = 300L },
        )
        val oldest = ChapterHistory(
            ChapterImpl().apply { id = 2L },
            HistoryImpl().apply { last_read = 100L },
        )
        val missingHistory = ChapterHistory(
            ChapterImpl().apply { id = 3L },
            null,
        )
        val middle = ChapterHistory(
            ChapterImpl().apply { id = 4L },
            HistoryImpl().apply { last_read = 200L },
        )

        val sorted = listOf(missingHistory, oldest, newest, middle)
            .sortedWith(RecentsPresenter.HISTORY_CHAPTER_COMPARATOR)

        assertEquals(listOf(1L, 4L, 2L, 3L), sorted.map { it.chapter.id })
    }

    @Test
    fun recentMangaHeaderEqualsMatchesSameTypeOnly() {
        val h0a = RecentMangaHeaderItem(RecentMangaHeaderItem.CONTINUE_READING)
        val h0b = RecentMangaHeaderItem(RecentMangaHeaderItem.CONTINUE_READING)
        val h1 = RecentMangaHeaderItem(RecentMangaHeaderItem.NEW_CHAPTERS)

        assertTrue(h0a == h0b)
        assertFalse(h0a == h1)
        assertFalse(h0a.equals("not-a-header"))
    }

    @Test
    fun recentHeadersFootersAndChaptersHaveDistinctStableIds() {
        val headers = listOf(
            RecentMangaHeaderItem(RecentMangaHeaderItem.CONTINUE_READING),
            RecentMangaHeaderItem(RecentMangaHeaderItem.NEW_CHAPTERS),
            RecentMangaHeaderItem(RecentMangaHeaderItem.NEWLY_ADDED),
        )
        val footers = headers.map { RecentMangaItem(header = it) }
        val chapters = listOf(0L, 1L, 2L).map { id ->
            val mch = MangaChapterHistory(MangaImpl().apply { this.id = id + 100L }, ChapterImpl(), HistoryImpl())
            RecentMangaItem(mch = mch, chapter = ChapterImpl().apply { this.id = id }, header = headers[0])
        }
        val unlinked = listOf(0L, 1L, 2L).map { mangaId ->
            val mch = MangaChapterHistory(MangaImpl().apply { this.id = mangaId }, ChapterImpl(), HistoryImpl())
            RecentMangaItem(mch = mch, chapter = ChapterImpl().apply { id = null }, header = headers[2])
        }

        val allIds = (headers + footers + chapters + unlinked).map { it.hashCode() }
        assertEquals(allIds.size, allIds.toSet().size)
    }
}
