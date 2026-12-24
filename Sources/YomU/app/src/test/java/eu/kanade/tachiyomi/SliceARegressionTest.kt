package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.network.dohMullvad
import eu.kanade.tachiyomi.network.parseCookieNames
import eu.kanade.tachiyomi.ui.library.pickTwoDistinctTags
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import kotlin.random.Random

class SliceARegressionTest {

    @Test
    fun `dohMullvad builds client without URL parse error`() {
        val client = OkHttpClient.Builder()
            .dohMullvad()
            .build()
        assertNotNull(client.dns)
    }

    @Test
    fun `parseCookieNames trims whitespace and skips blanks`() {
        assertEquals(
            listOf("a", "cf_clearance", "b"),
            parseCookieNames("a=1; cf_clearance=xyz;  b=2; "),
        )
        assertEquals(emptyList<String>(), parseCookieNames("   ;  "))
    }

    @Test
    fun `pickTwoDistinctTags terminates for 7 tags and handles small lists`() {
        val seven = listOf("a", "bb", "cc", "dd", "ee", "ff", "gg")
        val pair = pickTwoDistinctTags(seven, Random(0))
        assertNotNull(pair)
        assertNotEquals(pair!!.first, pair.second)

        assertNull(pickTwoDistinctTags(emptyList(), Random(0)))
        assertNull(pickTwoDistinctTags(listOf("only"), Random(0)))
    }
}
