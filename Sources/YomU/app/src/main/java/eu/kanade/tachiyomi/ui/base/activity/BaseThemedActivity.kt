package eu.kanade.tachiyomi.ui.base.activity

import android.content.res.Resources
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.util.system.Themes
import eu.kanade.tachiyomi.util.system.applyPreferredRefreshRate
import eu.kanade.tachiyomi.util.system.getThemeWithExtras
import eu.kanade.tachiyomi.util.system.setLocaleByAppCompat
import eu.kanade.tachiyomi.util.system.setThemeByPref
import uy.kohesive.injekt.injectLazy
import yokai.domain.ui.UiStyle

abstract class BaseThemedActivity : AppCompatActivity() {

    val preferences: PreferencesHelper by injectLazy()
    private var updatedTheme: Resources.Theme? = null
    private var appliedThemeKey: Triple<Themes, Boolean, UiStyle>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        setLocaleByAppCompat()
        updatedTheme = null
        appliedThemeKey = null
        setThemeByPref(preferences)
        super.onCreate(savedInstanceState)
        applyPreferredRefreshRate(preferences.displayRefreshRate().get())
    }

    override fun onResume() {
        super.onResume()
        applyPreferredRefreshRate(preferences.displayRefreshRate().get())
    }

    override fun getTheme(): Resources.Theme {
        val (newTheme, key) = getThemeWithExtras(super.getTheme(), preferences, updatedTheme, appliedThemeKey)
        updatedTheme = newTheme
        appliedThemeKey = key
        return newTheme
    }
}
