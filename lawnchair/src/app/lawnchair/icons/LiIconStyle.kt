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

package app.lawnchair.icons

import android.content.Context
import android.graphics.Color
import app.lawnchair.preferences.PreferenceManager
import com.android.launcher3.Utilities

/**
 * LiLaunch: Erscheinungsbild der Symbole aus Bearbeiten › Anpassen (iPhone-Handbuch iOS 18,
 * „Apps und Widgets auf dem Home-Bildschirm des iPhone anpassen“): Hell, Dunkel, Automatisch
 * (nachts dunkel, tagsüber hell) und Eingefärbt (Farbe und Sättigung per Schieberegler).
 *
 * Android-Symbole haben keine eigene dunkle Fassung. Dunkel und Eingefärbt zeichnen deshalb die
 * einfarbige Symbolebene auf dunklem Grund – eine Annäherung an iOS, nicht dasselbe.
 */
object LiIconStyle {
    const val LIGHT = "light"
    const val DARK = "dark"
    const val AUTO = "auto"
    const val TINTED = "tinted"

    /** Gewählter Stil, „Automatisch“ schon nach Hell/Dunkel aufgelöst. */
    fun effective(context: Context): String {
        val style = PreferenceManager.getInstance(context).lilaunchIconStyle.get()
        return when (style) {
            AUTO -> if (Utilities.isDarkTheme(context)) DARK else LIGHT
            DARK, TINTED -> style
            else -> LIGHT
        }
    }

    /**
     * Hintergrund- und Symbolfarbe der einfarbigen Symbole für [effective] Dunkel/Eingefärbt, sonst
     * null (dann gelten Lawnchairs Farben).
     */
    fun colors(context: Context): IntArray? {
        val prefs = PreferenceManager.getInstance(context)
        return when (effective(context)) {
            DARK -> intArrayOf(DARK_BACKGROUND, DARK_GLYPH)
            TINTED -> tintColors(prefs.lilaunchIconTintHue.get(), prefs.lilaunchIconTintSaturation.get())
            else -> null
        }
    }

    /** Eingefärbt: dunkler Grund in der Farbe, Symbol hell in derselben Farbe. */
    fun tintColors(hue: Float, saturation: Float): IntArray = intArrayOf(
        Color.HSVToColor(floatArrayOf(hue, saturation * TINT_BACKGROUND_SATURATION, TINT_BACKGROUND_VALUE)),
        Color.HSVToColor(floatArrayOf(hue, saturation, TINT_GLYPH_VALUE)),
    )

    // iOS-Systemfarben: Hintergrund wie systemGray6 dunkel, Symbol fast weiß
    private val DARK_BACKGROUND = Color.rgb(0x1C, 0x1C, 0x1E)
    private val DARK_GLYPH = Color.rgb(0xF2, 0xF2, 0xF7)
    private const val TINT_BACKGROUND_SATURATION = 0.55f
    private const val TINT_BACKGROUND_VALUE = 0.16f
    private const val TINT_GLYPH_VALUE = 0.98f
}
