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

package app.lawnchair.ui.preferences.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * LiLaunch (Karte 9af8e6e9): Einstellungen wie die iOS-18-Einstellungen – gruppierte Listen
 * („inset grouped“) mit Apples Systemfarben aus den HIG (systemGroupedBackground,
 * secondarySystemGroupedBackground, separator, secondaryLabel, systemGreen, systemBlue).
 * Hell/Dunkel folgt dem Material-Schema, das Lawnchair schon setzt.
 */
object LiCupertino {

    // Kit 27, Listen (C.3, c9d8ee28 A4 / 9af8e6e9): gruppierte Liste Ecke 26, Rand 16 zum Bildschirm,
    // 10 zwischen Gruppen; Zeile 52 (iOS 18: 44). Trennlinie: Das Kit zeichnet 1 pt in 1x, UIKit
    // nimmt 1/scale – also ein Gerätepixel (Haarlinie), siehe separatorThickness()
    val GroupRadius = 26.dp
    val GroupInset = 16.dp
    val GroupGap = 10.dp
    val RowMinHeight = 52.dp

    /** Trennlinie als Haarlinie (1 Gerätepixel) wie UIKit. */
    @Composable
    fun separatorThickness(): Dp = with(LocalDensity.current) { 1.toDp() }

    // Rand oben/unten in der Zeile: 15 + 22 + 15 = 52
    val RowPaddingVertical = 15.dp

    // Zeilen-Symbol „Rounded“ 30 × 30 (r7)
    val RowIconSize = 30.dp
    val TitleSize = 17.sp
    // SF Pro 17 (Body) hat 22 Zeilenhöhe, 13 (Footnote) 18 – sonst gilt Materials 24 bzw. 20
    val TitleLineHeight = (22f / 17f).em
    val FootnoteSize = 13.sp
    val FootnoteLineHeight = (18f / 13f).em

    @Composable
    @ReadOnlyComposable
    fun isDark() = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    @Composable
    @ReadOnlyComposable
    fun groupedBackground() = if (isDark()) Color(0xFF000000) else Color(0xFFF2F2F7)

    @Composable
    @ReadOnlyComposable
    fun cell() = if (isDark()) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)

    @Composable
    @ReadOnlyComposable
    fun separator() = if (isDark()) Color(0xFF38383A) else Color(0xFFC6C6C8)

    @Composable
    @ReadOnlyComposable
    fun label() = if (isDark()) Color(0xFFFFFFFF) else Color(0xFF000000)

    @Composable
    @ReadOnlyComposable
    // Kit iOS 27: dunkel 70 % statt 60 %
    fun secondaryLabel() = if (isDark()) Color(0xB3EBEBF5) else Color(0x993C3C43)

    @Composable
    @ReadOnlyComposable
    fun tertiaryLabel() = if (isDark()) Color(0x4DEBEBF5) else Color(0x4D3C3C43)

    /** Gedrückte Zelle (systemGray4 wie UITableViewCell-Hervorhebung; nicht aus der Vorlage). */
    @Composable
    @ReadOnlyComposable
    fun cellPressed() = if (isDark()) Color(0xFF3A3A3C) else Color(0xFFD1D1D6)

    @Composable
    @ReadOnlyComposable
    fun header() = if (isDark()) Color(0xFF8D8D93) else Color(0xFF6D6D72)

    @Composable
    @ReadOnlyComposable
    // Kit iOS 27
    fun tint() = if (isDark()) Color(0xFF0091FF) else Color(0xFF0088FF)

    /** systemRed – Löschen, destruktive Aktionen (Kit iOS 27). */
    @Composable
    @ReadOnlyComposable
    fun destructive() = if (isDark()) Color(0xFFFF4245) else Color(0xFFFF383C)

    /** iOS-Systemfarben aus dem Kit 27 (A.2, hell/dunkel), z. B. für Symbolkacheln (9af8e6e9). */
    enum class SystemColor(val light: Long, val dark: Long) {
        RED(0xFFFF383C, 0xFFFF4245),
        ORANGE(0xFFFF8D28, 0xFFFF9230),
        YELLOW(0xFFFFCC00, 0xFFFFD600),
        GREEN(0xFF34C759, 0xFF30D158),
        MINT(0xFF00C8B3, 0xFF00DAC3),
        TEAL(0xFF00C3D0, 0xFF00D2E0),
        CYAN(0xFF00C0E8, 0xFF3CD3FE),
        BLUE(0xFF0088FF, 0xFF0091FF),
        INDIGO(0xFF6155F5, 0xFF6D7CFF),
        PURPLE(0xFFCB30E0, 0xFFDB34F2),
        PINK(0xFFFF2D55, 0xFFFF375F),
        GRAY(0xFF8E8E93, 0xFF8E8E93),
    }

    @Composable
    @ReadOnlyComposable
    fun systemColor(color: SystemColor) = Color(if (isDark()) color.dark else color.light)

    /** iOS-Schalter: grün an, hellgrau aus, weißer Knopf, ohne Rand und Symbol. */
    @Composable
    fun switchColors(): SwitchColors {
        val green = if (isDark()) Color(0xFF30D158) else Color(0xFF34C759)
        val off = if (isDark()) Color(0xFF39393D) else Color(0xFFE9E9EA)
        return SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = green,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = off,
            uncheckedBorderColor = Color.Transparent,
        )
    }
}
