/*
 * Copyright 2026, LiSoftware
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package app.lawnchair.ui.preferences.components.controls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.preferences.components.LiCupertino
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import li.ui.LiHaekchen

/**
 * LiLaunch (c9d8ee28 A1): Auswahlzeile wie eine iOS-Liste (UITableViewCell.accessoryType
 * .checkmark): Das Häkchen steht rechts in der gewählten Zeile, in Akzentfarbe, statt eines
 * Radioknopfs vorn (HIG „Lists and tables“). [endWidget] steht vor dem Häkchen. Für Bedienungshilfen
 * meldet die Zeile „ausgewählt“. Größe des Häkchens (LiHaekchen, 14) und Abstand 12 nicht belegt.
 */
@Composable
fun CheckmarkPreference(
    title: @Composable () -> Unit,
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: (@Composable () -> Unit)? = null,
    startWidget: (@Composable () -> Unit)? = null,
    endWidget: (@Composable () -> Unit)? = null,
) {
    val isSelected = selected
    PreferenceTemplate(
        title = title,
        modifier = modifier.semantics { this.selected = isSelected },
        enabled = enabled,
        description = description,
        startWidget = startWidget,
        endWidget = if (isSelected || endWidget != null) {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    endWidget?.invoke()
                    if (isSelected) {
                        LiHaekchen(
                            farbe = if (enabled) LiCupertino.tint() else LiCupertino.tertiaryLabel(),
                            modifier = Modifier.padding(start = if (endWidget != null) CHECK_GAP else 0.dp),
                        )
                    }
                }
            }
        } else {
            null
        },
        onClick = onClick,
    )
}

/**
 * LiLaunch (c9d8ee28): Häkchen am Zeilenende für Mehrfachauswahl-Listen (statt Materials Checkbox),
 * wenn die Zeile selbst schon klickbar ist (z. B. AppItem). Ohne Auswahl bleibt der Platz frei, damit
 * die Titel nicht springen; die Zeile meldet „ausgewählt“ an die Bedienungshilfe.
 */
@Composable
fun CheckmarkAccessory(checked: Boolean, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(CHECK_SIZE)
            .semantics { selected = checked },
    ) {
        if (checked) LiHaekchen(farbe = LiCupertino.tint())
    }
}

private val CHECK_GAP = 12.dp
private val CHECK_SIZE = 14.dp
