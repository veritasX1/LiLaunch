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

package app.lawnchair.ui.preferences.components.layout

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.lawnchair.ui.preferences.components.LiCupertino
import kotlinx.coroutines.launch
import li.ui.LiFarben
import kotlin.math.roundToInt

/*
 * LiLaunch (c9d8ee28): iOS-Gegenstücke für die letzten sichtbaren Material-3-Bausteine (IconButton,
 * CircularProgressIndicator, Checkbox, ripple, SwipeToDismissBox). Maße aus Apples iOS-18-Vorlage
 * (Templates + Guides.sketch, Symbolname in Klammern), wo nicht „Annahme“ steht – Kit 27 hat dafür
 * keine eigenen Werte geliefert.
 */

/**
 * Randloser Knopf wie UIButton (.plain): kein Kreis, keine Welle; beim Drücken wird der Inhalt
 * blasser. Tippfläche 44 × 44 (HIG „Buttons“). Gedrückt 35 % Deckkraft: Annahme.
 */
@Composable
fun CupertinoPlainButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = if (pressed) PRESSED_ALPHA else 1f,
        // iOS: sofort blass, beim Loslassen kurz zurückblenden
        animationSpec = if (pressed) tween(0) else tween(FADE_MS),
        label = "pressed",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(MIN_TOUCH)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)
            .alpha(alpha),
    ) {
        content()
    }
}

/**
 * UIActivityIndicatorView (.medium) statt Materials Kreisring: acht Speichen 3 × 7, Ecke 1,5, auf
 * 22 × 22, Farbe #8E8E93 hell wie dunkel (Progress Indicators/…/Indeterminate Spinner - Small).
 * Deckkraft im Uhrzeigersinn hinter der vordersten Speiche 15 → 87 %, die Spitze wandert im
 * Uhrzeigersinn. Eine Umdrehung pro Sekunde in acht Schritten: Annahme.
 */
@Composable
fun CupertinoActivityIndicator(
    modifier: Modifier = Modifier,
    color: Color = ACTIVITY_GRAY,
) {
    val transition = rememberInfiniteTransition(label = "activity")
    val turn by transition.animateFloat(
        initialValue = 0f,
        targetValue = SPOKES.toFloat(),
        animationSpec = infiniteRepeatable(tween(ACTIVITY_PERIOD_MS, easing = LinearEasing)),
        label = "spokes",
    )
    Canvas(modifier.size(ACTIVITY_SIZE)) {
        val unit = size.minDimension / 22f
        val head = turn.toInt() % SPOKES
        for (i in 0 until SPOKES) {
            // i Schritte hinter der Spitze (gegen den Uhrzeigersinn): 1, 0,87, 0,75 … 0,15
            val behind = (head - i + SPOKES) % SPOKES
            rotate(i * 360f / SPOKES) {
                drawRoundRect(
                    color = color.copy(alpha = color.alpha * SPOKE_ALPHA[behind]),
                    topLeft = Offset(center.x - 1.5f * unit, center.y - 11f * unit),
                    size = Size(3f * unit, 7f * unit),
                    cornerRadius = CornerRadius(1.5f * unit),
                )
            }
        }
    }
}

/**
 * Bearbeiten-Knopf einer Tabellenzeile: grüner Kreis mit „+“ (einfügen) oder roter mit „−“
 * (entfernen), 22 groß in 44 Tippfläche, Strich 1,6 und 11,4 lang (Tables/…/Row/Editing/Insert,
 * …/Delete). Farben aus dem Kit 27.
 */
@Composable
fun CupertinoEditControl(
    insert: Boolean,
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val fill = LiCupertino.systemColor(if (insert) LiCupertino.SystemColor.GREEN else LiCupertino.SystemColor.RED)
    CupertinoPlainButton(onClick = onClick, modifier = modifier, contentDescription = contentDescription) {
        Canvas(Modifier.size(22.dp)) {
            drawCircle(fill)
            val half = 5.7.dp.toPx()
            val stroke = 1.6.dp.toPx()
            drawLine(Color.White, Offset(center.x - half, center.y), Offset(center.x + half, center.y), stroke, StrokeCap.Round)
            if (insert) {
                drawLine(Color.White, Offset(center.x, center.y - half), Offset(center.x, center.y + half), stroke, StrokeCap.Round)
            }
        }
    }
}

/**
 * Griff zum Umsortieren wie in iOS-Tabellen (SF-Symbol „line.3.horizontal“ in 17 pt, Feld 38 × 44,
 * Tables/…/Accessories - Trailing/…/Grabber): drei Linien in tertiärer Textfarbe statt Materials
 * Knopf. Linienmaße (17 × 1,5, Abstand 5) nachgezeichnet: Annahme.
 */
@Composable
fun CupertinoReorderGrip(modifier: Modifier = Modifier) {
    val color = LiCupertino.tertiaryLabel()
    Box(modifier.size(width = 38.dp, height = MIN_TOUCH), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(width = 17.dp, height = 12.dp)) {
            val stroke = 1.5.dp.toPx()
            for (i in 0..2) {
                val y = stroke / 2 + i * (size.height - stroke) / 2
                drawLine(color, Offset(stroke / 2, y), Offset(size.width - stroke / 2, y), stroke, StrokeCap.Round)
            }
        }
    }
}

/**
 * iOS-Hervorhebung statt Materials Welle: Beim Drücken wird der Inhalt blasser wie bei UIButton
 * (.plain), beim Loslassen blendet er zurück. Im Thema als LocalIndication gesetzt, damit jedes
 * `clickable` ohne eigene Angabe so reagiert – auch Text- und Symbolknöpfe in Glaskapseln, wo eine
 * graue Fläche falsch aussähe. Listenzeilen hinterlegen grau über PreferenceTemplate (systemGray4).
 */
