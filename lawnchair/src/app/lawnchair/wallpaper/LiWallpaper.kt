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

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Point
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.WindowManager
import androidx.annotation.WorkerThread
import app.lawnchair.preferences.PreferenceManager
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import li.material.LiMaterial

/**
 * LiLaunch: Hintergrundbild, das LiLaunch selbst setzt, mit einer einmal vorab gerechneten
 * unscharfen Fassung für den geöffneten Ordner (wie iOS 18 – überblenden statt jedes Bild neu
 * unscharf rechnen).
 *
 * Fremde Apps dürfen das Hintergrundbild ab Android 14 nicht lesen. Deshalb gibt es die unscharfe
 * Fassung nur für ein Bild, das in LiLaunch gewählt wurde. Sie liegt im App-Speicher ohne
 * Sicherung (noBackupFilesDir); der Dateiname enthält die Kennung des Hintergrundbilds. Setzt
 * jemand anderes ein Bild, stimmt die Kennung nicht mehr – die Datei wird gelöscht und der Ordner
 * fällt auf die abgedunkelte Fläche zurück.
 */
object LiWallpaper {

    private const val TAG = "LiWallpaper"
    private const val PREFIX = "lilaunch-wallpaper-blur-"
    private const val SUFFIX = ".png"

    // Verkleinerte, noch scharfe Quelle der Fassung: Damit lässt sich die Unschärfe neu rechnen,
    // ohne das Hintergrundbild zu lesen (das darf LiLaunch nicht)
    private const val SOURCE_PREFIX = "lilaunch-wallpaper-src-"

    // Quelle der Glas-Fassungen in halber Auflösung (5bcd0bf6, Olaf 21.10. „frosted glass, nicht liquid
    // glass“): Das Kit-Glas ist fast scharf (Frost Dock 3), die Achtel-Quelle wäre selbst schon zu weich
    private const val GLASS_SOURCE_PREFIX = "lilaunch-wallpaper-glas-"
    private const val GLASS_SCALE = 2

    // Die unscharfe Fassung wird so stark verkleinert; beim Zeichnen wird sie wieder aufgezogen
    private const val SCALE = 8

    // Unschärfe der Fassung in dp (Gauß-Sigma). Apples Vorlage nennt für die Materialien Radius 50
    // (54abdfce, 0.2.96, vorher 18). Ob Sketch-Radius = Sigma ist, ist nicht belegt – Michelle
    // vergleicht im Bild, dafür [debugSetSigma]
    private const val SURFACE_SIGMA_DP = 50f

    // „Weichzeichnen“ des Home-Bildschirms (41a7bbc1), unverändert
    private const val SOFTEN_SIGMA_DP = 18f

    @Volatile
    private var surfaceSigmaDp = SURFACE_SIGMA_DP

    // Fassungen unter Liquid Glass (5bcd0bf6) je Frost-Stufe des Kits (C.1, Figma-Effekt GLASS: Dock 3,
    // Small/Clear 6, Medium/Large 16). Figma-Unschärfe v entspricht CSS blur(v/2) → σ = Frost / 2.
    // Bis 0.2.153 σ 20 dp für alle – Milchglas wie iOS 18, die Linse verschob nur gleichförmige Fläche
    // (Michelle 0.2.152: 24 statt 124 Stufen Restkontrast, Olaf „frosted glass, nicht liquid glass“)
    val GLASS_FROSTS = floatArrayOf(3f, 6f, 16f)
    private const val GLASS_SIGMA_DP = 1f
    private const val GLASS_SIGMA_GROSS_DP = 6f

    // iOS 27 (LiGlas.kyant, Olaf 23.10.: „der frost ist kaum noch vorhanden … nicht ganz weg aber minimal“): große
    // Flächen (Mediathek-Grund, offener Ordner, Heute, Suche, Widget-Galerie) nur leicht unscharf. Platzhalter,
    // bis Michelle den Mediathek-Grund am iPhone misst (σ ≈ 1–4 pt)
    private const val IOS27_GRUND_SIGMA_DP = 3f

    /**
     * Grund der Mediathek und des offenen Ordners (σ [GLASS_SIGMA_GROSS_DP]), kein Frost des Kits: eigene
     * Fassung, damit die Glasstufen nach Größe geeicht werden können, ohne den Grund zu ändern (Michelle 23.10.)
     */
    const val GRUND_FROST = 32f

    /**
     * Fassungen für Kyants Glas (LiGlas.kyant, Olaf 23.10.): Schlüssel 100 + blur in dp, Unschärfe nach iOS 27
     * (Michelle 23.10.: σ 1,25 pt klein/Dock, σ 2 pt groß), nach dem Glas-Regler (9a3df121), siehe
     * LiGlasKyant.frostSchluessel und LiGlas.kyantWerte.
     */
    private fun kyantFrosts(): FloatArray = listOf(
        li.material.LiGlasKyant.IOS27_KLEIN,
        li.material.LiGlasKyant.IOS27_GROSS,
    ).map { li.material.LiGlasKyant.frostSchluessel(li.material.LiGlasKyant.nachRegler(it)) }.toFloatArray()

