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
import androidx.compose.foundation.shape.RoundedCornerShape
import app.lawnchair.ui.preferences.components.LiCupertino
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PreferenceGroup(
    modifier: Modifier = Modifier,
    heading: String? = null,
    description: String? = null,
    showDescription: Boolean = true,
    // LiLaunch (9af8e6e9): wie iOS ohne Abstand, die 0,5-dp-Fuge zeigt die Trennlinie
    itemSpacing: Dp = LiCupertino.separatorThickness(),
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier,
    ) {
        PreferenceGroupHeading(heading)

        Column(
            modifier = Modifier
                .padding(horizontal = LiCupertino.GroupInset)
                .clip(RoundedCornerShape(LiCupertino.GroupRadius))
                .background(LiCupertino.separator()),
            verticalArrangement = Arrangement.spacedBy(itemSpacing),
        ) {
            content()
        }
        PreferenceGroupDescription(description = description, showDescription = showDescription)
    }
}

@Composable
fun PreferenceGroupHeading(
    heading: String?,
    modifier: Modifier = Modifier,
) {
    if (heading != null) {
        Column(
            verticalArrangement = Arrangement.Bottom,
            modifier = modifier
                .heightIn(min = 44.dp)
                .padding(start = 32.dp, end = 32.dp, top = 7.dp, bottom = 7.dp)
                .fillMaxWidth(),
        ) {
            Text(
                // Richard: Kopf und Fuß 13 pt, gemischte Schreibung, #3C3C43 60 %
                text = heading,
                fontSize = LiCupertino.FootnoteSize,
                // Materials Zeilenhöhe 24 sp wuchs bei 200 % mit (Michelle 0.2.109: ≈ 46 dp Abstand)
                lineHeight = LiCupertino.FootnoteLineHeight,
                fontWeight = FontWeight.Normal,
                color = LiCupertino.secondaryLabel(),
                modifier = Modifier.semantics { this.heading() },
            )
        }
    } else {
        // Kit 27: 10 zwischen Gruppen
        Spacer(modifier = modifier.requiredHeight(LiCupertino.GroupGap))
    }
}

@Composable
fun PreferenceGroupDescription(
    modifier: Modifier = Modifier,
    description: String? = null,
    showDescription: Boolean = true,
) {
    description?.let {
        ExpandAndShrink(
            modifier = modifier,
            visible = showDescription,
        ) {
            // Kit 27 (35:55757): Rand 8/16/6/16 innerhalb der Gruppenbreite, 13/18, Laufweite −0,08
            Row(modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 8.dp, bottom = 6.dp)) {
                Text(
                    text = it,
                    fontSize = LiCupertino.FootnoteSize,
                    lineHeight = LiCupertino.FootnoteLineHeight,
                    letterSpacing = (-0.08).sp,
                    color = LiCupertino.secondaryLabel(),
                )
            }
        }
    }
}
