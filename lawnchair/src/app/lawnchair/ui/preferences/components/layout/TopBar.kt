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

import android.os.Build
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavBackStackEntry
import app.lawnchair.ui.preferences.components.LiCupertino
import com.android.launcher3.R
import kotlin.math.roundToInt
import li.material.LiGlas
import li.material.LiMaterial
import li.material.liMaterial

/**
 * Wie weit der Inhalt unter der Kopfzeile nach oben gescrollt ist (px, ab 0). Gezählt wird, was
 * der Inhalt beim Scrollen verbraucht ([nestedScrollConnection] an den Rahmen der Seite hängen).
 */
@Stable
class LiNavigationState {
    var scrolled by mutableFloatStateOf(0f)
        private set

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            scrolled = (scrolled - consumed.y).coerceAtLeast(0f)
            // Zieht man weiter nach unten, obwohl der Inhalt nichts mehr nimmt, steht er oben: Zähler
            // zurück auf 0. Fängt Abweichungen nach scrollTo oder gekürzten Listen (Suche) wieder ein
            if (available.y > 0f && consumed.y == 0f) scrolled = 0f
            return Offset.Zero
        }
    }
}

@Composable
fun rememberLiNavigationState() = remember { LiNavigationState() }

/**
 * LiLaunch (c9d8ee28 A3, HIG Toolbars Regel 9): Kopfzeile wie iOS 26/27 statt Materials deckender
 * LargeTopAppBar. Der Inhalt läuft unter der Leiste durch; oben liegt nur der Scroll-Kanteneffekt
 * („soft“: Unschärfe, Kit 27 Blur 10, plus Verblassen in die Seitenfarbe), darüber schweben der
 * Zurück-Glasknopf und die Aktionskapsel. Der große Titel (Large Title 34/41) ist Teil des Inhalts
 * und scrollt mit weg; ist er unter der Leiste, erscheint der eingeklappte Titel mittig.
 * [content] bekommt den oberen Abstand (Statusleiste + Leiste + großer Titel), den der Inhalt als
 * Polster nehmen soll. Auf großen Bildschirmen (zwei Spalten) kein großer Titel.
 * [header] (z. B. ein Suchfeld) steht unter dem großen Titel und scrollt mit ihm.
 * Annahmen (nicht im Kit): Höhe der Titelzeile 52, Verblassen 24 unten in der Kante, Deckkraft der
 * Seitenfarbe oben 70 % (ohne Unschärfe, unter Android 12: 90 %).
 */
@Composable
fun LiNavigationLayout(
    backArrowVisible: Boolean,
    label: String,
    isExpandedScreen: Boolean,
    state: LiNavigationState,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    header: (@Composable () -> Unit)? = null,
    content: @Composable (top: Dp) -> Unit,
) {
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    // iOS: Die Zurück-Taste nennt der Bedienungshilfe die vorige Seite (9af8e6e9, Kopfzeile)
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

    val density = LocalDensity.current
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val largeTitle = if (isExpandedScreen) 0.dp else LARGE_TITLE_AREA
    val titleArea = largeTitle + if (header != null) HEADER_AREA else 0.dp
    val edge = statusBar + BAR_HEIGHT
    val background = LiCupertino.groupedBackground()

    Box(modifier.fillMaxSize()) {
        // Inhalt samt großem Titel, oben unter der Kante unscharf und verblassend
        Box(Modifier.fillMaxSize().scrollEdge(edge, background)) {
            content(edge + titleArea)
            if (header != null) {
                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(HEADER_AREA)
                        .offset { IntOffset(0, (edge.toPx() + largeTitle.toPx() - state.scrolled).roundToInt()) }
                        .padding(horizontal = BAR_MARGIN),
                ) {
                    header()
                }
            }
            if (!isExpandedScreen) {
                Box(
                    contentAlignment = Alignment.BottomStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(largeTitle)
                        .offset { IntOffset(0, (edge.toPx() - state.scrolled).roundToInt()) }
                        .padding(start = BAR_MARGIN, end = BAR_MARGIN, bottom = LARGE_TITLE_BOTTOM),
                ) {
                    Text(
                        text = label,
                        fontSize = 34.sp,
                        lineHeight = 41.sp,
                        letterSpacing = 0.4.sp,
                        fontWeight = FontWeight.Bold,
                        color = LiCupertino.label(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                }
            }
        }
        // Schwebende Leiste: keine eigene Fläche, nur Knöpfe und der eingeklappte Titel
        CompositionLocalProvider(LocalContentColor provides LiCupertino.label()) {
            Box(
                Modifier
                    .padding(top = statusBar)
                    .fillMaxWidth()
                    .height(BAR_HEIGHT),
            ) {
                if (backArrowVisible) {
                    CupertinoBack(
                        backLabel,
                        Modifier.align(Alignment.CenterStart).padding(start = BAR_MARGIN),
                    ) { backDispatcher?.onBackPressed() }
                }
                // Mittig, sobald der große Titel unter der Leiste liegt (auf großen Bildschirmen immer)
                val titleAlpha = if (isExpandedScreen) {
                    1f
                } else {
                    val scrolled = with(density) { state.scrolled.toDp() }
                    ((scrolled - (largeTitle - COLLAPSED_FADE)) / COLLAPSED_FADE).coerceIn(0f, 1f)
                }
                Text(
                    text = label,
                    fontSize = COLLAPSED_TITLE_SP,
                    lineHeight = COLLAPSED_TITLE_LINE,
                    letterSpacing = (-0.23).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LiCupertino.label(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = COLLAPSED_TITLE_SIDE)
                        .graphicsLayer { alpha = titleAlpha },
                )
                ToolbarGlassGroup(
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = BAR_MARGIN),
                    content = actions,
                )
            }
        }
    }
}

