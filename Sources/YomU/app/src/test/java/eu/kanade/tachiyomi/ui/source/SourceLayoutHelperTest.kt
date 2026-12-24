package eu.kanade.tachiyomi.ui.source

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SourceLayoutHelperTest {

    @Test
    fun `computeSourceGridSpanCount returns 2 for phones and 3 for tablets`() {
        assertEquals(2, computeSourceGridSpanCount(320))
        assertEquals(2, computeSourceGridSpanCount(411))
        assertEquals(2, computeSourceGridSpanCount(599))
        assertEquals(3, computeSourceGridSpanCount(600))
        assertEquals(3, computeSourceGridSpanCount(840))
    }

    @Test
    fun `resolveSourceSpanSize spans full width for headers last used and single-item sections`() {
        assertEquals(
            2,
            resolveSourceSpanSize(isHeader = true, headerCode = "ru", sectionItemCount = 11, totalSpanCount = 2),
        )
        assertEquals(
            3,
            resolveSourceSpanSize(isHeader = true, headerCode = null, sectionItemCount = 0, totalSpanCount = 3),
        )
        assertEquals(
            2,
            resolveSourceSpanSize(
                isHeader = false,
                headerCode = SourcePresenter.LAST_USED_KEY,
                sectionItemCount = 0,
                totalSpanCount = 2,
            ),
        )
        assertEquals(
            2,
            resolveSourceSpanSize(isHeader = false, headerCode = "all", sectionItemCount = 1, totalSpanCount = 2),
        )
        assertEquals(
            2,
            resolveSourceSpanSize(isHeader = false, headerCode = "other", sectionItemCount = 1, totalSpanCount = 2),
        )
        assertEquals(
            2,
            resolveSourceSpanSize(
                isHeader = false,
                headerCode = SourcePresenter.PINNED_KEY,
                sectionItemCount = 1,
                totalSpanCount = 2,
            ),
        )
        assertEquals(
            1,
            resolveSourceSpanSize(
                isHeader = false,
                headerCode = SourcePresenter.PINNED_KEY,
                sectionItemCount = 2,
                totalSpanCount = 2,
            ),
        )
        assertEquals(
            1,
            resolveSourceSpanSize(isHeader = false, headerCode = "ru", sectionItemCount = 11, totalSpanCount = 3),
        )
    }

    @Test
    fun `shouldShowSourceLanguageSubtitle only shows for non-local pinned and last used`() {
        assertTrue(shouldShowSourceLanguageSubtitle(isLocalSource = false, headerCode = SourcePresenter.PINNED_KEY))
        assertTrue(shouldShowSourceLanguageSubtitle(isLocalSource = false, headerCode = SourcePresenter.LAST_USED_KEY))
        assertFalse(shouldShowSourceLanguageSubtitle(isLocalSource = true, headerCode = SourcePresenter.PINNED_KEY))
        assertFalse(shouldShowSourceLanguageSubtitle(isLocalSource = true, headerCode = SourcePresenter.LAST_USED_KEY))
        assertFalse(shouldShowSourceLanguageSubtitle(isLocalSource = false, headerCode = "ru"))
        assertFalse(shouldShowSourceLanguageSubtitle(isLocalSource = false, headerCode = null))
    }

    @Test
    fun `buildSourceMenuActions returns expected actions for all flag combinations`() {
        assertEquals(
            listOf(SourceMenuAction.PIN, SourceMenuAction.LATEST, SourceMenuAction.HIDE),
            buildSourceMenuActions(isPinned = false, supportsLatest = true, isLocalSource = false),
        )
        assertEquals(
            listOf(SourceMenuAction.UNPIN, SourceMenuAction.LATEST, SourceMenuAction.HIDE),
            buildSourceMenuActions(isPinned = true, supportsLatest = true, isLocalSource = false),
        )
        assertEquals(
            listOf(SourceMenuAction.PIN, SourceMenuAction.HIDE),
            buildSourceMenuActions(isPinned = false, supportsLatest = false, isLocalSource = false),
        )
        assertEquals(
            listOf(SourceMenuAction.PIN, SourceMenuAction.LATEST),
            buildSourceMenuActions(isPinned = false, supportsLatest = true, isLocalSource = true),
        )
        assertEquals(
            listOf(SourceMenuAction.UNPIN),
            buildSourceMenuActions(isPinned = true, supportsLatest = false, isLocalSource = true),
        )
    }
}
