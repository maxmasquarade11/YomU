package eu.kanade.tachiyomi.util.system

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DisplayRefreshRateTest {

    private val phoneModes = listOf(
        DisplayModeSpec(modeId = 1, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 60.0f),
        DisplayModeSpec(modeId = 2, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 90.0f),
        DisplayModeSpec(modeId = 3, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 120.0f),
        DisplayModeSpec(modeId = 4, physicalWidth = 720, physicalHeight = 1600, refreshRate = 120.0f),
    )

    @Test
    fun `returns 0 for auto or empty modes`() {
        assertEquals(0, selectDisplayModeId(0, 1080, 2400, phoneModes))
        assertEquals(0, selectDisplayModeId(-1, 1080, 2400, phoneModes))
        assertEquals(0, selectDisplayModeId(60, 1080, 2400, emptyList()))
    }

    @Test
    fun `selects exact matching mode at current resolution`() {
        assertEquals(1, selectDisplayModeId(60, 1080, 2400, phoneModes))
        assertEquals(3, selectDisplayModeId(120, 1080, 2400, phoneModes))
    }

    @Test
    fun `accepts near match within 3 hz tolerance`() {
        val fractionalModes = listOf(
            DisplayModeSpec(modeId = 10, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 59.94f),
            DisplayModeSpec(modeId = 11, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 119.88f),
        )
        assertEquals(10, selectDisplayModeId(60, 1080, 2400, fractionalModes))
        assertEquals(11, selectDisplayModeId(120, 1080, 2400, fractionalModes))
    }

    @Test
    fun `falls back to highest mode not exceeding target when exact missing`() {
        val cappedModes = listOf(
            DisplayModeSpec(modeId = 20, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 60.0f),
            DisplayModeSpec(modeId = 21, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 90.0f),
        )
        assertEquals(21, selectDisplayModeId(120, 1080, 2400, cappedModes))
    }

    @Test
    fun `falls back to closest overall mode when all exceed target`() {
        val highOnly = listOf(
            DisplayModeSpec(modeId = 30, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 90.0f),
            DisplayModeSpec(modeId = 31, physicalWidth = 1080, physicalHeight = 2400, refreshRate = 120.0f),
        )
        assertEquals(30, selectDisplayModeId(60, 1080, 2400, highOnly))
    }
}