    /**
     * Glas-Regler „Klar … Getönt“ (9a3df121) setzen, 0 … 1 (0,5 = Kyant), und die Fassungen dazu neu rechnen.
     * Noch ohne Oberfläche (Michelle misst die Endwerte am iPhone); Messschalter DEBUG_FOLDER --ef glasregler.
     */
    @WorkerThread
    fun glasReglerSetzen(context: Context, wert: Float): Boolean {
        li.material.LiGlasKyant.regler = wert.coerceIn(0f, 1f)
        return debugRecompute(context)
    }

    // Messschalter (DEBUG_FOLDER --ef sigmadock / sigmaklein / sigmagross <dp>): σ je Glasstufe, ≤ 0 = Werk
    private val stufenSigmaDp = java.util.concurrent.ConcurrentHashMap<Float, Float>()

    // Messschalter (DEBUG_FOLDER --ef glassigma <dp>): ein σ für alle Stufen, 0 = Kit
    @Volatile
    private var glassSigmaOverrideDp = 0f

    // Glas-Fassungen je Frost, aus derselben Quelle, gehören immer zu [cached]
    @Volatile
    private var cachedGlass: Map<Float, Bitmap>? = null

    @Volatile
    private var glassSurface: Map<Float, Bitmap>? = null

    // Zweite Fassung für die Schnellaktionen (LiMaterial.Hintergrund, Vorlage Radius 15), aus
    // derselben Quelle, ≈ 160 KB; gehört immer zu [cached]
    @Volatile
    private var cachedMenu: Bitmap? = null

    @Volatile
    private var menuSurface: Bitmap? = null

    @Volatile
    private var cached: Pair<Int, Bitmap>? = null

    // Fassung für Dock und Ordnerplatten, nur wenn das Bild aktuell ist und stillsteht ([refresh])
    @Volatile
    private var surface: Bitmap? = null

    /** Bildschirmgröße, auf die das Bild zugeschnitten ist (Maßstab für die Ausschnitte). */
    @Volatile
    @JvmStatic
    var screen = Point()
        private set

    // Zoom, den der Launcher zuletzt ans System gesendet hat (0 = Startbildschirm, 1 = ganz heraus)
    @Volatile
    private var zoomOut = 0f

    // Größter Zoom des Systems (WallpaperController: Maßstab = lerp(1, max, 1 − zoomOut))
    private val maxScale: Float by lazy {
        val res = Resources.getSystem()
        val id = res.getIdentifier("config_wallpaperMaxScale", "dimen", "android")
        val value = if (id != 0) runCatching { res.getFloat(id) }.getOrNull() else null
        if (value != null && value >= 1f) value else 1.1f
    }

    /**
     * Faktor, mit dem SystemUI das Hintergrundbild abdunkelt: Bilder mittlerer Helligkeit (weder
     * „dunkle Schrift“ noch „dunkles Design“ in den WallpaperColors) um config_wallpaperDimAmount,
     * AOSP WallpaperService.Engine mShouldDimByDefault (Michelle 20.10.: × 0,95). Die Fassungen
     * übernehmen ihn, damit Ausschnitt und Bild gleich hell sind. Stand des letzten [refresh].
     */
    @Volatile
    @JvmStatic
    var systemDimFactor = 1f
        private set

    private val defaultDimAmount: Float by lazy {
        val res = Resources.getSystem()
        val id = res.getIdentifier("config_wallpaperDimAmount", "dimen", "android")
        val value = if (id != 0) runCatching { res.getFloat(id) }.getOrNull() else null
        value?.takeIf { it in 0f..1f } ?: 0.05f
    }

    @WorkerThread
    private fun computeSystemDimFactor(context: Context): Float {
        val colors = runCatching {
            WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
        }.getOrNull() ?: return 1f
        val hints = colors.colorHints
        val dims = (hints and (WallpaperColors.HINT_SUPPORTS_DARK_TEXT or WallpaperColors.HINT_SUPPORTS_DARK_THEME)) == 0
        return if (dims) 1f - defaultDimAmount else 1f
    }

    /** Vom DepthController bei jedem gesendeten setWallpaperZoomOut aufrufen. */
    @JvmStatic
    fun setWallpaperZoomOut(zoom: Float) {
        zoomOut = zoom.coerceIn(0f, 1f)
    }

    /**
     * Maßstab, mit dem das System das Hintergrundbild gerade um die Bildschirmmitte vergrößert
     * zeigt (Startbildschirm ≈ 1,10, Michelle 19.10.). Die Ausschnitte müssen ihn übernehmen.
     */
    @JvmStatic
    fun wallpaperScale(): Float = 1f + (maxScale - 1f) * (1f - zoomOut)

