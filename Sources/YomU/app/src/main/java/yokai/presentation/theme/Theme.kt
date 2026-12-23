package yokai.presentation.theme

import android.content.Context
import android.graphics.Color as AndroidColor
import android.util.TypedValue
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.materialkolor.PaletteStyle
import com.materialkolor.material3.dynamicColorScheme
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.ThemeUtil
import eu.kanade.tachiyomi.util.system.isInNightMode

internal fun Context.resolveThemeColor(attr: Int, fallback: Int): Color {
    val typedValue = TypedValue()
    val resolved = theme.resolveAttribute(attr, typedValue, true)
    if (!resolved) return Color(fallback)
    val colorInt = if (typedValue.resourceId != 0) {
        try {
            ContextCompat.getColor(this, typedValue.resourceId)
        } catch (_: Exception) {
            typedValue.data
        }
    } else {
        typedValue.data
    }
    return Color(colorInt)
}

internal fun Context.buildYokaiColorScheme(
    isDark: Boolean = isInNightMode(),
    isAmoled: Boolean = ThemeUtil.isPitchBlack(this),
): ColorScheme {
    val primary = resolveThemeColor(androidx.appcompat.R.attr.colorPrimary, 0xFF54759E.toInt())
    val secondary = resolveThemeColor(com.google.android.material.R.attr.colorSecondary, primary.hashCode())
    val tertiary = resolveThemeColor(com.google.android.material.R.attr.colorTertiary, secondary.hashCode())
    val baseScheme = dynamicColorScheme(
        seedColor = primary,
        isDark = isDark,
        isAmoled = isAmoled,
        secondary = secondary,
        tertiary = tertiary,
        style = PaletteStyle.TonalSpot,
    )
    val background = resolveThemeColor(R.attr.background, if (isAmoled) AndroidColor.BLACK else 0xFF1C1C1D.toInt())
    val surface = resolveThemeColor(com.google.android.material.R.attr.colorSurface, if (isAmoled) AndroidColor.BLACK else 0xFF1C1C1D.toInt())
    val onBackground = resolveThemeColor(com.google.android.material.R.attr.colorOnBackground, if (isDark) AndroidColor.WHITE else AndroidColor.BLACK)
    val onSurface = resolveThemeColor(com.google.android.material.R.attr.colorOnSurface, onBackground.hashCode())

    return baseScheme.copy(
        primary = primary,
        secondary = secondary,
        tertiary = tertiary,
        background = if (isAmoled) Color.Black else background,
        surface = if (isAmoled) Color.Black else surface,
        onBackground = onBackground,
        onSurface = onSurface,
    )
}

@Composable
fun YokaiTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val isDark = context.isInNightMode()
    val isAmoled = remember(context, isDark) { ThemeUtil.isPitchBlack(context) }

    val colorScheme = remember(context, isDark, isAmoled) {
        context.buildYokaiColorScheme(isDark = isDark, isAmoled = isAmoled)
    }
    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
}
