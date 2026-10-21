package app.lawnchair.ui.preferences.components.colorpreference.pickers

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.theme.color.ColorOption
import app.lawnchair.ui.preferences.components.colorpreference.ColorDot
import app.lawnchair.ui.preferences.components.colorpreference.ColorPreferenceEntry
import app.lawnchair.ui.preferences.components.controls.CheckmarkPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import com.android.launcher3.R
import com.android.launcher3.util.MSDLPlayerWrapper
import com.google.android.msdl.data.model.MSDLToken

@Composable
fun PresetsList(
    dynamicEntries: List<ColorPreferenceEntry<ColorOption>>,
    onPresetClick: (ColorOption) -> Unit,
    isPresetSelected: (ColorOption) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(LocalContext.current)
    PreferenceGroup(
        heading = stringResource(id = R.string.dynamic),
        modifier = modifier.padding(top = 12.dp),
    ) {
        dynamicEntries.forEach { entry ->
            // LiLaunch (c9d8ee28 A1): Farbpunkt vorn, Häkchen rechts wie iOS-Listen
            CheckmarkPreference(
                title = { Text(text = entry.label()) },
                selected = isPresetSelected(entry.value),
                startWidget = {
                    ColorDot(entry = entry)
                },
                onClick = {
                    mMSDLPlayerWrapper.playToken(MSDLToken.TAP_LOW_EMPHASIS)
                    onPresetClick(entry.value)
                },
            )
        }
    }
}
