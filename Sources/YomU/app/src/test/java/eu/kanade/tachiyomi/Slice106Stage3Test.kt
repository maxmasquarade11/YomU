package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.ui.source.globalsearch.shouldResolveExtensionIntentOnViewCreated
import eu.kanade.tachiyomi.util.system.DisplayModeSpec
import eu.kanade.tachiyomi.util.system.selectDisplayModeId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class Slice106Stage3Test {

    @Test
    fun `selectDisplayModeId returns 0 when no mode matches current physical resolution`() {
        val modes = listOf(
            DisplayModeSpec(modeId = 1, physicalWidth = 720, physicalHeight = 1600, refreshRate = 60.0f),
            DisplayModeSpec(modeId = 2, physicalWidth = 720, physicalHeight = 1600, refreshRate = 120.0f),
        )
        assertEquals(0, selectDisplayModeId(targetHz = 120, currentWidth = 1080, currentHeight = 2400, modes = modes))
        assertEquals(0, selectDisplayModeId(targetHz = 60, currentWidth = 1080, currentHeight = 2400, modes = modes))
    }

    @Test
    fun `shouldResolveExtensionIntentOnViewCreated skips when extensionFilter is set or query is blank`() {
        assertFalse(shouldResolveExtensionIntentOnViewCreated("https://example.com/manga/1", "eu.kanade.tachiyomi.extension.en.example"))
        assertFalse(shouldResolveExtensionIntentOnViewCreated(null, null))
        assertFalse(shouldResolveExtensionIntentOnViewCreated("", null))
        assertFalse(shouldResolveExtensionIntentOnViewCreated("   ", null))
        assertTrue(shouldResolveExtensionIntentOnViewCreated("https://example.com/manga/1", null))
    }
}