    /** Messschalter (nur Debug, DEBUG_FOLDER --ez backdroplog): Lage und Maßstab je Fläche loggen. */
    @Volatile
    @JvmStatic
    var debugBackdropLog = false

    /** Für [debugBackdropLog]: Zoom-Stand, wie LiLaunch ihn gerade annimmt. */
    @JvmStatic
    fun debugZoomState(): String = "zoomOut=$zoomOut maxScale=$maxScale scale=${wallpaperScale()} systemDim=$systemDimFactor"

    /** Messschalter (nur Debug): Dock und Ordnerplatten ohne Ausschnitt, wie bis 0.2.18. */
    @Volatile
    @JvmStatic
    var debugSurfacesOff = false

    /**
     * Die unscharfe Fassung für Dock, Ordnerplatten und den geöffneten Ordner – ohne Rückfrage beim
     * System, Stand des letzten [refresh]. null = Rückfall auf die abgedunkelte Fläche.
     */
    fun currentBlurred(): Bitmap? = surface

    /**
     * Steht das Bild beim Blättern still? Ab Werk ja (iOS); „Hintergrund beim Blättern bewegen“
     * gilt nicht, solange „Animationen entfernen“ an ist (Bewegung reduzieren, ad026645).
     */
    private fun isStill(context: Context): Boolean =
        !PreferenceManager.getInstance(context).wallpaperScrolling.get() ||
            !android.animation.ValueAnimator.areAnimatorsEnabled()

    /**
     * Vorschau für die Einstellungen (Dock, Raster, Symbole): die verkleinerte, scharfe Quelle des
     * in LiLaunch gesetzten Bilds, null bei fremdem Bild. LiLaunch liest das Hintergrundbild selbst
     * nie (keine Dateirechte, Kompass), deshalb gibt es sonst keine Vorschau.
     */
    @WorkerThread
    fun previewBitmap(context: Context): Bitmap? {
        val id = runCatching {
            WallpaperManager.getInstance(context).getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        }.getOrNull() ?: return null
        val file = File(context.noBackupFilesDir, "$SOURCE_PREFIX$id$SUFFIX")
        return if (file.exists()) BitmapFactory.decodeFile(file.path) else null
    }

    /** Fassung für die Schnellaktionen, null = keine Quelle (Bild vor 0.2.96 gesetzt) oder Rückfall. */
    fun menuBlurred(): Bitmap? = menuSurface

    /**
     * Karte bb4768b7: Wie iOS richtet sich die Farbe der Leisten nach dem Bild dahinter, nicht nach
     * dem ganzen Bild (Androids HINT_SUPPORTS_DARK_TEXT). Liefert (Statusleiste hell, Navigation
     * hell) aus der eigenen Fassung, oder null bei fremdem Bild bzw. beweglichem Hintergrund.
     */
    @WorkerThread
    fun barsAreLight(statusBarPx: Int, navBarPx: Int): Pair<Boolean, Boolean>? {
        val bitmap = surface ?: return null
        val screenH = screen.y.takeIf { it > 0 } ?: return null
        fun rows(fromPx: Int, toPx: Int) =
            (fromPx * bitmap.height / screenH).coerceIn(0, bitmap.height - 1) until
                (toPx * bitmap.height / screenH).coerceIn(1, bitmap.height)
        return isLight(bitmap, rows(0, statusBarPx.coerceAtLeast(1))) to
            isLight(bitmap, rows(screenH - navBarPx.coerceAtLeast(1), screenH))
    }

