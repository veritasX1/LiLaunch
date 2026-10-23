package app.lawnchair.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.view.View
import android.view.Window
import com.android.launcher3.util.Executors
import li.material.LiGlas
import li.material.LiMaterialRegel

/**
 * Grund des Glases beim Ziehen (5d5f5876, Olaf 23.10.: „wenn ich das uhren widget ziehe, ignoriert es anscheinend die
 * elemente darunter und kennt nur das hintergrundbild“). Beim Start wird der Fensterinhalt (Startseite und Dock ohne
 * Tapete) einmal per PixelCopy abfotografiert, die Stelle des gezogenen Elements freigestellt und über die
 * Glas-Fassung der Tapete gelegt – in Größe und Lage der Fassung wie [LiWallpaper.ordnerKomposit]. Die DragView
 * bietet das Ergebnis als [GlasGrund] an, so bricht ein gezogenes Widget oder ein gezogener Ordner auch Dock und
 * Symbole darunter. Der Inhalt bleibt der vom Ziehbeginn (iOS zeigt beim Ziehen ebenfalls keinen neuen Stand).
 */
object ZiehGlas {
    private val klar = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    private val zeichnen = Paint(Paint.FILTER_BITMAP_FLAG)

    /**
     * Nimmt den Grund für [besitzer] auf; [frei] ist die Fläche des gezogenen Elements in Fensterkoordinaten.
     * [fertig] kommt auf dem Hauptthread, sobald [quelle] für [besitzer] bereitsteht.
     */
    @JvmStatic
    fun aufnehmen(window: Window, besitzer: View, frei: RectF, fertig: Runnable) {
        if (!LiMaterialRegel.unschaerfeMoeglich(besitzer.context)) return
        val fassung = LiWallpaper.glassBitmap(LiGlas.ORDNER.frostDp) ?: return
        val root = window.decorView
        val w = root.width
        val h = root.height
        if (w <= 0 || h <= 0) return
        val voll = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val rand = 4 * besitzer.resources.displayMetrics.density
        try {
            // Das letzte gezeichnete Bild: die DragView ist darin noch nicht, das Element selbst noch sichtbar
            android.view.PixelCopy.request(window, voll, { result ->
                if (result != android.view.PixelCopy.SUCCESS) {
                    voll.recycle()
                    return@request
                }
                Executors.UI_HELPER_EXECUTOR.execute {
                    Canvas(voll).drawRect(frei.left - rand, frei.top - rand, frei.right + rand, frei.bottom + rand, klar)
                    val k = komposit(fassung, voll)
                    voll.recycle()
                    besitzer.post {
                        if (k != null && besitzer.isAttachedToWindow) {
                            owner = besitzer
                            quelle = k
                            fertig.run()
                        }
                    }
                }
            }, android.os.Handler(android.os.Looper.getMainLooper()))
        } catch (e: IllegalArgumentException) {
            voll.recycle() // Fenster ohne Oberfläche (z. B. gerade im Hintergrund)
        }
    }

    /** Die Quelle, solange [besitzer] sie aufgenommen hat, sonst null (Tapeten-Fassung). */
    @JvmStatic
    fun quelleFuer(besitzer: View): Bitmap? = if (owner === besitzer) quelle else null

    /** Ziehen vorbei: Quelle verwerfen. */
    @JvmStatic
    fun verwerfen(besitzer: View) {
        if (owner !== besitzer) return
        owner = null
        quelle = null
    }

    @Volatile private var owner: View? = null
    @Volatile private var quelle: Bitmap? = null

    /** Fassung (Tapetenlage, vom System um die Mitte gezoomt) mit dem Schnappschuss (Fensterlage) darüber. */
    private fun komposit(fassung: Bitmap, schnappschuss: Bitmap): Bitmap? {
        val s = LiWallpaper.screen
        if (s.x == 0 || s.y == 0) return null
        val k = fassung.copy(Bitmap.Config.ARGB_8888, true)
        // Bildschirm → Fassung: b = ((S − Mitte) / Zoom + Mitte) · (Fassung / Bildschirm), wie FolderBackdropView
        val zoom = LiWallpaper.wallpaperScale()
        val fx = k.width / s.x.toFloat()
        val fy = k.height / s.y.toFloat()
        val m = android.graphics.Matrix()
        m.setScale(fx / zoom, fy / zoom)
        m.postTranslate((s.x / 2f - s.x / 2f / zoom) * fx, (s.y / 2f - s.y / 2f / zoom) * fy)
        Canvas(k).drawBitmap(schnappschuss, m, zeichnen)
        return k
    }
}
