package yokai.presentation.component.preference.widget

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

@Composable
fun SliderPreferenceWidget(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    value: Int,
    min: Int,
    max: Int,
    onValueChange: (Float) -> Unit,
) {
    BasePreferenceWidget(
        modifier = modifier,
        title = title,
        icon = icon?.let {
            {
                Icon(
                    imageVector = it,
                    tint = MaterialTheme.colorScheme.primary,
                    contentDescription = null,
                )
            }
        },
        subcomponent = {
            Column(modifier = Modifier.padding(horizontal = PrefsHorizontalPadding)) {
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Slider(
                    value = value.toFloat(),
                    onValueChange = onValueChange,
                    valueRange = min.toFloat()..max.toFloat(),
                )
            }
        },
    )
}
