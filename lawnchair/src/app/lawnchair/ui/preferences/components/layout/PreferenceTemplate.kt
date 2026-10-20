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

import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.RectangleShape
import app.lawnchair.ui.preferences.components.LiCupertino
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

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
    // iOS: Trennlinie beginnt beim Texteinzug (Richard: Einzug 16 pt) – Fuge links übermalen
    Column(
        modifier.drawBehind {
            val fuge = LiCupertino.Separator.toPx()
            drawRect(cell, topLeft = Offset(0f, -fuge), size = Size(16.dp.toPx(), fuge))
        },
    ) {
        if (onClick == null) {
            SegmentedListItem(
                content = titleContent,
                shapes = shapes,
                modifier = contentModifier,
                enabled = enabled,
                leadingContent = startWidget,
                trailingContent = endWidget,
                supportingContent = descriptionContent,
                verticalAlignment = verticalAlignment,
                colors = colors,
            )
        } else {
            SegmentedListItem(
                onClick = onClick,
                content = titleContent,
                shapes = shapes,
                modifier = contentModifier,
                enabled = enabled,
                leadingContent = startWidget,
                trailingContent = endWidget,
                supportingContent = descriptionContent,
                verticalAlignment = verticalAlignment,
                colors = colors,
                interactionSource = interactionSource,
            )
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
