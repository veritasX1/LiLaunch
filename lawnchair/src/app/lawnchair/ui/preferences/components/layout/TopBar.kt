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

import app.lawnchair.ui.preferences.components.LiCupertino
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavBackStackEntry
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.launcher3.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TopBar(
    backArrowVisible: Boolean,
    label: String,
    isExpandedScreen: Boolean,
    modifier: Modifier = Modifier,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val buttonPadding = 4.dp
    // iOS: Die Zurück-Taste trägt den Titel der vorigen Seite (9af8e6e9, Kopfzeile)
    val entry = LocalLifecycleOwner.current as? NavBackStackEntry
    // Schon beim Aufbau eintragen: sonst kennt die Seite sich selbst noch nicht, findet keinen
    // Vorgänger und zeigt „Zurück“ (Michelle 0.2.112)
    remember(entry, label) { entry?.let { PageTitles.titles[it.id] = label } }
    DisposableEffect(entry) {
        if (entry == null) return@DisposableEffect onDispose { }
        // Seite verlässt den Stapel → Titel weg; im Stapel liegende Seiten sind nur gestoppt
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY) PageTitles.titles.remove(entry.id)
        }
        entry.lifecycle.addObserver(observer)
        onDispose { entry.lifecycle.removeObserver(observer) }
    }
    val backLabel = entry?.let { PageTitles.previous(it.id) }

    if (isExpandedScreen) {
        TopAppBar(
            modifier = modifier,
            title = {
                Text(
                    text = label,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            actions = {
                Row(modifier = Modifier.padding(horizontal = buttonPadding)) {
                    actions()
                }
            },
            navigationIcon = {
                if (backArrowVisible) {
                    Box(modifier = Modifier.padding(buttonPadding)) {
                        ClickableIcon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            onClick = { backDispatcher?.onBackPressed() },
                        )
                    }
                }
            },
            scrollBehavior = scrollBehavior,
            colors = TopAppBarDefaults.topAppBarColors().copy(
                containerColor = LiCupertino.groupedBackground(),
                scrolledContainerColor = LiCupertino.groupedBackground(),
                navigationIconContentColor = LiCupertino.tint(),
                actionIconContentColor = LiCupertino.tint(),
            ),
        )
    } else {
        // iOS: großer Titel Bold 34 (Richard), eingeklappt 17 Semibold mittig wie die Navigationsleiste
        val typography = MaterialTheme.typography
        MaterialTheme(
            typography = typography.copy(
                headlineMedium = typography.headlineMedium.copy(fontSize = 34.sp, fontWeight = FontWeight.Bold),
                titleLarge = typography.titleLarge.copy(fontSize = COLLAPSED_TITLE_SP, fontWeight = FontWeight.SemiBold),
            ),
        ) {
        Box(modifier) {
        LargeTopAppBar(
            title = {
                // Material zeigt denselben Titel groß (34) und eingeklappt in der Kopfzeile links;
                // eingeklappt steht er bei iOS mittig – den zeichnet die Ebene darüber
                if (LocalTextStyle.current.fontSize == COLLAPSED_TITLE_SP) {
                    Spacer(Modifier)
                } else {
                    Text(
                        text = label,
                        // LiLaunch (9af8e6e9): großer Titel wie iOS fett
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            actions = {
                Row(modifier = Modifier.padding(horizontal = buttonPadding)) {
                    actions()
                }
            },
            navigationIcon = {
                if (backArrowVisible) {
                    CupertinoBack(backLabel) { backDispatcher?.onBackPressed() }
                }
            },
            scrollBehavior = scrollBehavior,
            colors = TopAppBarDefaults.topAppBarColors().copy(
                containerColor = LiCupertino.groupedBackground(),
                scrolledContainerColor = LiCupertino.groupedBackground(),
                navigationIconContentColor = LiCupertino.tint(),
                actionIconContentColor = LiCupertino.tint(),
            ),
        )
        // Eingeklappter Titel 17 Semibold mittig über der Kopfzeile (64 hoch, unter der Statusleiste)
        val collapsed = scrollBehavior?.state?.collapsedFraction ?: 1f
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = COLLAPSED_TITLE_SIDE)
                .graphicsLayer { alpha = collapsed },
        ) {
            Text(
                text = label,
                fontSize = COLLAPSED_TITLE_SP,
                fontWeight = FontWeight.SemiBold,
                color = LiCupertino.label(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        }
        }
    }
}

private val COLLAPSED_TITLE_SP = 17.sp

// Platz für „‹ Titel“ links und Aktionen rechts (nicht belegt)
private val COLLAPSED_TITLE_SIDE = 96.dp

/** Titel der Seiten im Stapel (Eintrags-Id → Titel), damit die nächste Seite „‹ Titel“ zeigen kann. */
private object PageTitles {
    val titles = LinkedHashMap<String, String>()

    /** Titel der Seite unter [id] im Stapel (Einfügereihenfolge = Stapelreihenfolge). */
    fun previous(id: String): String? {
        val keys = titles.keys.toList()
        val i = keys.indexOf(id)
        return if (i > 0) titles[keys[i - 1]] else null
    }
}

// Längere Titel passen nicht neben den eingeklappten Titel; iOS zeigt dann „Zurück“ (Länge nicht belegt)
private const val MAX_BACK_TITLE = 14

/**
 * iOS-Zurück-Taste: ‹ und der Titel der vorigen Seite in Systemblau (Richard: Chevron + Text
 * #007AFF), ohne bekannten oder bei zu langem Titel „Zurück“.
 */
@Composable
private fun CupertinoBack(previousTitle: String?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
    ) {
        Text(text = "‹", fontSize = 28.sp, color = LiCupertino.tint(), modifier = Modifier.padding(end = 4.dp))
        Text(
            text = previousTitle?.takeIf { it.length <= MAX_BACK_TITLE } ?: stringResource(R.string.lilaunch_back),
            fontSize = 17.sp,
            color = LiCupertino.tint(),
            maxLines = 1,
        )
    }
}
