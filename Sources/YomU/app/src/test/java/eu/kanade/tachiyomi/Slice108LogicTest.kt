package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.data.track.kitsu.KitsuDateHelper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class Slice108LogicTest {

    @Test
    fun kitsuDateHelperRoundTripsUtcTimestamps() {
        val iso = "2026-05-10T12:34:56.789Z"
        val millis = KitsuDateHelper.parse(iso)
        assertEquals(iso, KitsuDateHelper.convert(millis))
    }

    @Test
    fun kitsuDateHelperHandlesNullInvalidAndNonPositiveValues() {
        assertEquals(0L, KitsuDateHelper.parse(null))
        assertEquals(0L, KitsuDateHelper.parse("  "))
        assertEquals(0L, KitsuDateHelper.parse("not-a-date"))
        assertNull(KitsuDateHelper.convert(0L))
        assertNull(KitsuDateHelper.convert(-5L))
    }
}
