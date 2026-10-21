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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    // LiLaunch (9af8e6e9): Wert rechts (Pop-up-Knopf, Detailwert) darf bei großer Schrift unter den Titel
    stackEndWidget: Boolean = false,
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
    // (56 dp, Ripple) – mindestens 52 hoch (Kit 27, c9d8ee28 A4), Rand 16, beim Drücken grau hinterlegt
    // iOS: Trennlinie beginnt beim Texteinzug – ohne Symbol bei 16, mit Symbol vorn wie UIKit beim
    // Textbeginn. Fuge links übermalen; den Einzug liefert das Messen der Zeile
    val separatorInset = remember { IntArray(1) }
    Column(
        modifier.drawBehind {
            val fuge = 1f // Haarlinie, wie LiCupertino.separatorThickness()
            val inset = maxOf(16.dp.toPx(), separatorInset[0].toFloat())
            drawRect(cell, topLeft = Offset(0f, -fuge), size = Size(inset, fuge))
        },
    ) {
        val fontScale = LocalDensity.current.fontScale
        Layout(
            content = {
                CompositionLocalProvider(LocalContentColor provides contentColor) {
                    if (startWidget != null) Box(Modifier.layoutId(SlotStart)) { startWidget() }
                    Column(Modifier.layoutId(SlotText)) {
                        titleContent()
                        descriptionContent?.invoke()
                    }
                    if (endWidget != null) Box(Modifier.layoutId(SlotEnd)) { endWidget() }
                }
            },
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
                .padding(horizontal = 16.dp),
        ) { measurables, constraints ->
            // Text 15 + 22 + 15 = 52 (Michelle/Richard 0.2.106: Padding kam bisher zur Mindesthöhe
            // dazu); Schalter und Werte sitzen mittig in der Zeile und machen sie nicht höher. Mit
            // Untertitel 15 + 22 + 18 + 15 = 70 (Kit „Tall“ 68 – Annahme, wächst mit der Schrift)
            val padV = LiCupertino.RowPaddingVertical.roundToPx()
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val start = measurables.firstOrNull { it.layoutId == SlotStart }?.measure(loose)
            val startW = start?.let { it.width + 16.dp.roundToPx() } ?: 0
            separatorInset[0] = 16.dp.roundToPx() + startW
            val textM = measurables.first { it.layoutId == SlotText }
            val end = measurables.firstOrNull { it.layoutId == SlotEnd }
                ?.measure(loose.copy(maxWidth = (constraints.maxWidth - startW).coerceAtLeast(0)))
            val endW = end?.let { it.width + 8.dp.roundToPx() } ?: 0
            val beside = (constraints.maxWidth - startW - endW).coerceAtLeast(0)
            // iOS (valueCell): Passt der Wert bei großer Schrift nicht mehr neben den Titel, rückt
            // er darunter, statt den Titel mitten im Wort zu brechen (Michelle 200 %, HIG
            // „stacked layout where text appears above secondary items“). Schalter bleiben rechts,
            // außer in den Bedienungshilfen-Größen (siehe isAccessibilityTextSize).
            val stack = stackEndWidget && end != null &&
                shouldStack(textM.minIntrinsicWidth(Constraints.Infinity), textM.maxIntrinsicWidth(Constraints.Infinity), beside, fontScale)
            val text = textM.measure(
                loose.copy(maxWidth = if (stack) constraints.maxWidth - startW else beside),
            )
            val minH = constraints.minHeight
            if (stack) {
                end!!
                val gap = 2.dp.roundToPx()
                val h = maxOf(minH, padV + text.height + gap + end.height + padV, start?.height ?: 0)
                layout(constraints.maxWidth, h) {
                    start?.placeRelative(0, verticalAlignment.align(start.height, h))
                    text.placeRelative(startW, padV)
                    end.placeRelative(startW, padV + text.height + gap)
                }
            } else {
                val textH = text.height + 2 * padV
                val h = maxOf(minH, textH, start?.height ?: 0, end?.height ?: 0)
                layout(constraints.maxWidth, h) {
                    start?.placeRelative(0, verticalAlignment.align(start.height, h))
                    text.placeRelative(startW, verticalAlignment.align(textH, h) + padV)
                    end?.placeRelative(constraints.maxWidth - end.width, verticalAlignment.align(end.height, h))
                }
            }
        }
    }
}

