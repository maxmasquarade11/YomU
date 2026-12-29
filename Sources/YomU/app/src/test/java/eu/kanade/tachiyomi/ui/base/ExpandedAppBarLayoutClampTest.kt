package eu.kanade.tachiyomi.ui.base

import eu.kanade.tachiyomi.ui.base.ExpandedAppBarLayout.ToolbarState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExpandedAppBarLayoutClampTest {

    @Test
    fun `tablet compact toolbar with lingering visible tabs stays at zero`() {
        val result = ExpandedAppBarLayout.computeClampedTranslationY(
            translationY = 0f,
            realHeight = 200f,
            minTabletHeight = 356, // 200 + 156 lingering tab bar
            top = 0,
            isTablet = true,
            compactSearchMode = false,
            toolbarMode = ToolbarState.COMPACT,
            dontFullyHideToolbar = true,
            useLargeToolbar = true,
        )
        assertEquals(0f, result, 0f)
    }

    @Test
    fun `tablet expanded toolbar clamps within negative to zero range`() {
        val realHeight = 520f
        val minTabletHeight = 200
        val expectedMin = -realHeight + minTabletHeight

        assertEquals(
            expectedMin,
            ExpandedAppBarLayout.computeClampedTranslationY(
                translationY = -999f,
                realHeight = realHeight,
                minTabletHeight = minTabletHeight,
                top = 0,
                isTablet = true,
                compactSearchMode = false,
                toolbarMode = ToolbarState.EXPANDED,
                dontFullyHideToolbar = true,
                useLargeToolbar = true,
            ),
            0f,
        )

        assertEquals(
            -120f,
            ExpandedAppBarLayout.computeClampedTranslationY(
                translationY = -120f,
                realHeight = realHeight,
                minTabletHeight = minTabletHeight,
                top = 0,
                isTablet = true,
                compactSearchMode = false,
                toolbarMode = ToolbarState.EXPANDED,
                dontFullyHideToolbar = true,
                useLargeToolbar = true,
            ),
            0f,
        )

        assertEquals(
            0f,
            ExpandedAppBarLayout.computeClampedTranslationY(
                translationY = 80f,
                realHeight = realHeight,
                minTabletHeight = minTabletHeight,
                top = 0,
                isTablet = true,
                compactSearchMode = false,
                toolbarMode = ToolbarState.EXPANDED,
                dontFullyHideToolbar = true,
                useLargeToolbar = true,
            ),
            0f,
        )
    }

    @Test
    fun `inverted min greater than max bounds never return positive translationY`() {
        val result = ExpandedAppBarLayout.computeClampedTranslationY(
            translationY = 0f,
            realHeight = 200f,
            minTabletHeight = 356,
            top = 0,
            isTablet = true,
            compactSearchMode = false,
            toolbarMode = ToolbarState.EXPANDED,
            dontFullyHideToolbar = true,
            useLargeToolbar = true,
        )
        assertTrue(result <= 0f, "Expected translationY <= 0f but was $result")
        assertEquals(0f, result, 0f)
    }

    @Test
    fun `compact search mode caps maxY at zero`() {
        val result = ExpandedAppBarLayout.computeClampedTranslationY(
            translationY = 10f,
            realHeight = 200f,
            minTabletHeight = 260,
            top = 50,
            isTablet = true,
            compactSearchMode = true,
            toolbarMode = ToolbarState.EXPANDED,
            dontFullyHideToolbar = true,
            useLargeToolbar = true,
        )
        assertEquals(0f, result, 0f)
    }
}
