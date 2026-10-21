package app.lawnchair.ui.preferences.components.controls

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.lawnchair.preferences.PreferenceAdapter
import app.lawnchair.ui.CupertinoAlert
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.lawnchair.ui.theme.LawnchairTheme
import app.lawnchair.ui.util.preview.PreferenceGroupPreviewContainer
import app.lawnchair.ui.util.preview.PreviewLawnchair
import com.android.launcher3.util.MSDLPlayerWrapper
import com.google.android.msdl.data.model.MSDLToken

@Composable
fun TextPreference(
    adapter: PreferenceAdapter<String>,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: (String) -> String? = { it },
) {
    val value = adapter.state.value
    TextPreference(
        value = value,
        onChange = adapter::onChange,
        label = label,
        description = description,
        enabled = enabled,
        modifier = modifier,
    )
}

@Composable
fun TextPreference(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: (String) -> String? = { it },
) {
    val context = LocalContext.current
    val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(context)
    PreferenceTemplate(
        title = { Text(text = label) },
        modifier = modifier,
        enabled = enabled,
        description = description(value)?.let { { Text(text = it) } },
        onClick = if (enabled) {
            {
                mMSDLPlayerWrapper.playToken(MSDLToken.TAP_MEDIUM_EMPHASIS)
                // LiLaunch (c9d8ee28 A1): Hinweis mit Textfeld wie iOS statt Material-Blatt
                CupertinoAlert(context).show(
                    label,
                    null,
                    listOf(CupertinoAlert.Action.withText(context.getText(android.R.string.ok), onText = onChange)),
                    textField = CupertinoAlert.TextFieldSpec(initial = value),
                )
            }
        } else {
            null
        },
    )
}

@PreviewLawnchair
@Composable
private fun TextPreferencePreview() {
    LawnchairTheme {
        PreferenceGroupPreviewContainer {
            TextPreference(
                value = "Value",
                onChange = {},
                label = "Label",
            )
        }
    }
}
