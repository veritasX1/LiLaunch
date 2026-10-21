package app.lawnchair.ui.preferences.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.lawnchair.preferences.PreferenceAdapter
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.views.overlay.FullScreenOverlayMode

val overlayOptions = listOf(
    FullScreenOverlayMode.NONE,
    FullScreenOverlayMode.SUCK_IN,
    FullScreenOverlayMode.FADE_IN,
)

/**
 * LiLaunch (c9d8ee28 A1): Pop-up-Knopf mit Menü und Häkchen wie [ListPreference] statt Material-Blatt
 * mit Radioknöpfen und „Abbrechen“ (HIG „Pop-up buttons“).
 */
@Composable
fun OverlayHandlerPreference(
    adapter: PreferenceAdapter<FullScreenOverlayMode>,
    label: String,
    modifier: Modifier = Modifier,
) {
    ListPreference(
        adapter = adapter,
        entries = overlayOptions.map { option ->
            ListPreferenceEntry(option) { stringResource(option.labelRes) }
        },
        label = label,
        modifier = modifier,
    )
}
