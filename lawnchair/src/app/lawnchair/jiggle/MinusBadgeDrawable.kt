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
import android.graphics.drawable.Drawable

/** LiLaunch: graues „–“-Abzeichen oben links an Symbolen im Wackelmodus, wie iOS 18. */
class MinusBadgeDrawable(fillColor: Int, minusColor: Int, private val minusThickness: Float) : Drawable() {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor }
    private val minusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = minusColor
        strokeWidth = minusThickness
        strokeCap = Paint.Cap.ROUND
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val radius = b.width() / 2f
        canvas.drawCircle(b.exactCenterX(), b.exactCenterY(), radius, fillPaint)
        val half = radius * 0.45f
        canvas.drawLine(b.exactCenterX() - half, b.exactCenterY(), b.exactCenterX() + half, b.exactCenterY(), minusPaint)
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        minusPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        minusPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
