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
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import androidx.annotation.RequiresApi
import app.lawnchair.ui.glassShadowOff
import com.android.launcher3.Launcher
import kotlin.math.roundToInt
import li.material.LiGlas
import li.material.LiMaterial

/**
 * LiLaunch: Pinsel für eine Fläche (Dock, Ordnerplatte), der den Ausschnitt der vorab unscharfen
 * Fassung ([LiWallpaper]) zeigt, der auf dem Bildschirm hinter ihr liegt – wie iOS 18, ohne jedes
 * Bild neu unscharf zu rechnen. Der Ausschnitt hängt an der Bildschirmlage, nicht an der Fläche:
 * Bewegt sie sich (Blättern, Ziehen, Wackeln) oder zoomt das System das Bild (Alle Apps,
 * App-Start), zeichnet [watch] sie neu.
 */
class BackdropPainter {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** Tönung über dem Ausschnitt (hell/dunkel), Farbe setzt der Aufrufer. */
    @JvmField
    val tint = Paint(Paint.ANTI_ALIAS_FLAG)

    // In Bewegung (Wischen, Federn, Parallaxe) rechnet die Linse vereinfacht: ohne Farbsaum und radiale
    // Mischung eine statt bis zu sechs Abtastungen je Pixel (1b292501, Michelle 22.10.: Glas ≈ 7 ms je Bild
    // beim Wischen). Danach zeichnet die Fläche einmal in voller Qualität nach.
    private var bewegtBis = 0L
    private var nachzeichnen: Runnable? = null

    private var shader: BitmapShader? = null
    private var shaderBitmap: Bitmap? = null
    private val local = Matrix()
    private val inverse = Matrix()
    private val drawn = Matrix()
    private val check = Matrix()
    private var drawnValid = false
    private var drawnScale = 1f
    private val point = IntArray(2)
    private var checkedHost: View? = null
    private var hostInLauncher = false

    // Vorschau in den Einstellungen (9af8e6e9 c): Wurzel des Vorschau-Launchers in Bildschirmgröße,
    // ihre Koordinaten gelten als Bildschirm (die Vorschau wird nur außen verkleinert)
    private var previewRoot: View? = null

    // Farbfilter aus Sättigung (LiMaterial-Rezept) und Abdunklung, nur bei Änderung neu
    private var lastLog: String? = null
    private var filterSaturation = 1f
    private var filterBrightness = 1f
    private var filterSystemDim = 1f
    private var filterDimmed = false
    private var filter: ColorFilter? = null

    // Liquid Glass (5bcd0bf6), Typ Any, weil LiGlas.Pinsel erst ab Android 13 geladen werden darf
    private var glasPinsel: Any? = null
    private var glasArt: LiGlas? = null

