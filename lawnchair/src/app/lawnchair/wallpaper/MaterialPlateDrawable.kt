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
import li.material.LiMaterial
import li.material.LiMaterialRegel

/**
 * LiLaunch: Hintergrund einer Fläche aus [stufe] (Menü, Blatt, Kachel) mit gerundeten Ecken –
 * Ausschnitt der vorab unscharfen Fassung ([BackdropPainter]) plus die Schichten des Rezepts, ohne
 * Systemunschärfe oder ohne Fassung die deckende Ersatzfläche (4f88a970). [host] ist die View,
 * deren Hintergrund dies ist. [onlyTop]: Blätter, die unten am Rand anliegen.
 */
class MaterialPlateDrawable @JvmOverloads constructor(
    private val host: View,
    private val stufe: LiMaterial,
    private val cornerPx: Float,
    private val onlyTop: Boolean = false,
) : Drawable() {

    private val backdrop = BackdropPainter().also { it.watch(host) }
    private val path = Path()
    private val rect = RectF()
    private val layers = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onBoundsChange(bounds: Rect) {
        rect.set(bounds)
        path.reset()
        val c = cornerPx
        val bottom = if (onlyTop) 0f else c
        path.addRoundRect(rect, floatArrayOf(c, c, c, c, bottom, bottom, bottom, bottom), Path.Direction.CW)
    }

    override fun draw(canvas: Canvas) {
        val context = host.context
        val rezept = stufe.rezept(context)
        val paint = if (LiMaterialRegel.unschaerfeMoeglich(context)) {
            backdrop.paint(
                host, -host.scrollX.toFloat(), -host.scrollY.toFloat(), 1f, rezept.saettigung, rezept.helligkeit,
            )
        } else {
            null
        }
        if (paint == null) {
            fill.color = stufe.ersatz(context)
            canvas.drawPath(path, fill)
            return
        }
        canvas.drawPath(path, paint)
        rezept.zeichnen(canvas, path, layers)
    }

    override fun getOutline(outline: Outline) {
        outline.setPath(path)
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
