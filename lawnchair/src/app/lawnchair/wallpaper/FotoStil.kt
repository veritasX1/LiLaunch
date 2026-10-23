package app.lawnchair.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import com.android.launcher3.R

/**
 * Fotostile für den Hintergrund wie im iPhone-Handbuch (iOS 27, „Hintergrundbild ändern“: „Nach links
 * oder rechts streichen, um verschiedene Fotostile auszuprobieren“) – Karte e80967a6. Die Farbe kommt
 * aus dem Bild ([farbe], Palette), wie Apple sie für Duoton und Farbwaschung vorschlägt.
 */
enum class FotoStil(val titel: Int) {
    NATUERLICH(R.string.lilaunch_wallpaper_style_natural),
    SCHWARZWEISS(R.string.lilaunch_wallpaper_style_mono),
    DUOTON(R.string.lilaunch_wallpaper_style_duotone),
    FARBWASCHUNG(R.string.lilaunch_wallpaper_style_wash),
    ;

    /** Das Bild in diesem Stil als neue Bitmap; [NATUERLICH] gibt [quelle] selbst zurück. */
    fun anwenden(quelle: Bitmap, farbe: Int): Bitmap {
        if (this == NATUERLICH) return quelle
        val out = Bitmap.createBitmap(quelle.width, quelle.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        when (this) {
            SCHWARZWEISS -> {
                // Grau mit etwas mehr Kontrast, wie Apples Schwarzweiß (nicht flach entsättigt)
                paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
                    setSaturation(0f)
                    postConcat(kontrast(1.15f))
                })
                canvas.drawBitmap(quelle, 0f, 0f, paint)
            }
            DUOTON -> {
                // Helligkeit zwischen einem tiefen und einem hellen Ton derselben Farbe
                val hsl = FloatArray(3).also { ColorUtils.colorToHSL(farbe, it) }
                val dunkel = ColorUtils.HSLToColor(floatArrayOf(hsl[0], hsl[1].coerceAtLeast(0.45f), 0.14f))
                val hell = ColorUtils.HSLToColor(floatArrayOf(hsl[0], (hsl[1] * 0.8f).coerceAtLeast(0.3f), 0.86f))
                paint.colorFilter = ColorMatrixColorFilter(duoton(dunkel, hell))
                canvas.drawBitmap(quelle, 0f, 0f, paint)
            }
            FARBWASCHUNG -> {
                // Hellgrau, darüber ein senkrechter Verlauf aus zwei benachbarten Farbtönen (multipliziert)
                paint.colorFilter = ColorMatrixColorFilter(duoton(Color.rgb(90, 90, 90), Color.WHITE))
                canvas.drawBitmap(quelle, 0f, 0f, paint)
                val hsl = FloatArray(3).also { ColorUtils.colorToHSL(farbe, it) }
                val oben = ColorUtils.HSLToColor(floatArrayOf(hsl[0], 0.55f, 0.72f))
                val unten = ColorUtils.HSLToColor(floatArrayOf((hsl[0] + 40f) % 360f, 0.55f, 0.6f))
                val verlauf = Paint().apply {
                    shader = LinearGradient(0f, 0f, 0f, out.height.toFloat(), oben, unten, Shader.TileMode.CLAMP)
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
                }
                canvas.drawRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), verlauf)
            }
            NATUERLICH -> Unit
        }
        return out
    }

    companion object {
        private fun kontrast(k: Float) = ColorMatrix(floatArrayOf(
            k, 0f, 0f, 0f, 128f * (1f - k),
            0f, k, 0f, 0f, 128f * (1f - k),
            0f, 0f, k, 0f, 128f * (1f - k),
            0f, 0f, 0f, 1f, 0f,
        ))

        /** Ausgabe = [dunkel] + Helligkeit × ([hell] − [dunkel]), Helligkeit nach Rec. 601. */
        private fun duoton(dunkel: Int, hell: Int): ColorMatrix {
            fun zeile(d: Int, h: Int): FloatArray {
                val spanne = (h - d) / 255f
                return floatArrayOf(0.299f * spanne, 0.587f * spanne, 0.114f * spanne, 0f, d.toFloat())
            }
            return ColorMatrix(
                zeile(Color.red(dunkel), Color.red(hell)) +
                    zeile(Color.green(dunkel), Color.green(hell)) +
                    zeile(Color.blue(dunkel), Color.blue(hell)) +
                    floatArrayOf(0f, 0f, 0f, 1f, 0f),
            )
        }
    }
}
