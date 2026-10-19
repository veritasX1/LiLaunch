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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import app.lawnchair.preferences.PreferenceManager

/**
 * LiLaunch: Ebene unter Startseite und Dock mit der unscharfen Fassung des Hintergrundbilds
 * ([LiWallpaper]). Liegt deckungsgleich über dem echten Hintergrundbild (das bei LiLaunch mittig
 * stillsteht) und wird mit dem Ordner-Fortschritt eingeblendet – keine Fenster-Unschärfe nötig.
 */
class FolderBackdropView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    private var bitmap: Bitmap? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val src = Rect()
    private val dst = Rect()
    private val location = IntArray(2)

    init {
        visibility = GONE
        alpha = 0f
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /**
     * Holt die unscharfe Fassung für den nächsten Ordner; false = Rückfall (keine Fassung).
     * Mit [enabled] false (Messmodi) bleibt die Ebene leer, ebenso wenn sich der Hintergrund beim
     * Blättern bewegt (dann läge sie nicht mehr deckungsgleich).
     */
    fun prepare(enabled: Boolean): Boolean {
        val still = !PreferenceManager.getInstance(context).wallpaperScrolling.get()
        val next = if (enabled && still) LiWallpaper.blurredIfCurrent(context) else null
        if (next !== bitmap) {
            bitmap = next
            invalidate()
        }
        return next != null
    }

    /** 0 = unsichtbar, 1 = ganz eingeblendet. */
    fun setProgress(progress: Float) {
        val show = progress > 0f && bitmap != null
        if (alpha != progress) alpha = progress
        val vis = if (show) VISIBLE else GONE
        if (visibility != vis) visibility = vis
    }

    override fun hasOverlappingRendering() = false

    override fun onDraw(canvas: Canvas) {
        val bitmap = bitmap ?: return
        // Das Bild füllt den ganzen Bildschirm (mit Leisten); die Ebene beginnt evtl. versetzt
        val metrics = resources.displayMetrics
        val screenW = maxOf(rootView.width, metrics.widthPixels)
        val screenH = maxOf(rootView.height, metrics.heightPixels)
        getLocationOnScreen(location)
        src.set(0, 0, bitmap.width, bitmap.height)
        dst.set(-location[0], -location[1], screenW - location[0], screenH - location[1])
        canvas.drawBitmap(bitmap, src, dst, paint)
    }
}
