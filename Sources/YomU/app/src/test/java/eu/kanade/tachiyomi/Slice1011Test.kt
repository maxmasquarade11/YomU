package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.core.preference.Preference
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.setting.SettingsLegacyController
import eu.kanade.tachiyomi.ui.setting.controllers.search.SettingsSearchHelper
import eu.kanade.tachiyomi.util.manga.MangaCoverMetadata
import eu.kanade.tachiyomi.widget.preference.ListMatPreference
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import yokai.domain.ui.UiStyle

class Slice1011Test {

    @Test
    fun `UiStyle fromPreference maps known values and falls back to STOCK`() {
        assertEquals(3, UiStyle.entries.size)
        assertEquals(UiStyle.STOCK, UiStyle.fromPreference("stock"))
        assertEquals(UiStyle.MINIMAL, UiStyle.fromPreference("minimal"))
        assertEquals(UiStyle.BORDERLESS, UiStyle.fromPreference("borderless"))
        assertEquals(UiStyle.STOCK, UiStyle.fromPreference(null))
        assertEquals(UiStyle.STOCK, UiStyle.fromPreference(""))
        assertEquals(UiStyle.STOCK, UiStyle.fromPreference("unknown_style"))
        assertEquals(UiStyle.STOCK, UiStyle.fromPreference("MINIMAL"))
    }

    @Test
    fun `SettingsSearchHelper controllerFactories instantiate all 10 controllers without kotlin-reflect`() {
        val factories = SettingsSearchHelper.controllerFactories
        assertEquals(10, factories.size)
        val classes = factories.map { factory ->
            val instance = factory()
            assertTrue(instance is SettingsLegacyController)
            instance::class
        }.toSet()
        assertEquals(10, classes.size)
    }

    @Test
    fun `ListMatPreference setEntriesAndValues updates both lists and notifies once`() {
        val pref = mockk<ListMatPreference>(relaxed = true)
        every { pref.setEntriesAndValues(any(), any()) } answers { callOriginal() }

        val entries = listOf("Cat A", "Cat B")
        val values = listOf("1", "2")
        pref.setEntriesAndValues(entries, values)

        val entriesField = ListMatPreference::class.java.getDeclaredField("entries").apply { isAccessible = true }
        val valuesField = ListMatPreference::class.java.getDeclaredField("entryValues").apply { isAccessible = true }
        assertEquals(entries, entriesField.get(pref))
        assertEquals(values, valuesField.get(pref))
        verify(exactly = 1) { pref invokeNoArgs "notifyChanged" }
    }

    @Test
    fun `MangaCoverMetadata savePrefs skips writes when not dirty and LruCache handles null keys`() {
        val ratiosPref = mockk<Preference<Set<String>>>(relaxed = true)
        val colorsPref = mockk<Preference<Set<String>>>(relaxed = true)
        every { ratiosPref.get() } returns emptySet()
        every { colorsPref.get() } returns emptySet()
        val prefs = mockk<PreferencesHelper>(relaxed = true)
        every { prefs.coverRatios() } returns ratiosPref
        every { prefs.coverColors() } returns colorsPref

        stopKoin()
        startKoin {
            modules(module { single { prefs } })
        }

        try {
            MangaCoverMetadata.resetForTest()
            assertNull(MangaCoverMetadata.getVibrantColor(null))
            MangaCoverMetadata.setVibrantColor(42L, 0xFF112233.toInt())
            assertEquals(0xFF112233.toInt(), MangaCoverMetadata.getVibrantColor(42L))
            MangaCoverMetadata.setVibrantColor(42L, null)
            assertNull(MangaCoverMetadata.getVibrantColor(42L))

            MangaCoverMetadata.savePrefs()
            verify(exactly = 0) { ratiosPref.set(any()) }
            verify(exactly = 0) { colorsPref.set(any()) }

            MangaCoverMetadata.addCoverRatio(101L, 0.7f)
            MangaCoverMetadata.savePrefs()
            verify(exactly = 1) { ratiosPref.set(any()) }
            verify(exactly = 1) { colorsPref.set(any()) }

            // Re-saving without changes must not write again
            MangaCoverMetadata.savePrefs()
            verify(exactly = 1) { ratiosPref.set(any()) }
            verify(exactly = 1) { colorsPref.set(any()) }

            // Writing the exact same ratio must not mark dirty
            MangaCoverMetadata.addCoverRatio(101L, 0.7f)
            MangaCoverMetadata.savePrefs()
            verify(exactly = 1) { ratiosPref.set(any()) }
        } finally {
            MangaCoverMetadata.resetForTest()
            stopKoin()
        }
    }
}
