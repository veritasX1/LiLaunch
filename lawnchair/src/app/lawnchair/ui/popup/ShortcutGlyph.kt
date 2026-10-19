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

package app.lawnchair.ui.popup

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * LiLaunch: Kürzel-Symbole fürs Menü auf ihren Kern bringen (Michelle 0.2.33: Brave liefert Bilder
 * mit blassem Kreis und kleinem Zeichen). Läuft im Hintergrund. Adaptive Symbole bleiben, wie sie
 * sind – die vergrößert CupertinoMenuView über die Vordergrund-Ebene.
 *
 * Ist der Rand des Bildes eine deckende, gleichfarbige Fläche (Proben auf einem Ring bei 85 % des
 * Radius), wird diese Farbe ausgestanzt; danach wird auf das verbleibende Zeichen zugeschnitten.
 * Ohne erkennbare Fläche nur auf den sichtbaren Inhalt.
 */
object ShortcutGlyph {

    private const val SIZE = 96
    private const val ALPHA_MIN = 16
    private const val SAME_COLOR = 16
    // Klein genug, dass ein weißes Zeichen auf blassgrauem Kreis stehen bleibt
    private const val KEY_COLOR = 20
    private const val MIN_AGREEING = 12
    private const val MARGIN = 0.08f
    private const val RING = 0.85f
    private const val SAMPLES = 16

    fun extract(drawable: Drawable, resources: Resources): Drawable {
        if (drawable is AdaptiveIconDrawable) return drawable
        val bitmap = drawable.toBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true)
        val pixels = IntArray(SIZE * SIZE)
        bitmap.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE)

        val content = bounds(pixels) ?: return drawable
        backgroundColor(pixels, content)?.let { bg ->
            for (i in pixels.indices) {
                if (Color.alpha(pixels[i]) >= ALPHA_MIN && distance(pixels[i], bg) < KEY_COLOR) {
                    pixels[i] = Color.TRANSPARENT
                }
            }
        }
        val glyph = bounds(pixels) ?: return drawable

        // Quadratisch um das Zeichen, mit etwas Rand
        val side = (max(glyph.width(), glyph.height()) * (1 + 2 * MARGIN)).toInt().coerceAtLeast(1)
        val left = glyph.centerX() - side / 2
        val top = glyph.centerY() - side / 2
        val out = createBitmap(side, side)
        for (y in 0 until side) {
            for (x in 0 until side) {
                val sx = left + x
                val sy = top + y
                if (sx in 0 until SIZE && sy in 0 until SIZE) out.setPixel(x, y, pixels[sy * SIZE + sx])
            }
        }
        return BitmapDrawable(resources, out)
    }

    private fun bounds(pixels: IntArray): Rect? {
        var l = SIZE
        var t = SIZE
        var r = -1
        var b = -1
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                if (Color.alpha(pixels[y * SIZE + x]) >= ALPHA_MIN) {
                    if (x < l) l = x
                    if (x > r) r = x
                    if (y < t) t = y
                    if (y > b) b = y
                }
            }
        }
        return if (r < 0) null else Rect(l, t, r + 1, b + 1)
    }

    /** Farbe der Fläche hinter dem Zeichen, oder null, wenn der Rand nicht einheitlich deckt. */
    private fun backgroundColor(pixels: IntArray, content: Rect): Int? {
        val cx = content.exactCenterX()
        val cy = content.exactCenterY()
        val radius = minOf(content.width(), content.height()) / 2f * RING
        val samples = (0 until SAMPLES).map { i ->
            val angle = 2 * Math.PI * i / SAMPLES
            val x = (cx + radius * cos(angle)).toInt().coerceIn(0, SIZE - 1)
            val y = (cy + radius * sin(angle)).toInt().coerceIn(0, SIZE - 1)
            pixels[y * SIZE + x]
        }
        // Mehrheit statt alle: Arme eines Zeichens („+“) dürfen den Ring kreuzen
        val opaque = samples.filter { Color.alpha(it) >= 200 }
        val best = opaque.maxByOrNull { s -> opaque.count { distance(it, s) < SAME_COLOR } } ?: return null
        return if (opaque.count { distance(it, best) < SAME_COLOR } >= MIN_AGREEING) best else null
    }

    private fun distance(a: Int, b: Int) = maxOf(
        abs(Color.red(a) - Color.red(b)),
        abs(Color.green(a) - Color.green(b)),
        abs(Color.blue(a) - Color.blue(b)),
    )
}
