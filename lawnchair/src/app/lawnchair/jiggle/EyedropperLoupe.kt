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
 * LiLaunch: Lupe der Pipette wie iOS 18 (Video Andrew Clare, Karte 8bfd5d7b) – ein Kreis über dem
 * Finger zeigt die Farbe darunter, solange man hält oder zieht. Übernommen wird beim Loslassen.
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
    private var x = 0f
    private var y = 0f
    private var shown = false

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Zeigt die Lupe über dem Finger bei ([fingerX], [fingerY]) mit [color]. */
    fun show(fingerX: Float, fingerY: Float, color: Int) {
        x = fingerX
        // Über dem Finger, am oberen Rand darunter
        val above = fingerY - dp(OFFSET_DP)
        y = if (above - dp(RADIUS_DP) < 0) fingerY + dp(OFFSET_DP) else above
        fill.color = color
        shown = true
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!shown) return
        val r = dp(RADIUS_DP)
        canvas.drawCircle(x, y, r, shadow)
        canvas.drawCircle(x, y, r, fill)
        canvas.drawCircle(x, y, r, ring)
    }

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private companion object {
        const val RADIUS_DP = 36f
        const val OFFSET_DP = 72f
        const val RING_DP = 4f
        const val SHADOW_DP = 1.5f
    }
}
