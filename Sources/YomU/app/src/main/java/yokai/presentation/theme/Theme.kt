package yokai.presentation.theme

import android.content.Context
import android.util.TypedValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.materialkolor.PaletteStyle
import com.materialkolor.material3.dynamicColorScheme
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.ThemeUtil
import eu.kanade.tachiyomi.util.system.getPrefUiStyle
import eu.kanade.tachiyomi.util.system.isInNightMode
import yokai.domain.ui.UiStyle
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
    val primaryContainer = resolveThemeColor(
        com.google.android.material.R.attr.colorPrimaryContainer,
        baseScheme.primaryContainer.toArgb(),
    )
    val onPrimaryContainer = resolveThemeColor(
        com.google.android.material.R.attr.colorOnPrimaryContainer,
        baseScheme.onPrimaryContainer.toArgb(),
    )
    val onSecondary = resolveThemeColor(com.google.android.material.R.attr.colorOnSecondary, baseScheme.onSecondary.toArgb())
    val secondaryContainer = resolveThemeColor(
        com.google.android.material.R.attr.colorSecondaryContainer,
        baseScheme.secondaryContainer.toArgb(),
    )
    val onSecondaryContainer = resolveThemeColor(
        com.google.android.material.R.attr.colorOnSecondaryContainer,
        baseScheme.onSecondaryContainer.toArgb(),
    )
    val onTertiary = resolveThemeColor(com.google.android.material.R.attr.colorOnTertiary, baseScheme.onTertiary.toArgb())
    val tertiaryContainer = resolveThemeColor(
        com.google.android.material.R.attr.colorTertiaryContainer,
        baseScheme.tertiaryContainer.toArgb(),
    )
    val onTertiaryContainer = resolveThemeColor(
        com.google.android.material.R.attr.colorOnTertiaryContainer,
        baseScheme.onTertiaryContainer.toArgb(),
    )
    val surfaceVariant = resolveThemeColor(
        com.google.android.material.R.attr.colorSurfaceVariant,
        baseScheme.surfaceVariant.toArgb(),
    )
    val onSurfaceVariant = resolveThemeColor(
        com.google.android.material.R.attr.colorOnSurfaceVariant,
        baseScheme.onSurfaceVariant.toArgb(),
    )
    val outline = resolveThemeColor(
        com.google.android.material.R.attr.colorOutline,
        baseScheme.outline.toArgb(),
    )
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
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        onTertiary = onTertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        background = if (isAmoled) Color.Black else background,
        surface = if (isAmoled) Color.Black else surface,
        onBackground = onBackground,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        outline = outline,
        surfaceContainerLowest = surfaceContainerLowest,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        outlineVariant = outlineVariant,
    )
}

val LocalUiStyle = staticCompositionLocalOf { UiStyle.STOCK }

private val MinimalShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(10.dp),
)

@Composable
fun YokaiTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isDark = context.isInNightMode()
    val isAmoled = remember(context, configuration, isDark) { ThemeUtil.isPitchBlack(context) }
    val uiStyle = remember(context, configuration) { context.getPrefUiStyle() }

    val colorScheme = remember(context, configuration, isDark, isAmoled, uiStyle) {
        val base = context.buildYokaiColorScheme(isDark = isDark, isAmoled = isAmoled)
        when (uiStyle) {
            UiStyle.MINIMAL -> base.copy(surfaceContainerLow = base.background)
            UiStyle.BORDERLESS -> base.copy(
                surfaceContainerLow = if (isAmoled) Color(0xFF0D0D10) else base.surfaceContainer,
            )
            UiStyle.STOCK -> base
        }
    }
    CompositionLocalProvider(LocalUiStyle provides uiStyle) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            shapes = if (uiStyle == UiStyle.MINIMAL) MinimalShapes else Shapes(),
            motionScheme = if (uiStyle == UiStyle.MINIMAL) MotionScheme.standard() else MotionScheme.expressive(),
            content = content,
        )
    }
}
