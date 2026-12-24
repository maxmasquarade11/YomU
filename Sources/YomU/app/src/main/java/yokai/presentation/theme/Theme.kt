package yokai.presentation.theme

import android.content.Context
import android.util.TypedValue
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.materialkolor.PaletteStyle
import com.materialkolor.material3.dynamicColorScheme
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.ThemeUtil
import eu.kanade.tachiyomi.util.system.isInNightMode
import android.graphics.Color as AndroidColor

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
    val defaultSurface = when {
        isAmoled -> AndroidColor.BLACK
        isDark -> 0xFF1C1C1D.toInt()
        else -> AndroidColor.WHITE
    }
    val primary = resolveThemeColor(androidx.appcompat.R.attr.colorPrimary, 0xFF54759E.toInt())
    val secondary = resolveThemeColor(com.google.android.material.R.attr.colorSecondary, primary.toArgb())
    val tertiary = resolveThemeColor(com.google.android.material.R.attr.colorTertiary, secondary.toArgb())
    val baseScheme = dynamicColorScheme(
        seedColor = primary,
        isDark = isDark,
        isAmoled = isAmoled,
        secondary = secondary,
        tertiary = tertiary,
        style = PaletteStyle.TonalSpot,
    )
    val background = resolveThemeColor(R.attr.background, defaultSurface)
    val surface = resolveThemeColor(com.google.android.material.R.attr.colorSurface, defaultSurface)
    val onBackground = resolveThemeColor(
        com.google.android.material.R.attr.colorOnBackground,
        if (isDark) AndroidColor.WHITE else AndroidColor.BLACK,
    )
    val onSurface = resolveThemeColor(com.google.android.material.R.attr.colorOnSurface, onBackground.toArgb())
    val onPrimary = resolveThemeColor(com.google.android.material.R.attr.colorOnPrimary, baseScheme.onPrimary.toArgb())
    val onSecondary = resolveThemeColor(com.google.android.material.R.attr.colorOnSecondary, baseScheme.onSecondary.toArgb())
    val onTertiary = resolveThemeColor(com.google.android.material.R.attr.colorOnTertiary, baseScheme.onTertiary.toArgb())
    val surfaceContainerLowest = resolveThemeColor(
        com.google.android.material.R.attr.colorSurfaceContainerLowest,
        baseScheme.surfaceContainerLowest.toArgb(),
    )
    val surfaceContainerLow = resolveThemeColor(
        com.google.android.material.R.attr.colorSurfaceContainerLow,
        baseScheme.surfaceContainerLow.toArgb(),
    )
    val surfaceContainer = resolveThemeColor(
        com.google.android.material.R.attr.colorSurfaceContainer,
        baseScheme.surfaceContainer.toArgb(),
    )
    val surfaceContainerHigh = resolveThemeColor(
        com.google.android.material.R.attr.colorSurfaceContainerHigh,
        baseScheme.surfaceContainerHigh.toArgb(),
    )
    val surfaceContainerHighest = resolveThemeColor(
        com.google.android.material.R.attr.colorSurfaceContainerHighest,
        baseScheme.surfaceContainerHighest.toArgb(),
    )
    val outlineVariant = resolveThemeColor(
        com.google.android.material.R.attr.colorOutlineVariant,
        baseScheme.outlineVariant.toArgb(),
    )

    return baseScheme.copy(
        primary = primary,
        onPrimary = onPrimary,
        secondary = secondary,
        onSecondary = onSecondary,
        tertiary = tertiary,
        onTertiary = onTertiary,
        background = if (isAmoled) Color.Black else background,
        surface = if (isAmoled) Color.Black else surface,
        onBackground = onBackground,
        onSurface = onSurface,
        surfaceContainerLowest = surfaceContainerLowest,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        outlineVariant = outlineVariant,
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
