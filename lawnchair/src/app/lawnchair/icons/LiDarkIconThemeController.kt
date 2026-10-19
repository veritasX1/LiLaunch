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
import android.graphics.drawable.BitmapDrawable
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
    override val themeID = "lilaunch-dark-3"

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
        // Die Originalebenen zeichnen statt sie zu kopieren – eine Kopie über constantState verliert
        // das Theme der App, dann fehlten Teile (Galerie: schwarzes Rechteck, Michelle 0.2.59/0.2.60)
        val foreground = icon.foreground?.let(::render) ?: return null
        val background = icon.background?.let(::render)
        val glyph = measure(foreground)
        if (glyph.coverage < MIN_COVERAGE || glyph.coverage > MAX_COVERAGE || glyph.value < MIN_VALUE) {
            return dimmed(foreground, background)
        }
        val layer = BitmapDrawable(null, foreground)
        if (glyph.saturation < GREY_SATURATION) {
            val ground = background?.let(::measure)
            if (ground == null || ground.saturation < COLORED_SATURATION) {
                // Graues Zeichen auf grauem Grund: bleibt hell auf dunkel
            } else if (glyph.coverage <= MAX_RECOLOR_COVERAGE) {
                // Weiß × Farbe = Farbe; Schattierungen im Zeichen bleiben
                layer.colorFilter = PorterDuffColorFilter(glyphColor(ground.color), PorterDuff.Mode.MULTIPLY)
            } else {
                // Große weiße Fläche wäre umgefärbt nicht mehr erkennbar
                return dimmed(foreground, background)
            }
        }
        return AdaptiveIconDrawable(ColorDrawable(DARK_BACKGROUND), layer)
    }

    /** Rückfall: beide Ebenen des Originals abgedunkelt, damit Form und Farben erkennbar bleiben. */
    private fun dimmed(foreground: Bitmap, background: Bitmap?): AdaptiveIconDrawable {
        val filter = ColorMatrixColorFilter(ColorMatrix().apply { setScale(DIM, DIM, DIM, 1f) })
        val back = background?.let { BitmapDrawable(null, it).apply { colorFilter = filter } } ?: ColorDrawable(DARK_BACKGROUND)
        return AdaptiveIconDrawable(back, BitmapDrawable(null, foreground).apply { colorFilter = filter })
    }

    /** Zeichnet eine Ebene in voller Ebenengröße, ohne ihre Grenzen dauerhaft zu ändern. */
    private fun render(layer: Drawable): Bitmap {
        val bitmap = Bitmap.createBitmap(LAYER_PX, LAYER_PX, Bitmap.Config.ARGB_8888)
        val old = layer.copyBounds()
        layer.setBounds(0, 0, LAYER_PX, LAYER_PX)
        layer.draw(Canvas(bitmap))
        layer.bounds = old
        return bitmap
    }

    private class Measure(val coverage: Float, val value: Float, val saturation: Float, val color: Int)

    /**
     * Misst eine Ebene im sichtbaren Bereich (innere 72 von 108 dp): Anteil deckender Pixel sowie
     * mittlere Helligkeit, Sättigung und Farbe der deckenden Pixel.
     */
    private fun measure(bitmap: Bitmap): Measure {
        val from = LAYER_PX / 6
        val to = LAYER_PX - from
        var total = 0
        var opaque = 0
        var r = 0L
        var g = 0L
        var b = 0L
        val hsv = FloatArray(3)
        var value = 0f
        var saturation = 0f
        for (y in from until to step SAMPLE_STEP) for (x in from until to step SAMPLE_STEP) {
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
        // Ebene in 108 dp bei 3× gezeichnet, gemessen wird jedes 6. Pixel
        private const val LAYER_PX = 324
        private const val SAMPLE_STEP = 6
        private const val OPAQUE_ALPHA = 0x80
        // Unter 3 % ist kein Zeichen da (Brave), über 80 % ist es die ganze Fläche (Galerie)
        private const val MIN_COVERAGE = 0.03f
        private const val MAX_COVERAGE = 0.80f
        // Dunkles Zeichen verschwände auf dem dunklen Grund
        private const val MIN_VALUE = 0.30f
        private const val GREY_SATURATION = 0.15f
        private const val COLORED_SATURATION = 0.30f
        private const val MAX_RECOLOR_COVERAGE = 0.50f
        private const val MAX_GLYPH_SATURATION = 0.85f
        private const val MIN_GLYPH_VALUE = 0.90f
        private const val DIM = 0.6f
    }
}
