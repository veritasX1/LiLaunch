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

package app.lawnchair.jiggle

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.HapticFeedbackConstants
import app.lawnchair.LawnchairLauncher
import com.android.launcher3.CellLayout
import com.android.launcher3.celllayout.CellLayoutLayoutParams
import com.android.launcher3.widget.LauncherAppWidgetHostView
import com.android.launcher3.widget.LauncherAppWidgetProviderInfo
import com.android.launcher3.widget.util.WidgetSizes

/**
 * LiLaunch (Karte 82c8a286): Widget-Größe im Wackelmodus wie iOS 18 – weißer Bogen an der rechten
 * unteren Ecke, daran ziehen. Es gibt nur Apples Größen (klein 2 × 2, mittel 4 × 2, groß 4 × 4,
 * Richard 20.10. „klein = 4 Plätze, mittel = 8, groß = 16“), und nur die, die das Widget erlaubt.
 * Beim Loslassen rastet das Widget auf die nächstliegende Größe ein; andere Symbole weichen aus
 * (derselbe Weg wie Lawnchairs Größenrahmen: CellLayout.createAreaForResize mit Übernehmen).
 */
object WidgetResize {

    private val SIZES = listOf(2 to 2, 4 to 2, 4 to 4)

    /** Erlaubte Apple-Größen für dieses Widget auf dieser Seite. */
    fun candidates(view: LauncherAppWidgetHostView, layout: CellLayout): List<Pair<Int, Int>> {
        val info = view.appWidgetInfo as? LauncherAppWidgetProviderInfo ?: return emptyList()
        return SIZES.filter { (x, y) ->
            x <= layout.countX && y <= layout.countY &&
                x >= info.minSpanX && y >= info.minSpanY &&
                (info.maxSpanX <= 0 || x <= info.maxSpanX) && (info.maxSpanY <= 0 || y <= info.maxSpanY)
        }
    }

    /** Größe, deren Fläche der gezogenen am nächsten liegt ([widthPx]/[heightPx] = Wunschmaß). */
    fun nearest(layout: CellLayout, options: List<Pair<Int, Int>>, widthPx: Float, heightPx: Float): Pair<Int, Int>? =
        options.minByOrNull { (x, y) ->
            val w = x * layout.cellWidth
            val h = y * layout.cellHeight
            (w - widthPx) * (w - widthPx) + (h - heightPx) * (h - heightPx)
        }

    /** Setzt die neue Größe; false, wenn auf der Seite kein Platz ist (dann bleibt alles). */
    fun apply(launcher: LawnchairLauncher, view: LauncherAppWidgetHostView, layout: CellLayout, spanX: Int, spanY: Int): Boolean {
        val lp = view.layoutParams as? CellLayoutLayoutParams ?: return false
        if (lp.cellHSpan == spanX && lp.cellVSpan == spanY) return true
        val oldX = lp.cellHSpan
        val oldY = lp.cellVSpan
        // Wächst das Widget über den rechten/unteren Rand, nach links/oben ausweichen
        val cellX = lp.cellX.coerceAtMost(layout.countX - spanX).coerceAtLeast(0)
        val cellY = lp.cellY.coerceAtMost(layout.countY - spanY).coerceAtLeast(0)
        lp.setTmpCellX(cellX)
        lp.setTmpCellY(cellY)
        lp.cellHSpan = spanX
        lp.cellVSpan = spanY
        // Wie AppWidgetResizeFrame: gezogen wird der rechte/untere Rand → +1, auch beim Verkleinern
        // (mit 0 fand die Neuordnung beim Verkleinern keine Lösung, Michelle 0.2.85)
        val direction = intArrayOf(if (spanX != oldX) 1 else 0, if (spanY != oldY) 1 else 0)
        if (!layout.createAreaForResize(cellX, cellY, spanX, spanY, view, direction, true)) {
            lp.cellHSpan = oldX
            lp.cellVSpan = oldY
            lp.setTmpCellX(lp.cellX)
            lp.setTmpCellY(lp.cellY)
            view.requestLayout()
            return false
        }
        WidgetSizes.updateWidgetSizeRanges(view, launcher, spanX, spanY)
        view.requestLayout()
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        return true
    }

    /** Der weiße Bogen an der rechten unteren Ecke. */
    class ArcDrawable(color: Int, private val strokePx: Float) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            strokeCap = Paint.Cap.ROUND
            setShadowLayer(strokePx, 0f, strokePx / 3, 0x40000000)
        }
        private val oval = RectF()

        override fun draw(canvas: Canvas) {
            val b = bounds
            // Viertelkreis entlang der abgerundeten Ecke (Mittelpunkt innen)
            oval.set(b.left.toFloat() - b.width(), b.top.toFloat() - b.height(), b.right - strokePx, b.bottom - strokePx)
            canvas.drawArc(oval, 10f, 70f, false, paint)
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