/**
 * Scroll-Kanteneffekt „soft“ über den oberen [edge]: der Inhalt dort unscharf (ab Android 12 per
 * RenderEffect, Kit 27 Blur 10), weich nach unten auslaufend, und verblassend in [background].
 */
@Composable
private fun Modifier.scrollEdge(edge: Dp, background: Color): Modifier {
    val sharp = rememberGraphicsLayer()
    val blurred = rememberGraphicsLayer()
    val masked = rememberGraphicsLayer()
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return drawWithContent {
        val zone = edge.toPx().coerceAtMost(size.height)
        val fade = EDGE_FADE.toPx().coerceAtMost(zone)
        sharp.record { this@drawWithContent.drawContent() }
        drawLayer(sharp)
        if (zone <= 0f) return@drawWithContent
        // Unten weich auslaufen: oben ganz, ab zone − fade abnehmend bis 0
        val mask = Brush.verticalGradient(
            0f to Color.Black,
            (zone - fade) / zone to Color.Black,
            1f to Color.Transparent,
            endY = zone,
        )
        if (canBlur) {
            val r = EDGE_BLUR.toPx()
            blurred.renderEffect = BlurEffect(r, r, TileMode.Clamp)
            blurred.record { drawLayer(sharp) }
            masked.compositingStrategy = CompositingStrategy.Offscreen
            masked.record {
                drawLayer(blurred)
                drawRect(mask, size = Size(size.width, zone), blendMode = BlendMode.DstIn)
            }
            clipRect(bottom = zone) { drawLayer(masked) }
        }
        val top = if (canBlur) EDGE_TINT else EDGE_TINT_NO_BLUR
        drawRect(
            Brush.verticalGradient(
                0f to background.copy(alpha = top),
                (zone - fade) / zone to background.copy(alpha = top),
                1f to background.copy(alpha = 0f),
                endY = zone,
            ),
            size = Size(size.width, zone),
        )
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

// Annahmen: Zeile des großen Titels 52 (41 + 11 unten), eingeklappter Titel blendet über die
// letzten 12 ein, Kante läuft über 24 aus
private val LARGE_TITLE_AREA = 52.dp
private val LARGE_TITLE_BOTTOM = 8.dp
private val COLLAPSED_FADE = 12.dp
private val EDGE_FADE = 24.dp

// Kopf unter dem Titel: Suchfeld 44 (Kit 27 C.4) + 8 Abstand zum Inhalt (Annahme)
private val HEADER_AREA = 52.dp

// Kit 27: Scroll Edge Effect Blur 10 (5661:26977); Deckkraft der Seitenfarbe Annahme
private val EDGE_BLUR = 10.dp
private const val EDGE_TINT = 0.7f
private const val EDGE_TINT_NO_BLUR = 0.9f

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
private fun CupertinoBack(previousTitle: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val back = stringResource(R.string.lilaunch_back)
    val dark = LiCupertino.isDark()
    val color = LiCupertino.label()
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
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

/**
 * Aktionen rechts in der Kopfzeile als eine Glas-Kapsel um die Gruppe (c9d8ee28 A3, HIG Toolbars
 * 27, Kit C.4): 44 hoch, Glas wie der Zurück-Knopf, Symbole ohne eigenen Rahmen. Ein einzelnes
 * Symbol steht in einem runden 44er-Knopf. Ohne Inhalt (bedingte Aktionen) bleibt nichts sichtbar.
 */
@Composable
private fun ToolbarGlassGroup(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val dark = LiCupertino.isDark()
    SubcomposeLayout(modifier) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val row = subcompose("row") {
            Row(verticalAlignment = Alignment.CenterVertically, content = content)
        }.map { it.measure(loose) }
        val rowW = row.maxOfOrNull { it.width } ?: 0
        val rowH = row.maxOfOrNull { it.height } ?: 0
        if (rowW == 0) return@SubcomposeLayout layout(0, 0) {}
        val h = GLASS_BUTTON.roundToPx()
        // Einzelnes Symbol (Material-Knopf 48) → Kreis 44, sonst Kapsel um die Gruppe
        val w = if (rowW <= SINGLE_MAX.roundToPx()) h else rowW
        val glass = subcompose("glass") {
            Box(
                Modifier
                    .size(w.toDp(), h.toDp())
                    .liMaterial(LiMaterial.REGULAR, RoundedCornerShape(percent = 50), dunkel = dark, glas = LiGlas.KLEIN),
            )
        }.map { it.measure(loose) }
        val height = maxOf(h, rowH)
        layout(w, height) {
            glass.forEach { it.placeRelative(0, (height - h) / 2) }
            row.forEach { it.placeRelative((w - it.width) / 2, (height - it.height) / 2) }
        }
    }
}

// Breiter als ein Material-Knopf (48) heißt: mehr als ein Symbol
private val SINGLE_MAX = 56.dp
