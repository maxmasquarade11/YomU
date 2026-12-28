package yokai.presentation.component

import android.content.Context
import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.util.system.Themes
import eu.kanade.tachiyomi.util.system.isInNightMode
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.ui.UiStyle
import yokai.i18n.*
import yokai.presentation.theme.HalfAlpha
import yokai.presentation.theme.LocalUiStyle
import yokai.presentation.theme.SecondaryItemAlpha
import yokai.presentation.theme.Size
import yokai.presentation.theme.buildYokaiColorScheme

private data class ContextTheme(
    val colorScheme: ColorScheme,
    val isThemeMatchesApp: Boolean,
    val theme: Themes,
    val isDarkTheme: Boolean,
)

private fun Context.colorSchemeFromTheme(theme: Themes, isDarkTheme: Boolean): ContextTheme {
    val configuration = Configuration(this.resources.configuration)
    configuration.uiMode =
        if (isDarkTheme) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    val themeContext = this.createConfigurationContext(configuration)
    themeContext.setTheme(theme.styleRes)

    val colorScheme = themeContext.buildYokaiColorScheme(
        isDark = isDarkTheme,
        isAmoled = isDarkTheme && Injekt.get<PreferencesHelper>().themeDarkAmoled().get(),
    )

    val themeMatchesApp =
        if (this.isInNightMode()) {
            isDarkTheme
        } else {
            !isDarkTheme
        }

    return ContextTheme(colorScheme, themeMatchesApp, theme, isDarkTheme)
}

@Composable
fun ThemeItem(theme: Themes, isDarkTheme: Boolean, selected: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val contextTheme = remember(context, theme, isDarkTheme) {
        context.colorSchemeFromTheme(theme, isDarkTheme)
    }

    ThemeItemNaive(contextTheme = contextTheme, selected = selected, onClick = onClick)
}

@Composable
private fun ThemeItemNaive(contextTheme: ContextTheme, selected: Boolean, onClick: () -> Unit) {
    val themeName = stringResource(if (contextTheme.isDarkTheme) contextTheme.theme.darkNameRes else contextTheme.theme.nameRes)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(110.dp)) {
        ThemePreviewItem(
            contextTheme.colorScheme,
            selected,
            selectedColor = MaterialTheme.colorScheme.primary,
            contextTheme.isThemeMatchesApp,
            onClick,
            themeName = themeName,
        )

        Text(
            text = themeName,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
fun ThemePreviewItem(
    colorScheme: ColorScheme,
    selected: Boolean,
    selectedColor: Color,
    themeMatchesApp: Boolean,
    onClick: () -> Unit,
    themeName: String? = null,
) {
    val targetBorderColor = when {
        themeMatchesApp && selected -> colorScheme.primary
        selected -> selectedColor.copy(alpha = HalfAlpha)
        else -> Color.Transparent
    }
    val actualSelectedColor by animateColorAsState(targetValue = targetBorderColor, label = "theme_border_color")
    val borderWidth by animateDpAsState(
        targetValue = if (selected) Size.tiny else 1.dp,
        animationSpec = spring(),
        label = "theme_border_width",
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.0f else 0.96f,
        animationSpec = spring(),
        label = "theme_scale",
    )

    val uiStyle = LocalUiStyle.current
    val isMinimal = uiStyle == UiStyle.MINIMAL
    val isBorderless = uiStyle == UiStyle.BORDERLESS
    val padding = 6
    val outer = if (isMinimal) 8 else 26
    val inner = if (isMinimal) 4 else (outer - padding)
    val innerBorder = if (isBorderless) {
        null
    } else {
        BorderStroke(width = 1.dp, color = if (isMinimal) colorScheme.outlineVariant else colorScheme.surfaceVariant)
    }
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier
            .height(180.dp)
            .fillMaxWidth()
            .semantics {
                if (!themeName.isNullOrBlank()) {
                    contentDescription = themeName
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = RoundedCornerShape(outer.dp),
        border = BorderStroke(width = borderWidth, color = actualSelectedColor),
    ) {
        Card(
            modifier = Modifier
                .height(180.dp)
                .fillMaxWidth()
                .padding(6.dp),
            shape = RoundedCornerShape(inner.dp),
            colors = CardDefaults.cardColors(containerColor = colorScheme.background),
            border = innerBorder,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .padding(Size.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .height(15.dp)
                        .weight(0.7f)
                        .padding(start = Size.tiny, end = Size.small)
                        .background(
                            color = colorScheme.onSurface,
                            shape = RoundedCornerShape(6.dp),
                        ),
                )
                Box(
                    modifier = Modifier.weight(0.3f),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = stringResource(MR.strings.selected),
                            tint = selectedColor,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .weight(0.6f)
                    .padding(horizontal = Size.small),
            ) {
                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .fillMaxWidth()
                        .background(
                            color = colorScheme.onSurface.copy(alpha = SecondaryItemAlpha),
                            shape = RoundedCornerShape(8.dp),
                        ),
                )
                Row(
                    modifier = Modifier
                        .height(30.dp)
                        .fillMaxWidth()
                        .padding(top = Size.small, end = Size.small),
                ) {
                    Box(
                        modifier = Modifier
                            .height(15.dp)
                            .weight(0.8f)
                            .padding(end = Size.tiny)
                            .background(
                                color = colorScheme.onSurface,
                                shape = RoundedCornerShape(6.dp),
                            ),
                    )

                    Box(
                        modifier = Modifier
                            .height(15.dp)
                            .weight(0.3f)
                            .background(
                                color = colorScheme.secondary,
                                shape = RoundedCornerShape(6.dp),
                            ),
                    )
                }
                Row(
                    modifier = Modifier
                        .height(15.dp)
                        .fillMaxWidth()
                        .padding(end = Size.medium),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(0.5f)
                            .padding(end = Size.tiny)
                            .background(
                                color = colorScheme.onSurface,
                                shape = RoundedCornerShape(6.dp),
                            ),
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(0.6f)
                            .background(
                                color = colorScheme.onSurface,
                                shape = RoundedCornerShape(6.dp),
                            ),
                    )
                }
            }
            Surface(
                color = colorScheme.surfaceVariant,
                tonalElevation = Size.small,
            ) {
                Row(
                    modifier = Modifier
                        .height(30.dp)
                        .fillMaxWidth()
                        .padding(vertical = Size.extraTiny, horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(0.2f),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp)
                                .background(
                                    color = colorScheme.onSurface.copy(alpha = SecondaryItemAlpha),
                                    shape = CircleShape,
                                ),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(0.2f),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp)
                                .background(
                                    color = colorScheme.secondary,
                                    shape = CircleShape,
                                ),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(0.2f),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp)
                                .background(
                                    color = colorScheme.onSurface.copy(alpha = SecondaryItemAlpha),
                                    shape = CircleShape,
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
fun ThemeItemPreviewDark() {
    val contextTheme = ContextTheme(
        colorScheme = darkColorScheme(),
        isThemeMatchesApp = true,
        theme = Themes.DEFAULT,
        isDarkTheme = true,
    )
    Surface {
        ThemeItemNaive(contextTheme = contextTheme, selected = true) {}
    }
}

@Preview(name = "Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true)
@Composable
fun ThemeItemPreviewLight() {
    val contextTheme = ContextTheme(
        colorScheme = lightColorScheme(),
        isThemeMatchesApp = true,
        theme = Themes.DEFAULT,
        isDarkTheme = false,
    )
    Surface {
        ThemeItemNaive(contextTheme = contextTheme, selected = false) {}
    }
}
