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

package app.lawnchair.wallpaper

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import li.material.LiEcke
import li.material.LiGlas
import li.material.LiMaterial
import li.material.LiMaterialRegel

/**
 * LiLaunch: Hintergrund einer Fläche aus [stufe] (Menü, Blatt, Kachel) mit gerundeten Ecken –
 * Ausschnitt der vorab unscharfen Fassung ([BackdropPainter]) plus die Schichten des Rezepts, ohne
 * Systemunschärfe oder ohne Fassung die deckende Ersatzfläche (4f88a970). [host] ist die View,
 * deren Hintergrund dies ist. [onlyTop]: Blätter, die unten am Rand anliegen. Mit [glas] ist die
 * Fläche Liquid Glass wie iOS 27 (5bcd0bf6): Linse, Füllung des Glases statt der Schichten von
 * [stufe], Innenglanz, Lichtkante und Randlinie – [stufe] bleibt für Sättigung und Ersatzfläche.
 * [capsule]: Rundung immer halbe Höhe (Kapsel-Knöpfe, auch bei großer Schrift). [fallback]: Farbe
 * ohne Fassung oder Unschärfe statt der deckenden Ersatzfläche, 0 = Ersatzfläche. [glassTint]: Tönung
 * über dem Glas statt Füllung/Schichten (Clear-Glas mit Abdunklung, z. B. Widget-Platte), 0 = keine.
 */
class MaterialPlateDrawable @JvmOverloads constructor(
    private val host: View,
    private val stufe: LiMaterial,
    private val cornerPx: Float,
    private val onlyTop: Boolean = false,
    private val glas: LiGlas? = null,
    private val capsule: Boolean = false,
    private val fallback: Int = 0,
    private val glassTint: Int = 0,
) : Drawable() {

    private val backdrop = BackdropPainter().also { it.watch(host) }
    private val path = Path()
    private val rect = RectF()
    private val layers = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    // Rundung der Fläche: fest oder bei [capsule] halbe Höhe
    private var corner = cornerPx

    override fun onBoundsChange(bounds: Rect) {
        rect.set(bounds)
        path.reset()
        corner = if (capsule) rect.height() / 2f else cornerPx
        val c = corner
        val bottom = if (onlyTop) 0f else c
        if (onlyTop || capsule) {
            path.addRoundRect(rect, floatArrayOf(c, c, c, c, bottom, bottom, bottom, bottom), Path.Direction.CW)
        } else {
            // Figma-Eckenglättung 60 % wie im Kit 27 (5bcd0bf6); Umriss/Beschnitt bleibt der Kreisbogen,
            // die geglättete Fläche liegt ganz darin
            LiEcke.rechteck(path, rect, c)
        }
    }

    override fun draw(canvas: Canvas) {
        val context = host.context
        val rezept = stufe.rezept(context)
        val paint = if (LiMaterialRegel.unschaerfeMoeglich(context)) {
            backdrop.paint(
                host, -host.scrollX.toFloat(), -host.scrollY.toFloat(), 1f, rezept.saettigung, rezept.helligkeit,
                glas, rect, corner, canvas,
            )
        } else {
            null
        }
        if (paint == null) {
            fill.color = if (fallback != 0) fallback else stufe.ersatz(context)
            canvas.drawPath(path, fill)
            drawGlassEdges(canvas)
            return
        }
        canvas.drawPath(path, paint)
        if (glassTint != 0) {
            fill.color = glassTint
            canvas.drawPath(path, fill)
            drawGlassEdges(canvas)
            return
        }
        val glassLayers = if (glas != null && LiGlas.moeglich() && canvas.isHardwareAccelerated) {
            glas.schichten(LiMaterial.istDunkel(context))
        } else {
            null
        }
        (glassLayers ?: rezept).zeichnen(canvas, path, layers)
        drawGlassEdges(canvas)
    }

    /** Innenglanz, Lichtkante und Randlinie des Glases, auch über der Ersatzfläche. */
    private fun drawGlassEdges(canvas: Canvas) {
        val glas = glas ?: return
        backdrop.glasKante(canvas, host, glas, rect, corner, 1f)?.let { canvas.drawPath(path, it) }
        backdrop.glasRand(host, glas, 1f)?.let { canvas.drawPath(path, it) }
    }

    override fun getOutline(outline: Outline) {
        outline.setPath(path)
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
