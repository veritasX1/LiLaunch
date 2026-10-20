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

package app.lawnchair.ui.preferences.components.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.preferences.components.LiCupertino

/***
 * A template used to create most preference-related components in the Preference UI.
 */
@Composable
fun PreferenceTemplate(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
    enabled: Boolean = true,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    description: (@Composable () -> Unit)? = null,
    startWidget: (@Composable () -> Unit)? = null,
    endWidget: (@Composable () -> Unit)? = null,
    // LiLaunch (9af8e6e9): Ecken rundet die Gruppe, nicht die Zeile (auch nicht beim Drücken)
    shapes: ListItemShapes = ListItemDefaults.shapes().copy(
        shape = RectangleShape,
        selectedShape = RectangleShape,
        pressedShape = RectangleShape,
        focusedShape = RectangleShape,
        hoveredShape = RectangleShape,
    ),
    onClick: (() -> Unit)? = null,
    colors: ListItemColors = ListItemDefaults.segmentedColors(
        containerColor = LiCupertino.cell(),
        disabledContainerColor = LiCupertino.cell(),
    ),
    interactionSource: MutableInteractionSource? = null,
) {
    val titleContent = @Composable {
        ProvideTitleTextStyle {
            title()
        }
    }

    val descriptionContent = description?.let {
        @Composable {
            ProvideDescriptionTextStyle {
                description()
            }
        }
    }

    val cell = LiCupertino.cell()
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val background = when {
        pressed && onClick != null && enabled -> LiCupertino.cellPressed()
        enabled -> colors.containerColor
        else -> colors.disabledContainerColor
    }
    val contentColor = if (enabled) LiCupertino.label() else LiCupertino.tertiaryLabel()
    // LiLaunch (9af8e6e9): eigene Zeile wie UITableViewCell statt Material-SegmentedListItem
    // (56 dp, Ripple) – mindestens 44 hoch, Rand 16, beim Drücken grau hinterlegt (Vorlage, Richard)
    // iOS: Trennlinie beginnt beim Texteinzug (Richard: Einzug 16 pt) – Fuge links übermalen
    Column(
        modifier.drawBehind {
            val fuge = LiCupertino.Separator.toPx()
            drawRect(cell, topLeft = Offset(0f, -fuge), size = Size(16.dp.toPx(), fuge))
        },
    ) {
        Row(
            modifier = contentModifier
                .fillMaxWidth()
                .background(background)
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            interactionSource = source,
                            indication = null,
                            enabled = enabled,
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    },
                )
                .heightIn(min = LiCupertino.RowMinHeight)
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = verticalAlignment,
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                if (startWidget != null) {
                    startWidget()
                    Spacer(Modifier.width(16.dp))
                }
                Column(Modifier.weight(1f)) {
                    titleContent()
                    descriptionContent?.invoke()
                }
                if (endWidget != null) {
                    Spacer(Modifier.width(8.dp))
                    endWidget()
                }
            }
        }
    }
}

@Composable
fun ProvideTitleTextStyle(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalTextStyle provides MaterialTheme.typography.bodyLarge.copy(fontSize = LiCupertino.TitleSize),
        content = content,
    )
}

@Composable
fun ProvideDescriptionTextStyle(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalContentColor provides LiCupertino.secondaryLabel(),
        LocalTextStyle provides MaterialTheme.typography.bodyMedium.copy(fontSize = LiCupertino.FootnoteSize),
        content = content,
    )
}
