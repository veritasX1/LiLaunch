
/*
 * Copyright 2022, Lawnchair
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

import app.lawnchair.ui.preferences.components.LiCupertino
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import li.ui.rememberLiNavigationState

@Composable
fun PreferenceScaffold(
    label: String,
    isExpandedScreen: Boolean,
    modifier: Modifier = Modifier,
    backArrowVisible: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = { BottomSpacer() },
    // Echte Scrollposition des Inhalts in px (siehe LiNavigationState.position), sonst gezählt
    scrollPosition: (() -> Float)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    // LiLaunch (c9d8ee28 A3): eigene Kopfzeile mit Scroll-Kante statt Materials LargeTopAppBar – der
    // Inhalt läuft unter der Leiste durch, sein oberes Polster kommt von LiNavigationLayout
    val state = rememberLiNavigationState()
    state.position = scrollPosition
    val direction = LocalLayoutDirection.current
    Scaffold(
        modifier = modifier.nestedScroll(state.nestedScrollConnection),
        bottomBar = bottomBar,
        containerColor = LiCupertino.groupedBackground(),
    ) { padding ->
        LiNavigationLayout(
            backArrowVisible = backArrowVisible,
            label = label,
            isExpandedScreen = isExpandedScreen,
            state = state,
            actions = actions,
        ) { top ->
            content(
                PaddingValues(
                    start = padding.calculateStartPadding(direction),
                    top = top,
                    end = padding.calculateEndPadding(direction),
                    bottom = padding.calculateBottomPadding(),
                ),
            )
        }
    }
}
