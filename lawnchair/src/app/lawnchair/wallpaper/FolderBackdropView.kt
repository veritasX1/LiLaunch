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
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.roundToInt
import li.material.LiMaterial

/**
 * LiLaunch: Ebene unter Startseite und Dock mit der unscharfen Fassung des Hintergrundbilds
 * ([LiWallpaper]). Liegt deckungsgleich über dem echten Hintergrundbild (das bei LiLaunch mittig
 * stillsteht) und wird mit dem Ordner-Fortschritt eingeblendet – keine Fenster-Unschärfe nötig.
 */
class FolderBackdropView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    private var bitmap: Bitmap? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val src = Rect()
    private val dst = RectF()
    private val location = IntArray(2)
    private var rezept: LiMaterial.Rezept? = null
    private var paintDim = 1f
    private val layers = Paint(Paint.ANTI_ALIAS_FLAG)
    private val full = Path()

    // Schnappschuss der Startseite (Symbole, Widgets, Dock – ohne Tapete), einmal beim Öffnen eines
    // Ordners verkleinert und weichgezeichnet (8d0f6020): ersetzt die RenderEffect-Unschärfe, die die GPU
    // in jedem Bild der Animation neu rechnete (21 ms GPU je Bild, Olaf: Ruckeln beim Öffnen/Schließen)
    private var home: Bitmap? = null
    private val homePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (HOME_ALPHA * 255).roundToInt() }
    private val homeSrc = Rect()
    private val homeDst = RectF()
    private val windowLocation = IntArray(2)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        full.reset()
        full.addRect(0f, 0f, w.toFloat(), h.toFloat(), Path.Direction.CW)
    }

    init {
        visibility = GONE
        alpha = 0f
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /**
     * Holt die unscharfe Fassung für den nächsten Ordner; false = Rückfall (keine Fassung).
     * Mit [enabled] false (Messmodi) bleibt die Ebene leer, ebenso wenn sich der Hintergrund beim
     * Blättern bewegt (dann läge sie nicht mehr deckungsgleich, siehe [LiWallpaper.refresh]).
     */
    @JvmOverloads
    fun prepare(enabled: Boolean, menu: Boolean = false): Boolean {
        // Schnellaktionen: eigene, schwächere Fassung plus Schichten (Apples Vorlage, 54abdfce ③)
        val next = when {
            !enabled -> null
            menu -> LiWallpaper.menuBlurred() ?: LiWallpaper.currentBlurred()
            // Ordner: Glas-Fassung (Frost 16) statt σ 50 – am iPhone bleiben Farben und Streifen weich
            // erkennbar, σ 50 mischte Gold/Blau zu Grau-Violett (Michelle 21.10., iOS 26.5); die
            // Ordnerplatte liegt auf derselben Fassung und setzt sie nahtlos fort
            else -> LiWallpaper.glassBitmap(li.material.LiGlas.REGULAR.frostDp) ?: LiWallpaper.currentBlurred()
        }
        rezept = if (menu && next != null) LiMaterial.Hintergrund.schnellaktionen(context) else null
        bitmap = next
        // Auch bei gleichem Bild: der Zoom des Systems kann sich seit dem letzten Ordner geändert haben
        invalidate()
        return next != null
    }

    /**
     * Fotografiert den Fensterinhalt (die Startseite ohne Tapete) per PixelCopy, verkleinert ihn auf 1/8 und
     * zeichnet ihn weich. [onReady] meldet auf dem Hauptthread, ob der Schnappschuss bereitsteht.
     */
    fun captureHome(window: android.view.Window, onReady: java.util.function.Consumer<Boolean>) {
        val root = window.decorView
        val w = root.width
        val h = root.height
        if (w <= 0 || h <= 0) {
            onReady.accept(false)
            return
        }
        val voll = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val density = resources.displayMetrics.density
        android.view.PixelCopy.request(window, voll, { result ->
            if (result != android.view.PixelCopy.SUCCESS) {
                voll.recycle()
                onReady.accept(false)
                return@request
            }
            com.android.launcher3.util.Executors.UI_HELPER_EXECUTOR.execute {
                val klein = Bitmap.createScaledBitmap(voll, maxOf(1, w / HOME_SCALE), maxOf(1, h / HOME_SCALE), true)
                    .copy(Bitmap.Config.ARGB_8888, true)
                voll.recycle()
                LiWallpaper.blurSmall(klein, density, HOME_SIGMA_DP, HOME_SCALE)
                post {
                    home = klein
                    LiWallpaper.ordnerKomposit = komposit(klein)
                    invalidate()
                    onReady.accept(true)
                }
            }
        }, handler ?: android.os.Handler(android.os.Looper.getMainLooper()))
    }

    /** Schnappschuss verwerfen (Ordner ganz geschlossen). */
    fun releaseHome() {
        home = null
        LiWallpaper.ordnerKomposit = null
        invalidate()
    }

    /**
     * Glas-Fassung (Lage der Tapete, vom System um die Mitte gezoomt) mit dem Schnappschuss (Fensterlage)
     * darüber – in Größe der Fassung, damit BackdropPainter sie wie eine Glas-Fassung abtastet.
     */
    private fun komposit(snapshot: Bitmap): Bitmap? {
        val grund = bitmap ?: return null
        val s = LiWallpaper.screen
        if (s.x == 0 || s.y == 0) return null
        val k = grund.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(k)
        // Bildschirm → Fassung: b = ((S − Mitte) / Zoom + Mitte) · (Fassung / Bildschirm)
        val zoom = LiWallpaper.wallpaperScale()
        val fx = k.width / s.x.toFloat()
        val fy = k.height / s.y.toFloat()
        val m = android.graphics.Matrix()
        m.setScale(HOME_SCALE / zoom * fx, HOME_SCALE / zoom * fy)
        m.postTranslate((s.x / 2f - s.x / 2f / zoom) * fx, (s.y / 2f - s.y / 2f / zoom) * fy)
        canvas.drawBitmap(snapshot, m, homePaint)
        return k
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
        // Das Bild füllt den ganzen Bildschirm (mit Leisten), vom System um die Mitte vergrößert;
        // die Ebene beginnt evtl. versetzt
        val metrics = resources.displayMetrics
        val screenW = maxOf(rootView.width, metrics.widthPixels).toFloat()
        val screenH = maxOf(rootView.height, metrics.heightPixels).toFloat()
        val scale = LiWallpaper.wallpaperScale()
        getLocationOnScreen(location)
        src.set(0, 0, bitmap.width, bitmap.height)
        val left = (screenW - screenW * scale) / 2f - location[0]
        val top = (screenH - screenH * scale) / 2f - location[1]
        dst.set(left, top, left + screenW * scale, top + screenH * scale)
        // Wie das echte Bild: SystemUI dunkelt Bilder mittlerer Helligkeit ab
        val dim = LiWallpaper.systemDimFactor
        if (dim != paintDim) {
            paintDim = dim
            val c = (255 * dim).roundToInt()
            paint.colorFilter = if (dim == 1f) null else LightingColorFilter(Color.rgb(c, c, c), 0)
        }
        canvas.drawBitmap(bitmap, src, dst, paint)
        home?.let { snapshot ->
            // Fensterinhalt deckungsgleich: der Schnappschuss beginnt an der Fensterecke
            getLocationInWindow(windowLocation)
            homeSrc.set(0, 0, snapshot.width, snapshot.height)
            val fw = (snapshot.width * HOME_SCALE).toFloat()
            val fh = (snapshot.height * HOME_SCALE).toFloat()
            homeDst.set(-windowLocation[0].toFloat(), -windowLocation[1].toFloat(), fw - windowLocation[0], fh - windowLocation[1])
            canvas.drawBitmap(snapshot, homeSrc, homeDst, homePaint)
        }
        rezept?.zeichnen(canvas, full, layers)
    }

    private companion object {
        const val HOME_SCALE = 8
        // Unschärfe und Deckkraft der Startseite hinter dem offenen Ordner (bisher RenderEffect + 70 %)
        const val HOME_SIGMA_DP = 14f
        const val HOME_ALPHA = 0.7f
    }
}
