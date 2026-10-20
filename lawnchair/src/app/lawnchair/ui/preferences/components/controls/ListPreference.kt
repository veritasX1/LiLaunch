/*
 * Copyright 2021, Lawnchair
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package app.lawnchair.ui.preferences.components.controls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.lawnchair.preferences.PreferenceAdapter
import app.lawnchair.ui.preferences.components.LiCupertino
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.lawnchair.ui.theme.LawnchairTheme
import app.lawnchair.ui.util.preview.PreferenceGroupPreviewContainer
import app.lawnchair.ui.util.preview.PreviewLawnchair
import com.android.launcher3.util.MSDLPlayerWrapper
import com.google.android.msdl.data.model.MSDLToken
import li.ui.LiAuswahlWert
import li.ui.LiMenue
import li.ui.LiMenueEintrag

@Composable
fun <T> ListPreference(
    adapter: PreferenceAdapter<T>,
    entries: List<ListPreferenceEntry<T>>,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: String? = null,
    endWidget: (@Composable () -> Unit)? = null,
) {
    val value = adapter.state.value
    ListPreference(
        entries = entries,
        value = value,
        onValueChange = adapter::onChange,
        label = label,
        modifier = modifier,
        enabled = enabled,
        description = description,
        endWidget = endWidget,
    )
}

@Composable
fun <T> ListPreference(
    entries: List<ListPreferenceEntry<T>>,
    value: T,
    onValueChange: (T) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: String? = null,
    endWidget: (@Composable () -> Unit)? = null,
) {
    // LiLaunch (9af8e6e9): Pop-up-Knopf nach HIG – Wert rechts grau mit „⌃⌄“, Tipp öffnet ein
    // Menü mit Häkchen (statt Material-Blatt mit Radioknöpfen und Wert als zweite Zeile)
    val current = entries.firstOrNull { it.value == value }?.label?.invoke()
    val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(LocalContext.current)
    var open by remember { mutableStateOf(false) }
    val dark = LiCupertino.isDark()

    PreferenceTemplate(
        title = { Text(text = label) },
        modifier = modifier,
        enabled = enabled,
        description = description?.let { { Text(text = it) } },
        stackEndWidget = true,
        endWidget = {
            Box {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    endWidget?.invoke()
                    if (current != null) LiAuswahlWert(text = current, dunkel = dark)
                }
                if (open) {
                    LiMenue(
                        eintraege = entries.map { entry ->
                            LiMenueEintrag(
                                text = entry.label(),
                                gewaehlt = entry.value == value,
                                aktiv = entry.enabled,
                            ) {
                                mMSDLPlayerWrapper.playToken(MSDLToken.TAP_LOW_EMPHASIS)
                                onValueChange(entry.value)
                            }
                        },
                        onSchliessen = { open = false },
                        dunkel = dark,
                    )
                }
            }
        },
        onClick = if (enabled) {
            {
                mMSDLPlayerWrapper.playToken(MSDLToken.TAP_MEDIUM_EMPHASIS)
                open = true
            }
        } else {
            null
        },
    )
}

class ListPreferenceEntry<T>(
    val value: T,
    val enabled: Boolean = true,
    val endWidget: (@Composable () -> Unit)? = null,
    val label: @Composable () -> String,
)

@PreviewLawnchair
@Composable
private fun ListPreferencePreview() {
    val entries = listOf(
        ListPreferenceEntry(value = "option1", label = { "Option 1" }),
        ListPreferenceEntry(value = "option2", label = { "Option 2" }),
        ListPreferenceEntry(value = "option3", label = { "Option 3" }, enabled = false),
    )
    LawnchairTheme {
        PreferenceGroupPreviewContainer {
            ListPreference(
                entries = entries,
                value = "option1",
                onValueChange = {},
                label = "List Preference",
                description = "Description",
            )
        }
    }
}
