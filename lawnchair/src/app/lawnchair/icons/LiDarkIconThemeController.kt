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

package app.lawnchair.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import com.android.launcher3.icons.BaseIconFactory
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.FastBitmapDrawable
import com.android.launcher3.icons.IconThemeController
import com.android.launcher3.icons.SourceHint
import com.android.launcher3.icons.ThemedBitmap
import java.io.ByteArrayOutputStream

/**
 * LiLaunch: „Dunkel“ wie iOS 18 – das farbige Zeichen der App (Vordergrundebene des adaptiven
 * Symbols) auf dunklem Grund. HIG „App icons › Appearances“: Fehlt eine dunkle Fassung, erzeugt das
 * System sie selbst und die Kernmerkmale bleiben erhalten. Deshalb (Michelle 0.2.59):
 * - Zeichen fehlt, füllt die ganze Fläche oder ist selbst dunkel → Originalsymbol abgedunkelt.
 * - Weißes/graues Zeichen auf farbigem Grund → das Zeichen nimmt die Grundfarbe an.
 */
class LiDarkIconThemeController : IconThemeController {

    // Neue Kennung, damit alte Fassungen aus dem Symbol-Cache nicht weiterverwendet werden
    override val themeID = "lilaunch-dark-2"

    override fun createThemedBitmap(
        icon: AdaptiveIconDrawable,
        info: BitmapInfo,
        factory: BaseIconFactory,
        sourceHint: SourceHint?,
    ): ThemedBitmap? {
        val dark = darkIcon(icon) ?: return null
        return DarkThemedBitmap(factory.createIconBitmap(dark, 1f, BaseIconFactory.MODE_WITH_SHADOW))
    }

    override fun decode(
        data: ByteArray,
        info: BitmapInfo,
        factory: BaseIconFactory,
        sourceHint: SourceHint,
    ): ThemedBitmap {
        val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size) ?: return ThemedBitmap.NOT_SUPPORTED
        return DarkThemedBitmap(bitmap)
    }

    override fun createThemedAdaptiveIcon(
        context: Context,
        originalIcon: AdaptiveIconDrawable,
        info: BitmapInfo?,
    ): AdaptiveIconDrawable? = darkIcon(originalIcon)

    private fun darkIcon(icon: AdaptiveIconDrawable): AdaptiveIconDrawable? {
        val foreground = icon.foreground?.let(::copy)
        val background = icon.background?.let(::copy)
        val glyph = foreground?.let(::measure)
        if (glyph == null || glyph.coverage < MIN_COVERAGE || glyph.coverage > MAX_COVERAGE || glyph.value < MIN_VALUE) {
            return dimmed(icon)
        }
        if (glyph.saturation < GREY_SATURATION) {
            val ground = background?.let(::measure)
            if (ground != null && ground.saturation >= COLORED_SATURATION) {
                // Weiß × Farbe = Farbe; Schattierungen im Zeichen bleiben
                foreground.colorFilter = PorterDuffColorFilter(glyphColor(ground.color), PorterDuff.Mode.MULTIPLY)
            }
        }
        return AdaptiveIconDrawable(ColorDrawable(DARK_BACKGROUND), foreground)
    }

    /** Rückfall: beide Ebenen des Originals abgedunkelt, damit Form und Farben erkennbar bleiben. */
    private fun dimmed(icon: AdaptiveIconDrawable): AdaptiveIconDrawable? {
        val filter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(DIM, DIM, DIM, 1f) })
        val background = icon.background?.let(::copy)?.apply { colorFilter = filter }
        val foreground = icon.foreground?.let(::copy)?.apply { colorFilter = filter }
        if (background == null && foreground == null) return null
        return AdaptiveIconDrawable(background ?: ColorDrawable(DARK_BACKGROUND), foreground)
    }

    private fun copy(drawable: Drawable): Drawable? = drawable.constantState?.newDrawable()?.mutate()

    private class Measure(val coverage: Float, val value: Float, val saturation: Float, val color: Int)

    /**
     * Misst eine Ebene im sichtbaren Bereich (innere 72 von 108 dp): Anteil deckender Pixel sowie
     * mittlere Helligkeit, Sättigung und Farbe der deckenden Pixel.
     */
    private fun measure(drawable: Drawable): Measure? {
        val bitmap = Bitmap.createBitmap(SAMPLE_PX, SAMPLE_PX, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, SAMPLE_PX, SAMPLE_PX)
        drawable.draw(Canvas(bitmap))
        val from = SAMPLE_PX / 6
        val to = SAMPLE_PX - from
        var total = 0
        var opaque = 0
        var r = 0L
        var g = 0L
        var b = 0L
        val hsv = FloatArray(3)
        var value = 0f
        var saturation = 0f
        for (y in from until to) for (x in from until to) {
            total++
            val pixel = bitmap.getPixel(x, y)
            if (Color.alpha(pixel) < OPAQUE_ALPHA) continue
            opaque++
            r += Color.red(pixel)
            g += Color.green(pixel)
            b += Color.blue(pixel)
            Color.colorToHSV(pixel, hsv)
            saturation += hsv[1]
            value += hsv[2]
        }
        bitmap.recycle()
        if (total == 0) return null
        if (opaque == 0) return Measure(0f, 0f, 0f, Color.TRANSPARENT)
        return Measure(
            coverage = opaque.toFloat() / total,
            value = value / opaque,
            saturation = saturation / opaque,
            color = Color.rgb((r / opaque).toInt(), (g / opaque).toInt(), (b / opaque).toInt()),
        )
    }

    /** Grundfarbe als Zeichenfarbe: kräftig und hell genug für den dunklen Grund. */
    private fun glyphColor(color: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[1] = hsv[1].coerceAtMost(MAX_GLYPH_SATURATION)
        hsv[2] = hsv[2].coerceAtLeast(MIN_GLYPH_VALUE)
        return Color.HSVToColor(hsv)
    }

    private class DarkThemedBitmap(private val bitmap: Bitmap) : ThemedBitmap {
        override fun newDrawable(info: BitmapInfo, context: Context): FastBitmapDrawable =
            FastBitmapDrawable(BitmapInfo.of(bitmap, info.color))

        override fun serialize(): ByteArray = ByteArrayOutputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            it.toByteArray()
        }
    }

    companion object {
        // iOS-Systemfarbe systemGray6 (dunkel)
        private const val DARK_BACKGROUND = 0xFF1C1C1E.toInt()
        private const val SAMPLE_PX = 54
        private const val OPAQUE_ALPHA = 0x80
        // Unter 3 % ist kein Zeichen da (Brave), über 80 % ist es die ganze Fläche (Galerie)
        private const val MIN_COVERAGE = 0.03f
        private const val MAX_COVERAGE = 0.80f
        // Dunkles Zeichen verschwände auf dem dunklen Grund
        private const val MIN_VALUE = 0.30f
        private const val GREY_SATURATION = 0.15f
        private const val COLORED_SATURATION = 0.30f
        private const val MAX_GLYPH_SATURATION = 0.85f
        private const val MIN_GLYPH_VALUE = 0.90f
        private const val DIM = 0.6f
    }
}
