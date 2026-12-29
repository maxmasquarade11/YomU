package eu.kanade.tachiyomi.widget.preference

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ListMatPreferenceStoreTest {

    private val values = listOf("OFF", "CPU_LANCZOS3", "CPU_CATMULL_ROM", "AI_GPU")

    @Test
    fun `preferenceStore value wins even when isPersistent is false`() {
        val index = ListMatPreference.resolveSelectedIndex(
            entryValues = values,
            preferenceStoreValue = "AI_GPU",
            isPersistent = false,
            hasDataStore = false,
            tempValue = null,
            tempEntry = null,
            persistedValue = null,
            defaultValue = "OFF",
        )
        assertEquals(3, index)
    }

    @Test
    fun `preferenceStore value overrides stale tempValue and tempEntry`() {
        val index = ListMatPreference.resolveSelectedIndex(
            entryValues = values,
            preferenceStoreValue = "CPU_LANCZOS3",
            isPersistent = false,
            hasDataStore = false,
            tempValue = 0,
            tempEntry = "OFF",
            persistedValue = "OFF",
            defaultValue = "OFF",
        )
        assertEquals(1, index)
    }

    @Test
    fun `falls back to tempValue when preferenceStore is null`() {
        val index = ListMatPreference.resolveSelectedIndex(
            entryValues = values,
            preferenceStoreValue = null,
            isPersistent = false,
            hasDataStore = false,
            tempValue = 2,
            tempEntry = "CPU_CATMULL_ROM",
            persistedValue = null,
            defaultValue = "OFF",
        )
        assertEquals(2, index)
    }

    @Test
    fun `falls back to defaultValue when non-persistent without preferenceStore or temp`() {
        val index = ListMatPreference.resolveSelectedIndex(
            entryValues = values,
            preferenceStoreValue = null,
            isPersistent = false,
            hasDataStore = false,
            tempValue = null,
            tempEntry = null,
            persistedValue = "AI_GPU",
            defaultValue = "OFF",
        )
        assertEquals(0, index)
    }

    @Test
    fun `uses persistedValue when persistent without preferenceStore`() {
        val index = ListMatPreference.resolveSelectedIndex(
            entryValues = values,
            preferenceStoreValue = null,
            isPersistent = true,
            hasDataStore = false,
            tempValue = null,
            tempEntry = null,
            persistedValue = "AI_GPU",
            defaultValue = "OFF",
        )
        assertEquals(3, index)
    }
}
