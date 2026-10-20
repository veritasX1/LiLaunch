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

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.TypedValue
import android.view.View

/**
 * LiLaunch: Lupe der Pipette wie iOS 18 (Video Andrew Clare, Karte 8bfd5d7b) – ein Kreis an der
 * Fingerkuppe, leicht rechts oben, mit hellem Rand und Pixelraster (Richard am Standbild: ≈ 105 pt),
 * zeigt die Farbe darunter, solange man hält oder zieht. Übernommen wird beim Loslassen.
 */
class EyedropperLoupe(context: Context) : View(context) {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeWidth = dp(RING_DP)
    }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(0x40, 0, 0, 0)
        strokeWidth = dp(RING_DP) + 2 * dp(SHADOW_DP)
    }
    private val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
    }
    private val clip = android.graphics.Path()
    private var x = 0f
    private var y = 0f
    private var shown = false

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Zeigt die Lupe über dem Finger bei ([fingerX], [fingerY]) mit [color]. */
    fun show(fingerX: Float, fingerY: Float, color: Int) {
        x = fingerX + dp(OFFSET_X_DP)
        y = (fingerY - dp(OFFSET_Y_DP)).coerceAtLeast(dp(RADIUS_DP))
        fill.color = color
        // Raster in leicht abgesetzter Farbe, wie die vergrößerten Pixel bei iOS
        grid.color = if (Color.luminance(color) > 0.5f) Color.argb(0x26, 0, 0, 0) else Color.argb(0x26, 255, 255, 255)
        shown = true
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!shown) return
        val r = dp(RADIUS_DP)
        canvas.drawCircle(x, y, r, shadow)
        canvas.drawCircle(x, y, r, fill)
        clip.reset()
        clip.addCircle(x, y, r, android.graphics.Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        val cell = dp(GRID_DP)
        var gx = x - r + (r % cell)
        while (gx < x + r) {
            canvas.drawLine(gx, y - r, gx, y + r, grid)
            gx += cell
        }
        var gy = y - r + (r % cell)
        while (gy < y + r) {
            canvas.drawLine(x - r, gy, x + r, gy, grid)
            gy += cell
        }
        canvas.restore()
        canvas.drawCircle(x, y, r, ring)
    }

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private companion object {
        const val RADIUS_DP = 52f
        const val OFFSET_X_DP = 14f
        const val OFFSET_Y_DP = 20f
        const val GRID_DP = 8f
        const val RING_DP = 4f
        const val SHADOW_DP = 1.5f
    }
}
