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

package app.lawnchair.debug

import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import app.lawnchair.LawnchairLauncher
import app.lawnchair.wallpaper.GlasForm
import app.lawnchair.wallpaper.GlasVariante
import app.lawnchair.wallpaper.LiGlasFlaeche

/**
 * Nur zum Eichen (7c528076, DEBUG_FOLDER --ez musterseite true): alle Glas-Varianten nebeneinander über
 * der Tapete, je als Platte (Ecke 20 dp) und als Kapsel – Prüfung aller Elemente in einem Bild. Tippen
 * schließt die Seite. Mit --ez muster true tastet das Glas das Streifenmuster ab.
 */
object GlasMusterseite {
    private const val TAG_SEITE = "lilaunch_glas_musterseite"

    fun zeigen(launcher: LawnchairLauncher, an: Boolean) {
        val ebene = launcher.dragLayer
        ebene.findViewWithTag<View>(TAG_SEITE)?.let { ebene.removeView(it) }
        if (!an) return
        val dp = { v: Float -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, launcher.resources.displayMetrics) }
        val seite = FrameLayout(launcher).apply {
            tag = TAG_SEITE
            isClickable = true
            setOnClickListener { ebene.removeView(this) }
        }
        val liste = LinearLayout(launcher).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        for (variante in GlasVariante.values()) {
            val zeile = LinearLayout(launcher).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            // Menü ist fast deckend hell: dunkle Schrift wie im echten Menü
            val dunkel = variante == GlasVariante.MENUE && !li.material.LiMaterial.istDunkel(launcher)
            val platte = beschriftet(launcher, variante.name, dunkel)
            platte.background = LiGlasFlaeche(platte, variante, GlasForm.ecke(dp(20f)))
            zeile.addView(platte, LinearLayout.LayoutParams(dp(170f).toInt(), dp(64f).toInt()).apply {
                rightMargin = dp(16f).toInt()
            })
            val kapsel = beschriftet(launcher, "Kapsel", dunkel)
            kapsel.background = LiGlasFlaeche(kapsel, variante, GlasForm.kapsel())
            zeile.addView(kapsel, LinearLayout.LayoutParams(dp(120f).toInt(), dp(36f).toInt()))
            liste.addView(zeile, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(14f).toInt()
            })
        }
        seite.addView(liste, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        ebene.addView(seite, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun beschriftet(launcher: LawnchairLauncher, text: String, dunkel: Boolean) = TextView(launcher).apply {
        this.text = text
        setTextColor(if (dunkel) Color.BLACK else Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        if (!dunkel) setShadowLayer(4f, 0f, 1f, 0x80000000.toInt())
        gravity = Gravity.CENTER
    }
}
