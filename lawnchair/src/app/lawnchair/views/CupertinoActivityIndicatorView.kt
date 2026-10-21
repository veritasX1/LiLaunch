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

package app.lawnchair.views

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.animation.LinearInterpolator

/**
 * LiLaunch (c9d8ee28): UIActivityIndicatorView (.medium) als View, für Stellen ohne Compose
 * (Vorschau des Home-Bildschirms) – gleiche Zeichnung wie CupertinoActivityIndicator: acht Speichen
 * 3 × 7, Ecke 1,5, auf 22 × 22, #8E8E93 (Apples iOS-18-Vorlage, Indeterminate Spinner - Small).
 * Eine Umdrehung pro Sekunde in acht Schritten: Annahme.
 */
class CupertinoActivityIndicatorView(context: Context) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GRAY }
    private val spoke = RectF()
    private var head = 0

    private val animator = ValueAnimator.ofInt(0, SPOKES).apply {
        duration = PERIOD_MS
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            val step = (it.animatedValue as Int) % SPOKES
            if (step != head) {
                head = step
                invalidate()
            }
        }
    }

    var color: Int
        get() = paint.color
        set(value) {
            paint.color = value
            invalidate()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = (SIZE_DP * resources.displayMetrics.density).toInt()
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val unit = minOf(width, height) / SIZE_DP
        val cx = width / 2f
        val cy = height / 2f
        val baseAlpha = Color.alpha(paint.color)
        val rgb = paint.color and 0x00FFFFFF
        spoke.set(cx - 1.5f * unit, cy - 11f * unit, cx + 1.5f * unit, cy - 4f * unit)
        for (i in 0 until SPOKES) {
            val behind = (head - i + SPOKES) % SPOKES
            val a = (baseAlpha * SPOKE_ALPHA[behind]).toInt()
            val save = canvas.save()
            canvas.rotate(i * 360f / SPOKES, cx, cy)
            paint.color = (a shl 24) or rgb
            canvas.drawRoundRect(spoke, 1.5f * unit, 1.5f * unit, paint)
            canvas.restoreToCount(save)
        }
        paint.color = (baseAlpha shl 24) or rgb
    }

    private companion object {
        const val SPOKES = 8
        const val SIZE_DP = 22f
        const val PERIOD_MS = 1000L
        const val GRAY = 0xFF8E8E93.toInt()
        val SPOKE_ALPHA = floatArrayOf(1f, 0.87f, 0.75f, 0.63f, 0.51f, 0.39f, 0.27f, 0.15f)
    }
}