private const val SlotStart = "start"
private const val SlotText = "text"
private const val SlotEnd = "end"

// Ab hier stapelt iOS Zellen auch ohne Engpass im Wort: größte Standardgröße xxxL = 23/17 ≈ 1,35
private const val LargeFontScale = 1.35f

/**
 * Wert unter den Titel, wenn das längste Wort nicht danebenpasst, der Titel mehr als zwei Zeilen
 * bräuchte oder die Schrift zu den Bedienungshilfen-Größen gehört (Michelle 0.2.107: dann alle).
 */
private fun shouldStack(textMin: Int, textMax: Int, beside: Int, fontScale: Float) =
    textMin > beside || textMax > 2 * beside || fontScale >= LargeFontScale

/**
 * Titel mit Wert rechts (z. B. Regler „100 %“), der bei großer Schrift unter den Titel rückt wie
 * [PreferenceTemplate] mit stackEndWidget – sonst bricht der Titel mitten im Wort (Michelle 0.2.107).
 */
@Composable
fun PreferenceTitleWithValue(title: @Composable () -> Unit, value: @Composable () -> Unit) {
    val fontScale = LocalDensity.current.fontScale
    Layout(
        content = {
            Box(Modifier.layoutId(SlotText)) { title() }
            Box(Modifier.layoutId(SlotEnd)) {
                CompositionLocalProvider(LocalContentColor provides LiCupertino.secondaryLabel()) { value() }
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val textM = measurables.first { it.layoutId == SlotText }
        val end = measurables.first { it.layoutId == SlotEnd }.measure(loose)
        val gap = 8.dp.roundToPx()
        val beside = (constraints.maxWidth - end.width - gap).coerceAtLeast(0)
        val stack = shouldStack(textM.minIntrinsicWidth(Constraints.Infinity), textM.maxIntrinsicWidth(Constraints.Infinity), beside, fontScale)
        val text = textM.measure(loose.copy(maxWidth = if (stack) constraints.maxWidth else beside))
        if (stack) {
            layout(constraints.maxWidth, text.height + end.height) {
                text.placeRelative(0, 0)
                end.placeRelative(0, text.height)
            }
        } else {
            val h = maxOf(text.height, end.height)
            layout(constraints.maxWidth, h) {
                text.placeRelative(0, (h - text.height) / 2)
                end.placeRelative(constraints.maxWidth - end.width, (h - end.height) / 2)
            }
        }
    }
}

@Composable
fun ProvideTitleTextStyle(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalTextStyle provides MaterialTheme.typography.bodyLarge.copy(
            fontSize = LiCupertino.TitleSize,
            lineHeight = LiCupertino.TitleLineHeight,
            lineHeightStyle = CellLineHeightStyle,
            // LiLaunch (ad026645): Silbentrennung wie iOS statt Bruch mitten im Wort
            // („Home-Bildschirm-Drehu|ng“ bei 200 %, Michelle 0.2.143)
            hyphens = Hyphens.Auto,
            lineBreak = LineBreak.Paragraph,
        ),
        content = content,
    )
}

@Composable
fun ProvideDescriptionTextStyle(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalContentColor provides LiCupertino.secondaryLabel(),
        LocalTextStyle provides MaterialTheme.typography.bodyMedium.copy(
            fontSize = LiCupertino.FootnoteSize,
            lineHeight = LiCupertino.FootnoteLineHeight,
            // Kit 27 Footnote −0,08 (bodyMedium ist Subheadline −0,23)
            letterSpacing = (-0.08).sp,
            lineHeightStyle = CellLineHeightStyle,
            hyphens = Hyphens.Auto,
            lineBreak = LineBreak.Paragraph,
        ),
        content = content,
    )
}

private val CellLineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/**
 * LiLaunch (ad026645): Bedienungshilfen-Größe der Schrift (iOS AX1 und größer: Body 28 statt 17,
 * also ab ≈ 160 %). Dann steht auch ein Schalter unter dem Text, und die Zeile wird zweistufig
 * (Michelle 0.2.143: „Home-Bildschirm-Drehung“ brach bei 200 % neben dem Schalter im Wort).
 */
@Composable
fun isAccessibilityTextSize(): Boolean = LocalDensity.current.fontScale >= AccessibilityFontScale

private const val AccessibilityFontScale = 1.6f
