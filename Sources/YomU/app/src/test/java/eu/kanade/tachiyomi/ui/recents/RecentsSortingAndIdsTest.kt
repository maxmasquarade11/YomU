package eu.kanade.tachiyomi.ui.recents

import eu.kanade.tachiyomi.data.database.models.ChapterHistory
import eu.kanade.tachiyomi.data.database.models.ChapterImpl
import eu.kanade.tachiyomi.data.database.models.HistoryImpl
import org.junit.Assert.assertEquals
import org.junit.Test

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
}
