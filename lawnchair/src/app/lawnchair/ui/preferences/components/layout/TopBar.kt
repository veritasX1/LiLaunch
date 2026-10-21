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
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import li.material.LiGlas
import li.material.LiMaterial
import li.material.liMaterial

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
                    CupertinoBack(backLabel) { backDispatcher?.onBackPressed() }
                }
            },
            // Kit 27: obere Leiste 54 hoch (C.4)
            expandedHeight = BAR_HEIGHT,
            scrollBehavior = scrollBehavior,
            colors = TopAppBarDefaults.topAppBarColors().copy(
                containerColor = LiCupertino.groupedBackground(),
                scrolledContainerColor = LiCupertino.groupedBackground(),
                navigationIconContentColor = LiCupertino.tint(),
                actionIconContentColor = LiCupertino.tint(),
            ),
        )
    } else {
        // Kit 27 (c9d8ee28 A3): großer Titel Large Title Bold 34/41, Laufweite +0,40; eingeklappt
        // Subheadline betont (Semibold 15) mittig wie die Navigationsleiste
        val typography = MaterialTheme.typography
        MaterialTheme(
            typography = typography.copy(
                headlineMedium = typography.headlineMedium.copy(
                    fontSize = 34.sp,
                    lineHeight = 41.sp,
                    letterSpacing = 0.4.sp,
                    fontWeight = FontWeight.Bold,
                ),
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
            // Kit 27: obere Leiste 54 hoch unter der Statusleiste (C.4, Toolbar - Top 5553:32641)
            collapsedHeight = BAR_HEIGHT,
            scrollBehavior = scrollBehavior,
            colors = TopAppBarDefaults.topAppBarColors().copy(
                containerColor = LiCupertino.groupedBackground(),
                scrolledContainerColor = LiCupertino.groupedBackground(),
                navigationIconContentColor = LiCupertino.tint(),
                actionIconContentColor = LiCupertino.tint(),
            ),
        )
        // Eingeklappter Titel mittig über der Kopfzeile (54 hoch, unter der Statusleiste)
        val collapsed = scrollBehavior?.state?.collapsedFraction ?: 1f
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .fillMaxWidth()
                .height(BAR_HEIGHT)
                .padding(horizontal = COLLAPSED_TITLE_SIDE)
                .graphicsLayer { alpha = collapsed },
        ) {
            Text(
                text = label,
                fontSize = COLLAPSED_TITLE_SP,
                lineHeight = COLLAPSED_TITLE_LINE,
                letterSpacing = (-0.23).sp,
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

// Kit 27, Change log 27.0.0: Titel der Leiste „Subheadline“ betont (Semibold 15/20, −0,23) mit
// enger Zeilenhöhe – „tight“ als 20 − 2 = 18 ist eine Annahme
private val COLLAPSED_TITLE_SP = 15.sp
private val COLLAPSED_TITLE_LINE = 18.sp

// Kit 27 (C.4): obere Leiste 54, Rand 16, Glasknopf 44 – der Titel hält 16 + 44 + 8 Abstand
private val BAR_HEIGHT = 54.dp
private val BAR_MARGIN = 16.dp
private val GLASS_BUTTON = 44.dp
private val COLLAPSED_TITLE_SIDE = BAR_MARGIN + GLASS_BUTTON + 8.dp

/** Titel der Seiten im Stapel (Eintrags-Id → Titel), damit die Zurück-Taste die vorige Seite nennen kann. */
private object PageTitles {
    val titles = LinkedHashMap<String, String>()

    /** Titel der Seite unter [id] im Stapel (Einfügereihenfolge = Stapelreihenfolge). */
    fun previous(id: String): String? {
        val keys = titles.keys.toList()
        val i = keys.indexOf(id)
        return if (i > 0) titles[keys[i - 1]] else null
    }
}

/**
 * iOS-27-Zurück-Taste wie das Kit (C.4 `Type=Back` 5432:23136, Change log 27.0.0): runder
 * Glasknopf 44 (Liquid Glass Regular – Small) mit Chevron „‹“ Semibold in Textfarbe, ohne Titel
 * („Show Title“ ab Werk aus; HIG „Toolbars“: Zurück als Symbol, ohne Text). Den Titel der vorigen
 * Seite sagt die Bedienungshilfe an („Zurück, Allgemein“). Einstellungsseiten haben keine Fassung,
 * das Glas zeigt dort die Ersatzfläche mit Rand und Glanz.
 */
@Composable
private fun CupertinoBack(previousTitle: String?, onClick: () -> Unit) {
    val back = stringResource(R.string.lilaunch_back)
    val dark = LiCupertino.isDark()
    val color = LiCupertino.label()
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(start = BAR_MARGIN - 4.dp) // Material setzt 4 vor das Symbol
            .size(GLASS_BUTTON)
            .liMaterial(LiMaterial.REGULAR, CircleShape, dunkel = dark, glas = LiGlas.KLEIN)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = previousTitle?.let { "$back, $it" } ?: back },
    ) {
        // SF „chevron.backward“ Semibold 17 nachgezeichnet (Größe nicht belegt)
        Canvas(Modifier.size(width = 10.dp, height = 18.dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.85f, size.height * 0.08f)
                lineTo(size.width * 0.15f, size.height * 0.5f)
                lineTo(size.width * 0.85f, size.height * 0.92f)
            }
            drawPath(path, color, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