object CupertinoHighlight : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = HighlightNode(interactionSource)

    override fun equals(other: Any?) = other === this

    override fun hashCode() = System.identityHashCode(this)

    private class HighlightNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
        private val pressed = Animatable(0f)
        private val paint = Paint()

        override fun onAttach() {
            coroutineScope.launch {
                val presses = mutableListOf<PressInteraction.Press>()
                source.interactions.collect { interaction ->
                    when (interaction) {
                        is PressInteraction.Press -> presses += interaction
                        is PressInteraction.Release -> presses -= interaction.press
                        is PressInteraction.Cancel -> presses -= interaction.press
                        else -> return@collect
                    }
                    if (presses.isNotEmpty()) {
                        launch { pressed.snapTo(1f) }
                    } else {
                        launch { pressed.animateTo(0f, tween(FADE_MS)) }
                    }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            val p = pressed.value
            if (p <= 0f) {
                drawContent()
                return
            }
            paint.alpha = 1f - (1f - PRESSED_ALPHA) * p
            drawIntoCanvas { canvas ->
                canvas.saveLayer(Rect(Offset.Zero, size), paint)
                drawContent()
                canvas.restore()
            }
        }
    }
}

/**
 * Wischen zum Löschen wie in iOS-Listen statt Materials SwipeToDismissBox: Nach links wischen legt
 * die rote Aktion [deleteLabel] frei (72 breit, Tables/…/Row/iPhone/Actions - Trailing), Tippen
 * darauf oder ganz durchwischen (über die halbe Breite) löscht. Für Bedienungshilfen steht die
 * Aktion als eigene Aktion der Zeile bereit. Schrift der Aktion (17, weiß) und Schwellen: Annahme.
 */
@Composable
fun CupertinoSwipeToDelete(
    deleteLabel: String,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val offset = remember { Animatable(0f) }
    val actionPx = with(LocalDensity.current) { SWIPE_ACTION_WIDTH.toPx() }
    BoxWithConstraints(
        modifier
            .clip(shape)
            .semantics {
                customActions = listOf(CustomAccessibilityAction(deleteLabel) { onDelete(); true })
            },
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        fun settle(velocity: Float) {
            val shown = -offset.value
            scope.launch {
                when {
                    shown > widthPx / 2 || velocity < -FLING_PX_PER_S && shown > actionPx -> {
                        haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                        offset.animateTo(-widthPx, tween(FADE_MS))
                        onDelete()
                    }
                    shown > actionPx / 2 && velocity <= FLING_PX_PER_S -> offset.animateTo(-actionPx)
                    else -> offset.animateTo(0f)
                }
            }
        }
        val revealed = -offset.value
        if (revealed > 0f) {
            // Rote Fläche so hoch wie die Zeile (matchParentSize – in Listen ist die Höhe sonst offen),
            // sie wächst mit dem Wischen, der Text bleibt am linken Rand der Fläche
            Box(Modifier.matchParentSize()) {
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(with(LocalDensity.current) { revealed.toDp() })
                        .background(LiCupertino.destructive())
                        .clickable(role = Role.Button, onClick = {
                            scope.launch { offset.animateTo(-widthPx, tween(FADE_MS)) }
                            onDelete()
                        }),
                ) {
                    Text(
                        text = deleteLabel,
                        color = Color.White,
                        fontSize = 17.sp,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(SWIPE_ACTION_WIDTH),
                    )
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        scope.launch { offset.snapTo((offset.value + delta).coerceIn(-widthPx, 0f)) }
                    },
                    onDragStopped = { velocity -> settle(velocity) },
                ),
        ) {
            content()
            // Offene Aktion: Tippen auf die Zeile schließt sie wieder (iOS)
            if (revealed > 0f) {
                Box(
                    Modifier
                        .matchParentSize()
                        .clickable(interactionSource = null, indication = null) {
                            scope.launch { offset.animateTo(0f) }
                        },
                )
            }
        }
    }
}

/**
 * Sperrende Wartemeldung wie eine iOS-Meldung ohne Knöpfe (statt Materials AlertDialog mit
 * Kreisring): Karte 300 breit, Ecke 34, Titel und Text 17 wie [app.lawnchair.ui.CupertinoAlert]
 * (Kit 27), dazwischen die Aktivitätsanzeige. Lässt sich weder per Zurück noch per Tippen daneben
 * schließen. Fläche deckend wie LiMaterial bei „Transparenz reduzieren“; Abstand 16 zur Anzeige:
 * Annahme.
 */
@Composable
fun CupertinoProgressAlert(title: String, message: String) {
    val dark = LiCupertino.isDark()
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(300.dp)
                .clip(RoundedCornerShape(34.dp))
                .background(LiFarben.menueFlaeche(dark))
                .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 24.dp),
        ) {
            Text(
                text = title,
                color = LiCupertino.label(),
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            CupertinoActivityIndicator(Modifier.padding(vertical = 16.dp))
            Text(
                text = message,
                color = LiCupertino.label(),
                fontSize = 17.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private val MIN_TOUCH: Dp = 44.dp
private const val PRESSED_ALPHA = 0.35f
private const val FADE_MS = 250

private const val SPOKES = 8
private val SPOKE_ALPHA = floatArrayOf(1f, 0.87f, 0.75f, 0.63f, 0.51f, 0.39f, 0.27f, 0.15f)
private val ACTIVITY_SIZE = 22.dp
private val ACTIVITY_GRAY = Color(0xFF8E8E93)
private const val ACTIVITY_PERIOD_MS = 1000

private val SWIPE_ACTION_WIDTH = 72.dp
private const val FLING_PX_PER_S = 1500f
