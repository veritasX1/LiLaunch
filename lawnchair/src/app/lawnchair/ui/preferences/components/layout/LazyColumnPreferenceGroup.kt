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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.preferences.components.LiCupertino
import app.lawnchair.ui.theme.preferenceGroupColor

fun LazyListScope.preferenceGroupItems(
    count: Int,
    isFirstChild: Boolean,
    showDividers: Boolean = true,
    heading:
    @Composable()
    (() -> String)? = null,
    key: ((index: Int) -> Any)? = null,
    contentType: (index: Int) -> Any? = { null },
    itemContent:
    @Composable()
    (LazyItemScope.(index: Int) -> Unit),
) {
    item {
        if (!isFirstChild) {
            Spacer(modifier = Modifier.requiredHeight(8.dp))
        }
        PreferenceGroupHeading(heading?.let { it() })
    }
    items(count, key, contentType) {
        PreferenceGroupItem(cutTop = it > 0, cutBottom = it < count - 1) {
            Column {
                if (showDividers && it > 0) {
                    // LiLaunch (c9d8ee28, Michelle 0.2.151): iOS-Haarlinie wie in PreferenceGroup statt
                    // Materials 3-dp-Balken in Flächenfarbe; den Einzug bis zum Text übermalt die
                    // folgende Zeile (PreferenceTemplate)
                    HorizontalDivider(
                        thickness = LiCupertino.separatorThickness(),
                        color = LiCupertino.separator(),
                    )
                }
                itemContent(it)
            }
        }
    }
}

inline fun <T> LazyListScope.preferenceGroupItems(
    items: List<T>,
    isFirstChild: Boolean,
    showDividers: Boolean = true,
    noinline heading:
    @Composable()
    (() -> String)? = null,
    noinline key: ((index: Int, item: T) -> Any)? = null,
    noinline contentType: (index: Int) -> Any? = { null },
    crossinline itemContent:
    @Composable()
    (LazyItemScope.(index: Int, item: T) -> Unit),
) {
    preferenceGroupItems(
        items.size,
        isFirstChild,
        showDividers = showDividers,
        heading,
        key = if (key != null) { index: Int -> key(index, items[index]) } else null,
        contentType = contentType,
    ) {
        itemContent(it, items[it])
    }
}

@Composable
fun PreferenceGroupItem(
    modifier: Modifier = Modifier,
    cutTop: Boolean = false,
    cutBottom: Boolean = false,
    content: @Composable () -> Unit,
) {
    val shape = remember(cutTop, cutBottom) {
        // Kit 27: Gruppenecke 26 wie PreferenceGroup (c9d8ee28 A4)
        val top = if (cutTop) 0.dp else LiCupertino.GroupRadius
        val bottom = if (cutBottom) 0.dp else LiCupertino.GroupRadius
        RoundedCornerShape(top, top, bottom, bottom)
    }
    Surface(
        modifier = modifier.padding(horizontal = 16.dp),
        shape = shape,
        // Zellenfarbe statt Materials surface (schien unter Trennlinien und Lücken durch)
        color = LiCupertino.cell(),
    ) {
        content()
    }
}