    /**
     * Pinsel mit dem Ausschnitt oder null (Rückfall auf die bisherige Farbe). Die Leinwand steht in
     * den Koordinaten von [host], um ([dx], [dy]) verschoben. [saturation] und [brightness] wie im
     * LiMaterial-Rezept.
     */
    @JvmOverloads
    fun paint(
        host: View,
        dx: Float,
        dy: Float,
        alpha: Float,
        saturation: Float = 1f,
        brightness: Float = 1f,
        glas: LiGlas? = null,
        glasFlaeche: RectF? = null,
        glasEcke: Float = 0f,
        glasCanvas: Canvas? = null,
        glasAufFlaeche: Boolean = false,
        // Radialer Frost nur, wo direkt die Tapete dahinter liegt: auf einem schon unscharfen Grund
        // (Mediathek) machte die schärfere Randfassung das Glas schärfer als den Grund (Olaf 22.10.)
        radialErlaubt: Boolean = true,
        // Eigene Quelle in Größe und Lage der Glas-Fassungen (offener Ordner: Tapete + Schnappschuss)
        quelle: Bitmap? = null,
    ): Paint? {
        // Unter Liquid Glass die leicht unscharfe Fassung, damit die Brechung sichtbar ist
        // RuntimeShader nur auf Hardware-Leinwand: drawToBitmap (Menü-Bild des Ordners) zeichnet in
        // Software und stürzte sonst ab (Michelle 0.2.128) – dann wie ohne Glas
        val useGlass = glas != null && glasFlaeche != null && LiGlas.moeglich() && glasCanvas?.isHardwareAccelerated == true
        // Kyants Glas (Olaf 23.10.): Unschärfe als vorab gerechnete Fassung, Sättigung im Farbfilter
        val kyant = if (useGlass && LiGlas.kyant) glas!!.kyantWerte(LiMaterial.istDunkel(host.context)) else null
        // Glas: Fassung nach Frost-Stufe des Kits; ist sie (noch) nicht da, z. B. kurz nach dem Start,
        // null = deckende Platte statt der weichen Material-Fassung (Michelle 0.2.152: ≈ 3 s Streifen)
        // [glasAufFlaeche]: Glas über einer Fläche, die selbst schon die unscharfe Fassung zeigt
        // (geöffneter Ordner über dem weichgezeichneten Home-Bildschirm) – Linse auf derselben Fassung
        val bitmap = if (useGlass && quelle != null) {
            quelle
        } else if (useGlass && glasAufFlaeche) {
            LiWallpaper.surfaceBitmap() ?: run {
                drawnValid = false
                return null
            }
        } else if (kyant != null) {
            // Auf einem schon unscharfen Grund (Mediathek) dessen Fassung: Glas nie schärfer als die Umgebung
            // (Olaf 0.2.248: „die app mediathek hat wieder mehr schärfe in den kacheln als im hintergrund“);
            // der Grund selbst ist nach iOS 27 nur leicht unscharf (LiWallpaper.IOS27_GRUND_SIGMA_DP)
            val frost = if (radialErlaubt) li.material.LiGlasKyant.frostSchluessel(kyant) else LiWallpaper.GRUND_FROST
            LiWallpaper.glassBitmap(frost) ?: run {
                drawnValid = false
                return null
            }
        } else if (useGlass) {
            LiWallpaper.glassBitmap(glas!!.frostDp) ?: run {
                drawnValid = false
                return null
            }
        } else {
            LiWallpaper.surfaceBitmap()
        }
        val screen = LiWallpaper.screen
        if (bitmap == null || screen.x == 0 || screen.y == 0 || (!inLauncher(host) && previewRoot == null)) {
            drawnValid = false
            return null
        }
        val shader = if (bitmap === shaderBitmap) {
            shader!!
        } else {
            BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                // Als Kind der Glas-Linse gilt FILTER_BITMAP_FLAG des Pinsels nicht (Jean-Marie B2):
                // ohne eigenen Filter würde die kleine Fassung blockig abgetastet
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) it.filterMode = BitmapShader.FILTER_MODE_LINEAR
                shader = it
                shaderBitmap = bitmap
                paint.shader = it
            }
        }
        toScreen(host, drawn)
        drawnValid = true
        if (!drawn.invert(inverse)) return null
        // Fassung → Bildschirm (vom System um die Mitte vergrößert) → host → Leinwand
        drawnScale = if (previewRoot != null) 1f else LiWallpaper.wallpaperScale()
        local.setScale(screen.x / bitmap.width.toFloat(), screen.y / bitmap.height.toFloat())
        local.postScale(drawnScale, drawnScale, screen.x / 2f, screen.y / 2f)
        local.postConcat(inverse)
        local.postTranslate(-dx, -dy)
        shader.setLocalMatrix(local)
        // Liquid Glass (5bcd0bf6): Linse tastet den Ausschnitt am Rand verschoben ab; zum Rand hin aus der
        // schärfsten Glas-Fassung (radialer Frost, be035c82), gleiche Größe und Lage wie [bitmap]
        paint.shader = if (useGlass && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val bewegt = android.os.SystemClock.uptimeMillis() < bewegtBis
            pinsel(glas!!).linse(
                host.context, shader, glasFlaeche!!, glasEcke,
                if (bewegt) null else scharfShader(bitmap, glasAufFlaeche || !radialErlaubt || quelle != null),
                bewegt,
            )
        } else {
            shader
        }
        if (LiWallpaper.debugBackdropLog) {
            val text = "${host.javaClass.simpleName}@${System.identityHashCode(host)} " +
                "${LiWallpaper.debugZoomState()} screen=${screen.x}x${screen.y} " +
                "bitmap=${bitmap.width}x${bitmap.height} drawn=$drawn d=($dx,$dy)"
            if (text != lastLog) {
                lastLog = text
                Log.d(LOG_TAG, text)
            }
        }
        paint.alpha = (alpha * 255).roundToInt().coerceIn(0, 255)
        // Messschalter --ef glassat: Sättigung unter dem Glas statt des Rezepts (Eichen gegen das iPhone)
        val glasSat = li.material.LiGlas.debugSaettigung
        paint.colorFilter = filter(
            if (useGlass && glasSat >= 0f) glasSat else kyant?.saettigung ?: saturation,
            if (kyant != null) 1f else brightness,
            WallpaperDimView.isDimmed(host.context),
        )
        return paint
    }

    private var scharfShader: BitmapShader? = null
    private var scharfBitmap: Bitmap? = null

    /** Schärfste Glas-Fassung mit derselben Lage wie der Ausschnitt, null wenn gleich oder nicht da. */
    private fun scharfShader(bitmap: Bitmap, aufFlaeche: Boolean): Shader? {
        if (aufFlaeche) return null
        val scharf = LiWallpaper.glassBitmap(LiWallpaper.GLASS_FROSTS[0]) ?: return null
        if (scharf === bitmap || scharf.width != bitmap.width || scharf.height != bitmap.height) return null
        val shader = scharfShader?.takeIf { scharfBitmap === scharf }
            ?: BitmapShader(scharf, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) it.filterMode = BitmapShader.FILTER_MODE_LINEAR
                scharfShader = it
                scharfBitmap = scharf
            }
        shader.setLocalMatrix(local)
        return shader
    }

    /**
     * Lichtkante des Glases über den Tönungsschichten, null ohne Glas (Android < 13, Messschalter).
     * Nur nach [paint] mit demselben [glas] aufrufen.
     */
    @JvmOverloads
    fun glasKante(canvas: Canvas, host: View, glas: LiGlas, flaeche: RectF, ecke: Float, alpha: Float, seitlich: Boolean = false): Paint? {
        if (!LiGlas.moeglich() || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        // RuntimeShader nur auf Hardware-Leinwand (Software: drawToBitmap, Michelle 0.2.128)
        if (!canvas.isHardwareAccelerated) return null
        return pinsel(glas).kante(host.context, flaeche, ecke, alpha, LiMaterial.istDunkel(host.context), seitlich)
    }

    /**
     * Berührung des Glases (Prüfliste 15): Lichtfleck unter dem Finger für die folgenden [glasKante]
     * dieser Stufe, Lage in Leinwandkoordinaten der Fläche, [staerke] 0–1 (0 = aus).
     */
    fun glasFinger(glas: LiGlas, x: Float, y: Float, staerke: Float) {
        if (!LiGlas.moeglich() || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        pinsel(glas).finger(x, y, staerke)
    }

    /** BURN-Band des Kits (Clear, Ordner) oben innen, nach [glasKante] zeichnen; null ohne Band oder Glas. */
    fun glasBurn(canvas: Canvas, host: View, glas: LiGlas, flaeche: RectF, ecke: Float, alpha: Float): Paint? {
        if (!LiGlas.moeglich() || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        if (!canvas.isHardwareAccelerated) return null
        return pinsel(glas).burn(host.context, flaeche, ecke, alpha, LiMaterial.istDunkel(host.context))
    }

    /** Randlinie des Glases (Kit: Spread 0,5), als Strich um den Umriss; null ohne Glas. */
    fun glasRand(host: View, glas: LiGlas, alpha: Float): Paint? {
        // Kyants Glas hat keine Randlinie
        if (LiGlas.kyant || !LiGlas.moeglich() || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return pinsel(glas).rand(host.context, alpha, LiMaterial.istDunkel(host.context))
    }

    /**
     * Randlinie und seitliche Randkanten des Kits (5bcd0bf6, Olaf 21.10. „echt nach HIG“) außen um
     * [pfad]; nur für Flächen, um die herum Platz ist (Dock). false ohne Glas.
     */
    fun glasRandZeichnen(canvas: Canvas, host: View, glas: LiGlas, pfad: Path, flaeche: RectF, alpha: Float): Boolean {
        if (LiGlas.kyant || !LiGlas.moeglich() || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        pinsel(glas).randZeichnen(canvas, host.context, pfad, flaeche, alpha, LiMaterial.istDunkel(host.context))
        return true
    }

    /** Schatten des Kits (y 8, Radius 48, 25 %/45 %) unter [pfad], vor der Fläche zeichnen. */
    fun glasSchattenZeichnen(canvas: Canvas, host: View, glas: LiGlas, pfad: Path, flaeche: RectF, ecke: Float, alpha: Float) {
        // Messschalter wie bei Hinweisbox/Popover: DEBUG_FOLDER --ez schatten false
        if (glassShadowOff || !LiGlas.moeglich() || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        pinsel(glas).schattenZeichnen(canvas, host.context, pfad, flaeche, ecke, alpha, LiMaterial.istDunkel(host.context))
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun pinsel(glas: LiGlas): LiGlas.Pinsel {
        val current = glasPinsel as LiGlas.Pinsel?
        if (current != null && glasArt == glas) return current
        return LiGlas.Pinsel(glas).also {
            glasPinsel = it
            glasArt = glas
        }
    }

    /**
     * Sättigung der Vorlage (hell bis 1,455), Helligkeit dunkler Stufen und abgedunkelter
     * Hintergrund (Sonnen-Knopf: Ausschnitt genauso dunkel wie die Ebene darunter) als ein Filter.
     */
    private fun filter(saturation: Float, brightness: Float, dimmed: Boolean): ColorFilter? {
        // Abdunklung durch SystemUI (LiWallpaper.systemDimFactor), sonst wäre der Ausschnitt heller als das Bild
        val systemDim = LiWallpaper.systemDimFactor
        if (saturation == 1f && brightness == 1f && systemDim == 1f) {
            return if (dimmed) WallpaperDimView.DIM_FILTER else null
        }
        if (filter == null || saturation != filterSaturation || brightness != filterBrightness ||
            systemDim != filterSystemDim || dimmed != filterDimmed
        ) {
            val matrix = ColorMatrix().apply { setSaturation(saturation) }
            val f = brightness * systemDim * if (dimmed) WallpaperDimView.DIM_FACTOR else 1f
            if (f != 1f) matrix.postConcat(ColorMatrix().apply { setScale(f, f, f, 1f) })
            filter = ColorMatrixColorFilter(matrix)
            filterSaturation = saturation
            filterBrightness = brightness
            filterSystemDim = systemDim
            filterDimmed = dimmed
        }
        return filter
    }

    /** Zeichnet [host] neu, sobald er auf dem Bildschirm woanders steht als beim letzten Zeichnen. */
    fun watch(host: View) {
        val listener = ViewTreeObserver.OnPreDrawListener {
            if (drawnValid) {
                toScreen(host, check)
                val scale = if (previewRoot != null) 1f else LiWallpaper.wallpaperScale()
                if (check != drawn || scale != drawnScale) {
                    bewegtBis = android.os.SystemClock.uptimeMillis() + BEWEGT_MS
                    val nach = nachzeichnen ?: Runnable { host.invalidate() }.also { nachzeichnen = it }
                    host.removeCallbacks(nach)
                    host.postDelayed(nach, BEWEGT_MS + 16)
                    // Nur einmal je Änderung: Ist die Fläche ausgeblendet (z. B. Dock beim offenen
                    // Ordner), zeichnet sie nicht – sonst würde jedes Bild erneut invalidiert
                    // (Michelle 0.2.20: 120 Bilder/s bei ruhig offenem Ordner)
                    drawn.set(check)
                    drawnScale = scale
                    host.invalidate()
                }
            }
            true
        }
        host.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                v.viewTreeObserver.addOnPreDrawListener(listener)
            }

            override fun onViewDetachedFromWindow(v: View) {
                v.viewTreeObserver.removeOnPreDrawListener(listener)
            }
        })
        if (host.isAttachedToWindow) host.viewTreeObserver.addOnPreDrawListener(listener)
    }

    /** Nur im Launcher-Fenster – in Vorschauen (z. B. Hintergrund-Auswahl) stimmt die Lage nicht. */
    private fun inLauncher(host: View): Boolean {
        if (host !== checkedHost) {
            checkedHost = host
            var context: Context? = host.context
            while (context is ContextWrapper && context !is Launcher) context = context.baseContext
            hostInLauncher = context is Launcher
            previewRoot = if (hostInLauncher) null else findPreviewRoot(host)
        }
        return hostInLauncher
    }

    /** Vorfahr in Bildschirmgröße (Wurzel der Launcher-Vorschau) oder null. */
    private fun findPreviewRoot(host: View): View? {
        val screen = LiWallpaper.screen
        var v: View? = host
        while (v != null) {
            if (v.width == screen.x && v.height == screen.y) return v
            v = v.parent as? View
        }
        return null
    }

    /** View-Koordinaten → Bildschirm, mit Verschiebung, Drehung und Größe aller Eltern. */
    private fun toScreen(view: View, out: Matrix) {
        out.reset()
        var v = view
        val stop = previewRoot
        while (true) {
            if (v === stop) return
            val m = v.matrix
            if (!m.isIdentity) out.postConcat(m)
            out.postTranslate(v.left.toFloat(), v.top.toFloat())
            val parent = v.parent as? View ?: break
            out.postTranslate(-parent.scrollX.toFloat(), -parent.scrollY.toFloat())
            v = parent
        }
        // Lage des Fensters (Wurzel-View) auf dem Bildschirm
        v.getLocationOnScreen(point)
        out.postTranslate((point[0] - v.left).toFloat(), (point[1] - v.top).toFloat())
    }

    private companion object {
        const val LOG_TAG = "LiLaunchBackdrop"
        const val BEWEGT_MS = 150L
    }
}