    private fun isLight(bitmap: Bitmap, rows: IntRange): Boolean {
        var sum = 0.0
        var count = 0
        val stepX = (bitmap.width / BAR_SAMPLES_X).coerceAtLeast(1)
        for (y in rows step ((rows.last - rows.first) / BAR_SAMPLES_Y).coerceAtLeast(1)) {
            for (x in 0 until bitmap.width step stepX) {
                val c = bitmap.getPixel(x, y)
                sum += 0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)
                count++
            }
        }
        return count > 0 && sum / count / 255.0 > BAR_LIGHT_THRESHOLD
    }

    private const val BAR_SAMPLES_X = 24
    private const val BAR_SAMPLES_Y = 4
    private const val BAR_LIGHT_THRESHOLD = 0.6

    /**
     * Quelle der Linse des offenen Ordners (58b4ac27): Glas-Fassung Frost 16 mit dem weichgezeichneten
     * Schnappschuss der Startseite darüber, wie FolderBackdropView sie zeigt – so bricht die Platte genau
     * den Frost um sie herum. null ohne Schnappschuss.
     */
    @Volatile
    @JvmStatic
    var ordnerKomposit: Bitmap? = null

    /**
     * Wie [currentBlurred], aber mit dem Messschalter für Dock und Ordnerplatten; mit Kyants Glas (iOS 27) die nur
     * leicht unscharfe Fassung der großen Flächen ([flaechenBitmap]).
     */
    fun surfaceBitmap(): Bitmap? = if (debugSurfacesOff) null else muster() ?: flaechenBitmap()

    /**
     * Grund großer Flächen (Heute, Widget-Galerie, Sheets): mit Kyants Glas (iOS 27) die Fassung [GRUND_FROST]
     * mit σ [IOS27_GRUND_SIGMA_DP], sonst die σ-50-Fassung. [currentBlurred] bleibt für Farbmessungen gleich.
     */
    fun flaechenBitmap(): Bitmap? =
        if (li.material.LiGlas.kyant) glassSurface?.get(GRUND_FROST) ?: surface else surface

    /** Fassungen neu rechnen (Glasweg umgeschaltet, DEBUG_FOLDER --ez kyant). */
    @WorkerThread
    fun glasNeuRechnen(context: Context): Boolean = debugRecompute(context)

    /**
     * Messschalter (nur Debug, DEBUG_FOLDER --ez muster true, e5f3627c): Glas und Ordner tasten statt des
     * Hintergrundbilds ein scharfes Streifenmuster ab – Gold (174,161,121) und Blau (50,57,150) wie auf
     * Michelles iPhone-Testbild, dazu weiße senkrechte Linien –, um Brechung und Glanz zu eichen, ohne
     * das Bild auf Olafs Handy zu wechseln. Gilt bis zum Ausschalten oder Neustart der App.
     */
    @Volatile
    @JvmStatic
    var debugMuster = false

    @Volatile
    private var musterBitmap: Bitmap? = null

    private fun muster(): Bitmap? {
        if (!debugMuster) return null
        val s = screen
        if (s.x == 0 || s.y == 0) return null
        musterBitmap?.let { if (it.width == s.x / GLASS_SCALE) return it }
        val w = s.x / GLASS_SCALE
        val h = s.y / GLASS_SCALE
        val density = Resources.getSystem().displayMetrics.density / GLASS_SCALE
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint()
        val band = MUSTER_BAND_DP * density
        var y = 0f
        var gold = true
        while (y < h) {
            paint.color = if (gold) Color.rgb(174, 161, 121) else Color.rgb(50, 57, 150)
            canvas.drawRect(0f, y, w.toFloat(), y + band, paint)
            y += band
            gold = !gold
        }
        paint.color = Color.WHITE
        val linie = (MUSTER_LINIE_DP * density).coerceAtLeast(1f)
        var x = 0f
        while (x < w) {
            canvas.drawRect(x, 0f, x + linie, h.toFloat(), paint)
            x += MUSTER_ABSTAND_DP * density
        }
        musterBitmap = bitmap
        return bitmap
    }

    private const val MUSTER_BAND_DP = 24f
    private const val MUSTER_ABSTAND_DP = 16f
    private const val MUSTER_LINIE_DP = 1f

    /**
     * Relative Leuchtdichte (0–1, WCAG) der Glas-Fassung [frost] unter [rect] (Koordinaten von [host]),
     * Stichprobe 8 × 4 Punkte; [hellste] = Höchstwert, sonst Mittel. −1 ohne Fassung. Rechnet den Zoom
     * des Systems um die Mitte und dessen Abdunklung ein. Leicht genug fürs Zeichnen (32 getPixel).
     */
    @JvmStatic
    fun luminanzUnter(host: android.view.View, rect: android.graphics.RectF, frost: Float, hellste: Boolean): Double {
        val bitmap = glassBitmap(frost) ?: return -1.0
        val s = screen
        if (s.x == 0 || s.y == 0 || rect.isEmpty) return -1.0
        val location = IntArray(2)
        host.getLocationOnScreen(location)
        val scale = wallpaperScale()
        var max = 0.0
        var sum = 0.0
        for (i in 0 until 8) {
            for (j in 0 until 4) {
                val sx = location[0] + rect.left + rect.width() * (i + 0.5f) / 8f
                val sy = location[1] + rect.top + rect.height() * (j + 0.5f) / 4f
                // Bildschirm → Fassung: Das System vergrößert das Bild um die Mitte
                val bx = ((sx - s.x / 2f) / scale + s.x / 2f) * bitmap.width / s.x
                val by = ((sy - s.y / 2f) / scale + s.y / 2f) * bitmap.height / s.y
                val l = luminanz(bitmap.getPixel(bx.toInt().coerceIn(0, bitmap.width - 1), by.toInt().coerceIn(0, bitmap.height - 1)))
                max = maxOf(max, l)
                sum += l
            }
        }
        return (if (hellste) max else sum / 32) * systemDimFactor
    }

    /** Relative Leuchtdichte nach WCAG einer Farbe. */
    @JvmStatic
    fun luminanz(c: Int): Double {
        fun kanal(v: Int): Double {
            val x = v / 255.0
            return if (x <= 0.04045) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * kanal((c shr 16) and 0xFF) + 0.7152 * kanal((c shr 8) and 0xFF) + 0.0722 * kanal(c and 0xFF)
    }

    /** Fassung unter Liquid Glass für die Frost-Stufe [frost] (Kit-Wert), null = keine (dann deckend). */
    fun glassBitmap(frost: Float): Bitmap? = if (debugSurfacesOff) null else muster() ?: glassSurface?.get(frost)

    /**
     * Glas-Fassungen aus der Quelle in halber Auflösung [half] oder – Bild vor 0.2.154 gesetzt, nur die
     * Achtel-Quelle [small] vorhanden – aus dieser (dann gröber; Bild einmal neu über LiLaunch setzen).
     */
    private fun glassFrom(half: Bitmap?, small: Bitmap?, density: Float): Map<Float, Bitmap>? {
        val (source, scale) = when {
            half != null -> half to GLASS_SCALE
            small != null -> small to SCALE
            else -> return null
        }
        val kyant = kyantFrosts()
        return (GLASS_FROSTS + GRUND_FROST + kyant).associateWith { frost ->
            val sigma = when {
                // Kyants Glas (LiGlas.kyant): Fassung so unscharf wie Kyants blur(radius) – σ nach Skia;
                // Regler ganz klar: Schlüssel 100 = σ 0, die scharfe Quelle
                kyant.any { it == frost } -> li.material.LiGlasKyant.frostSigmaDp(frost - 100f, density)
                glassSigmaOverrideDp > 0f -> glassSigmaOverrideDp
                frost == GRUND_FROST -> if (li.material.LiGlas.kyant) IOS27_GRUND_SIGMA_DP else GLASS_SIGMA_GROSS_DP
                (stufenSigmaDp[frost] ?: 0f) > 0f -> stufenSigmaDp[frost]!!
                // Glas sehr dezent unscharf (be035c82, Michelle 22.10.: σ 1); Frost 16 bleibt beim Kit, weil
                // diese Fassung auch Grund der Mediathek und des offenen Ordners ist (dort σ ≈ 8 gemessen)
                frost < GLASS_FROSTS.last() -> min(GLASS_SIGMA_DP, frost / 2f)
                // Frost 16 (Mediathek-Grund, offener Ordner): σ 6 statt 8, damit Linien hinter dem offenen
                // Ordner erkennbar bleiben und die Linse sie krümmen kann (Olaf 22.10.); iOS 27 noch weniger
                else -> if (li.material.LiGlas.kyant) IOS27_GRUND_SIGMA_DP else GLASS_SIGMA_GROSS_DP
            }
            blur(source.copy(Bitmap.Config.ARGB_8888, true), density, sigma, scale)
        }
    }

    /**
     * Abgleich mit dem aktuellen Hintergrundbild (Start, onResume, Bildwechsel): lädt die Fassung
     * bei Bedarf, löscht sie sofort, wenn ein fremdes Bild gesetzt wurde. Gibt true zurück, wenn
     * sich etwas geändert hat und Dock und Ordner neu gezeichnet werden müssen.
     */
    @WorkerThread
    fun refresh(context: Context): Boolean {
        val before = surface
        val oldScreen = screen
        val oldDim = systemDimFactor
        screen = screenSize(context)
        systemDimFactor = computeSystemDimFactor(context)
        val blurred = blurredIfCurrent(context) ?: run {
            preload(context)
            blurredIfCurrent(context)
        }
        // Bewegt sich das Bild beim Blättern, läge der Ausschnitt nicht mehr deckungsgleich
        val still = isStill(context)
        surface = if (still) blurred else null
        menuSurface = if (surface != null) cachedMenu else null
        glassSurface = if (surface != null) cachedGlass else null
        foreignWallpaperId = if (blurred == null && still) foreignStaticId(context) else 0
        return surface !== before || screen != oldScreen || systemDimFactor != oldDim
    }

    /**
     * Kennung des Hintergrundbilds, wenn es ein Standbild ist, das nicht über LiLaunch gesetzt wurde
     * (Systemeinstellungen, Galerie direkt) – dafür gibt es keine Glas-Fassung (9e35469c). 0 = eigenes
     * Bild, Live-Hintergrund oder beweglicher Hintergrund. Stand des letzten [refresh].
     */
    @Volatile
    @JvmStatic
    var foreignWallpaperId = 0
        private set

    @WorkerThread
    private fun foreignStaticId(context: Context): Int = runCatching {
        val manager = WallpaperManager.getInstance(context)
        if (manager.wallpaperInfo != null) 0 else manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM).coerceAtLeast(0)
    }.getOrDefault(0)

    /**
     * Setzt das Bild als Hintergrund für Start- und Sperrbildschirm (mittig auf Bildschirmgröße
     * zugeschnitten) und legt die unscharfe Fassung ab. Gibt false zurück, wenn es nicht geklappt hat.
     */
    @WorkerThread
    @JvmOverloads
    fun set(context: Context, uri: Uri, crop: android.graphics.RectF? = null, lockStyle: (Bitmap) -> Bitmap = { it }): Boolean =
        setCustom(context, uri, HomeStyle.PAIR, 0, null, false, crop, lockStyle)

    /** Hintergrund des Home-Bildschirms nach „Home-Bildschirm anpassen“ (iOS 18). */
    enum class HomeStyle { PAIR, COLOR, PHOTO }

    /**
     * Wie [set], aber mit eigenem Home-Bildschirm: Der Sperrbildschirm bekommt das Bild [lockUri],
     * der Home-Bildschirm dasselbe Bild ([HomeStyle.PAIR]), eine Farbe oder ein eigenes Foto
     * [homeUri] – auf Wunsch weichgezeichnet. Die unscharfe Fassung entsteht aus dem Home-Bild.
     */
    @WorkerThread
    fun setCustom(
        context: Context,
        lockUri: Uri,
        style: HomeStyle,
        color: Int,
        homeUri: Uri?,
        soften: Boolean,
        // Ausschnitt des Bilds als Anteile 0–1 („Bewegen und skalieren“, 6b77851c), null = mittig
        lockCrop: android.graphics.RectF? = null,
        // Fotostil des Bilds (e80967a6, FotoStil); gilt beim Paar auch für den Home-Bildschirm
        lockStyle: (Bitmap) -> Bitmap = { it },
    ): Boolean = try {
        val size = screenSize(context)
        val density = context.resources.displayMetrics.density
        val lock = cropToScreen(decode(context, lockUri, size), size, lockCrop).let { plain ->
            lockStyle(plain).also { if (it !== plain) plain.recycle() }
        }
        var home = when (style) {
            HomeStyle.PAIR -> lock
            HomeStyle.COLOR -> Bitmap.createBitmap(size.x, size.y, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
            HomeStyle.PHOTO -> cropToScreen(decode(context, homeUri ?: error("Kein Foto"), size), size)
        }
        if (soften && style != HomeStyle.COLOR) {
            home = Bitmap.createScaledBitmap(blur(downscale(home), density, SOFTEN_SIGMA_DP), size.x, size.y, true)
        }
        val manager = WallpaperManager.getInstance(context)
        // Keine Sicherung des Bilds durch Android (Olaf: keine Sicherungen außer Haus)
        if (home === lock) {
            manager.setBitmap(lock, null, false, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
        } else {
            manager.setBitmap(lock, null, false, WallpaperManager.FLAG_LOCK)
            manager.setBitmap(home, null, false, WallpaperManager.FLAG_SYSTEM)
            lock.recycle()
        }
        val bitmap = home
        val id = manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        val source = downscale(bitmap)
        val glassSource = downscale(bitmap, GLASS_SCALE)
        bitmap.recycle()
        val blurred = blur(source.copy(Bitmap.Config.ARGB_8888, true), density, surfaceSigmaDp)
        val menu = blur(source.copy(Bitmap.Config.ARGB_8888, true), density, LiMaterial.Hintergrund.SCHNELLAKTIONEN_RADIUS_DP)
        val glass = glassFrom(glassSource, source, density)
        deleteFiles(context)
        File(context.noBackupFilesDir, "$GLASS_SOURCE_PREFIX$id$SUFFIX").outputStream().use {
            glassSource.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        glassSource.recycle()
        File(context.noBackupFilesDir, "$SOURCE_PREFIX$id$SUFFIX").outputStream().use {
            source.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        source.recycle()
        File(context.noBackupFilesDir, "$PREFIX$id$SUFFIX").outputStream().use {
            blurred.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        cached = id to blurred
        foreignWallpaperId = 0
        cachedMenu = menu
        cachedGlass = glass
        surface = if (isStill(context)) blurred else null
        menuSurface = if (surface != null) menu else null
        glassSurface = if (surface != null) glass else null
        screen = size
        true
    } catch (e: Exception) {
        Log.w(TAG, "Hintergrundbild nicht gesetzt", e)
        false
    }

    /**
     * Die unscharfe Fassung, wenn das aktuelle Hintergrundbild noch das in LiLaunch gewählte ist,
     * sonst null (Rückfall). Liest die Datei nur, wenn sie noch nicht geladen ist – dafür
     * vorher [preload] aufrufen. Fragt das System (Binder) – nicht beim Zeichnen benutzen.
     */
    @WorkerThread
    private fun blurredIfCurrent(context: Context): Bitmap? {
        val id = WallpaperManager.getInstance(context).getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        cached?.let { (cachedId, bitmap) ->
            if (cachedId == id) return bitmap
            cached = null
            cachedMenu = null
            cachedGlass = null
        }
        val file = storedFile(context) ?: return null
        if (file.name != "$PREFIX$id$SUFFIX") {
            // Bild wurde außerhalb von LiLaunch geändert
            deleteFiles(context)
        }
        return null
    }

    /**
     * Lädt die unscharfe Fassung in den Speicher: aus der abgelegten Quelle mit dem aktuellen Sigma
     * neu gerechnet (wenige ms), sonst – Bild vor 0.2.96 gesetzt – die abgelegte Fassung.
     */
    @WorkerThread
    private fun preload(context: Context) {
        if (cached != null) return
        val file = storedFile(context) ?: return
        val id = file.name.removePrefix(PREFIX).removeSuffix(SUFFIX).toIntOrNull() ?: return
        val source = File(context.noBackupFilesDir, "$SOURCE_PREFIX$id$SUFFIX")
        val small = if (source.exists()) BitmapFactory.decodeFile(source.path) else null
        val density = context.resources.displayMetrics.density
        val fromSource = small?.copy(Bitmap.Config.ARGB_8888, true)?.let { blur(it, density, surfaceSigmaDp) }
        cachedMenu = small?.copy(Bitmap.Config.ARGB_8888, true)
            ?.let { blur(it, density, LiMaterial.Hintergrund.SCHNELLAKTIONEN_RADIUS_DP) }
        val glassSource = File(context.noBackupFilesDir, "$GLASS_SOURCE_PREFIX$id$SUFFIX")
        val half = if (glassSource.exists()) BitmapFactory.decodeFile(glassSource.path) else null
        cachedGlass = glassFrom(half, small, density)
        half?.recycle()
        small?.recycle()
        (fromSource ?: BitmapFactory.decodeFile(file.path))?.let { cached = id to it }
    }

    /**
     * Messschalter (nur Debug, DEBUG_FOLDER --ef sigma <dp>): Fassung mit anderem Sigma neu
     * rechnen, 0 = Vorgabe. Wirkt nur, wenn die Quelle abgelegt ist (Bild ab 0.2.96 gesetzt).
     * Gibt zurück, ob neu gerechnet wurde.
     */
    @WorkerThread
    fun debugSetSigma(context: Context, sigmaDp: Float): Boolean {
        surfaceSigmaDp = if (sigmaDp > 0f) sigmaDp else SURFACE_SIGMA_DP
        return debugRecompute(context)
    }

    /** Wie [debugSetSigma], für die Glas-Fassung (DEBUG_FOLDER --ef glassigma <dp>). */
    @WorkerThread
    fun debugSetGlassSigma(context: Context, sigmaDp: Float): Boolean {
        glassSigmaOverrideDp = sigmaDp.coerceAtLeast(0f)
        return debugRecompute(context)
    }

    /** σ der Glasstufe [frost] (einer aus [GLASS_FROSTS]) neu, ≤ 0 = Werk; der Grund bleibt. */
    @WorkerThread
    fun debugSetStufenSigma(context: Context, frost: Float, sigmaDp: Float): Boolean {
        if (sigmaDp > 0f) stufenSigmaDp[frost] = sigmaDp else stufenSigmaDp.remove(frost)
        return debugRecompute(context)
    }

    @WorkerThread
    private fun debugRecompute(context: Context): Boolean {
        val id = WallpaperManager.getInstance(context).getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        if (!File(context.noBackupFilesDir, "$SOURCE_PREFIX$id$SUFFIX").exists()) return false
        cached = null
        cachedMenu = null
        cachedGlass = null
        surface = null
        menuSurface = null
        glassSurface = null
        refresh(context)
        return surface != null
    }

    private fun storedFile(context: Context): File? =
        context.noBackupFilesDir.listFiles { _, name -> name.startsWith(PREFIX) }?.firstOrNull()

    private fun deleteFiles(context: Context) {
        context.noBackupFilesDir.listFiles { _, name ->
            name.startsWith(PREFIX) || name.startsWith(SOURCE_PREFIX) || name.startsWith(GLASS_SOURCE_PREFIX)
        }?.forEach { it.delete() }
    }

    /** Bildschirmgröße im Hochformat, mit Statusleiste und Navigationsleiste. */
    private fun screenSize(context: Context): Point {
        val wm = context.getSystemService(WindowManager::class.java)
        val point = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wm.maximumWindowMetrics.bounds.let { Point(it.width(), it.height()) }
        } else {
            @Suppress("DEPRECATION")
            Point().also { wm.defaultDisplay.getRealSize(it) }
        }
        return Point(min(point.x, point.y), max(point.x, point.y))
    }

    private fun decode(context: Context, uri: Uri, size: Point): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                // Große Fotos gleich kleiner lesen, aber nie unter Bildschirmgröße
                val sample = min(info.size.width / size.x, info.size.height / size.y)
                if (sample > 1) decoder.setTargetSampleSize(sample)
            }
        }
        return context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it) }
            ?: error("Bild nicht lesbar")
    }

    /** Mittig auf das Seitenverhältnis des Bildschirms zuschneiden und auf seine Größe bringen. */
    private fun cropToScreen(source: Bitmap, size: Point, crop: android.graphics.RectF? = null): Bitmap {
        val cropped = if (crop != null && crop.width() > 0f && crop.height() > 0f) {
            // Vom Nutzer gewählter Ausschnitt (Anteile des Bilds)
            val left = (crop.left * source.width).roundToInt().coerceIn(0, source.width - 1)
            val top = (crop.top * source.height).roundToInt().coerceIn(0, source.height - 1)
            val w = (crop.width() * source.width).roundToInt().coerceIn(1, source.width - left)
            val h = (crop.height() * source.height).roundToInt().coerceIn(1, source.height - top)
            Bitmap.createBitmap(source, left, top, w, h)
        } else {
            val scale = max(size.x / source.width.toFloat(), size.y / source.height.toFloat())
            val cropW = (size.x / scale).roundToInt().coerceAtMost(source.width)
            val cropH = (size.y / scale).roundToInt().coerceAtMost(source.height)
            Bitmap.createBitmap(source, (source.width - cropW) / 2, (source.height - cropH) / 2, cropW, cropH)
        }
        val result = Bitmap.createScaledBitmap(cropped, size.x, size.y, true)
        if (cropped !== source && cropped !== result) cropped.recycle()
        if (source !== result) source.recycle()
        return result
    }

    /** Weichzeichnen einer schon verkleinerten, veränderbaren Bitmap an Ort und Stelle (Schnappschuss der Startseite). */
    @WorkerThread
    fun blurSmall(small: Bitmap, density: Float, sigmaDp: Float, scale: Int): Bitmap = blur(small, density, sigmaDp, scale)

    /** Weichgezeichnete Vorschau für „Weichzeichnen“ (gleiches Verfahren wie beim Setzen). */
    fun softenedPreview(bitmap: Bitmap, density: Float): Bitmap = blur(downscale(bitmap), density, SOFTEN_SIGMA_DP)

    /** Auf 1/[scale] verkleinert, veränderbar (Grundlage für [blur]). */
    private fun downscale(bitmap: Bitmap, scale: Int = SCALE): Bitmap = Bitmap.createScaledBitmap(
        bitmap, max(1, bitmap.width / scale), max(1, bitmap.height / scale), true,
    ).copy(Bitmap.Config.ARGB_8888, true)

    /**
     * Weichzeichnen einer mit [downscale] verkleinerten, veränderbaren Fassung an Ort und Stelle
     * (dreimal Kastenfilter ≈ Gauß), [sigmaDp] bezogen auf die volle Bildgröße, [scale] = Verkleinerung.
     */
    private fun blur(small: Bitmap, density: Float, sigmaDp: Float, scale: Int = SCALE): Bitmap {
        val sigma = sigmaDp * density / scale
        // Drei Kastenfilter der Breite 2r+1 haben zusammen die Varianz r(r+1)
        val radius = max(1, ((sqrt(1f + 4f * sigma * sigma) - 1f) / 2f).roundToInt())
        val w = small.width
        val h = small.height
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        val buffer = IntArray(w * h)
        repeat(3) {
            boxBlur(pixels, buffer, w, h, radius, horizontal = true)
            boxBlur(buffer, pixels, w, h, radius, horizontal = false)
        }
        small.setPixels(pixels, 0, w, 0, 0, w, h)
        return small
    }

    /** Ein Durchgang Kastenfilter in einer Richtung, Ränder werden fortgesetzt. */
    private fun boxBlur(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val length = if (horizontal) w else h
        val div = 2 * r + 1
        for (line in 0 until lines) {
            fun at(i: Int): Int {
                val p = i.coerceIn(0, length - 1)
                return src[if (horizontal) line * w + p else p * w + line]
            }
            var a = 0
            var red = 0
            var green = 0
            var blue = 0
            for (i in -r..r) {
                val c = at(i)
                a += c ushr 24
                red += (c shr 16) and 0xFF
                green += (c shr 8) and 0xFF
                blue += c and 0xFF
            }
            for (i in 0 until length) {
                dst[if (horizontal) line * w + i else i * w + line] =
                    ((a / div) shl 24) or ((red / div) shl 16) or ((green / div) shl 8) or (blue / div)
                val add = at(i + r + 1)
                val remove = at(i - r)
                a += (add ushr 24) - (remove ushr 24)
                red += ((add shr 16) and 0xFF) - ((remove shr 16) and 0xFF)
                green += ((add shr 8) and 0xFF) - ((remove shr 8) and 0xFF)
                blue += (add and 0xFF) - (remove and 0xFF)
            }
        }
    }
}
