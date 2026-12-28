package eu.kanade.tachiyomi.util.system

import android.content.Context
import android.content.res.Resources
import android.graphics.Color
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.view.WindowInsetsControllerCompat
import androidx.preference.PreferenceManager
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.preference.PreferenceKeys
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.reader.settings.ReaderBackgroundColor
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import yokai.domain.ui.UiPreferences
import yokai.domain.ui.UiStyle

object ThemeUtil {

    /** Migration method */
    fun convertNewThemes(context: Context) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val lightTheme = prefs.getString(PreferenceKeys.lightTheme, "DEFAULT")
        val darkTheme = prefs.getString(PreferenceKeys.darkTheme, "DEFAULT")

        prefs.edit {
            putString(
                PreferenceKeys.lightTheme,
                when (lightTheme) {
                    "SPRING" -> Themes.SPRING_AND_DUSK
                    "STRAWBERRY_DAIQUIRI" -> Themes.STRAWBERRIES
                    else -> null
                }?.name,
            )
            putString(
                PreferenceKeys.darkTheme,
                when (darkTheme) {
                    "DUSK" -> Themes.SPRING_AND_DUSK
                    "CHOCOLATE_STRAWBERRIES" -> Themes.STRAWBERRIES
                    else -> null
                }?.name,
            )
        }
    }

    fun isPitchBlack(context: Context): Boolean {
        val preferences: PreferencesHelper by injectLazy()
        return context.isDarkMode(preferences) && preferences.themeDarkAmoled().get()
    }

    fun readerBackgroundColor(theme: Int, default: Int = Color.WHITE): Int {
        return when (ReaderBackgroundColor.fromPreference(theme)) {
            ReaderBackgroundColor.GRAY -> Color.rgb(32, 33, 37)
            ReaderBackgroundColor.BLACK -> Color.BLACK
            ReaderBackgroundColor.WHITE -> Color.WHITE
            else -> default
        }
    }

    fun readerContentColor(theme: Int, default: Int = Color.BLACK): Int {
        return when (ReaderBackgroundColor.fromPreference(theme)) {
            ReaderBackgroundColor.GRAY -> Color.WHITE
            ReaderBackgroundColor.BLACK -> Color.WHITE
            ReaderBackgroundColor.WHITE -> Color.BLACK
            else -> default
        }
    }
}

fun AppCompatActivity.setThemeByPref(preferences: PreferencesHelper) {
    setTheme(getPrefTheme(preferences).styleRes)
    val wic = WindowInsetsControllerCompat(window, window.decorView)
    wic.isAppearanceLightStatusBars = !isDarkMode(preferences)
    wic.isAppearanceLightNavigationBars = !isDarkMode(preferences)
}

fun Context.getPrefUiStyle(): UiStyle {
    return try {
        UiStyle.fromPreference(Injekt.get<UiPreferences>().uiStyle().get())
    } catch (_: Exception) {
        UiStyle.STOCK
    }
}

fun AppCompatActivity.getThemeWithExtras(
    theme: Resources.Theme,
    preferences: PreferencesHelper,
    oldTheme: Resources.Theme?,
    oldKey: Triple<Themes, Boolean, UiStyle>?,
): Pair<Resources.Theme, Triple<Themes, Boolean, UiStyle>> {
    val activeTheme = getPrefTheme(preferences)
    val useAmoled = isDarkMode(preferences) && preferences.themeDarkAmoled().get()
    val uiStyle = getPrefUiStyle()
    val key = Triple(activeTheme, useAmoled, uiStyle)
    if (oldTheme != null && oldKey == key) {
        return oldTheme to key
    }
    if (useAmoled) {
        theme.applyStyle(R.style.ThemeOverlay_Tachiyomi_Amoled, true)
    }
    if (uiStyle.overlayRes != 0) {
        theme.applyStyle(uiStyle.overlayRes, true)
    }
    return theme to key
}

fun Context.isDarkMode(preferences: PreferencesHelper): Boolean {
    return when (preferences.nightMode().get()) {
        AppCompatDelegate.MODE_NIGHT_YES -> true
        AppCompatDelegate.MODE_NIGHT_NO -> false
        else -> applicationContext.isInNightMode()
    }
}

fun Context.getPrefTheme(preferences: PreferencesHelper, retry: Boolean = true): Themes {
    // Using a try catch in case I start to remove themes
    return try {
        (
            if (isDarkMode(preferences) && preferences.nightMode().get() != AppCompatDelegate.MODE_NIGHT_NO) {
                preferences.darkTheme()
            } else {
                preferences.lightTheme()
            }
            ).get()
    } catch (e: Exception) {
        if (retry) {
            ThemeUtil.convertNewThemes(preferences.context)
            getPrefTheme(preferences, retry = false)
        } else {
            Themes.DEFAULT
        }
    }
}
