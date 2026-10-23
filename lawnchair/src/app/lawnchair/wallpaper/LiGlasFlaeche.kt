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
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import androidx.core.graphics.ColorUtils
import com.android.launcher3.R
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.min
import li.material.LiEcke
import li.material.LiGlas
import li.material.LiMaterial
import li.material.LiMaterialRegel

/**
 * Was unter einer Glasfläche liegt, wenn es nicht die Tapete ist (7c528076). Eine Vorfahren-View bietet
 * es an; [LiGlasFlaeche] sucht den nächsten selbst – keine Quellen-Wahl an den Aufrufstellen.
 */
interface GlasGrund {
    /** Eigene Quelle in Bildschirmgröße und -lage (Seitenverhältnis des Bildschirms), null = Tapeten-Fassung. */
    fun glasQuelle(): Bitmap? = null

    /** Der Grund ist selbst schon unscharf (Mediathek): kein radialer Frost, Glas nie schärfer als er. */
    val glasGrundUnscharf: Boolean get() = false
}

/** Füllung über der Linse. */
sealed class GlasFuellung {
    /** Schichten des Glases (Faktor 0,2 für Glas ohne Schrift, --ef fuellung), ohne Glas das Rezept. */
    object Schichten : GlasFuellung()

    /** Feste Tönung hell / dunkel statt der Schichten. */
    class Toenung(val hell: Int, val dunkel: Int = hell) : GlasFuellung()

    /** Tönung [mindest], stärker, bis weiße Schrift über der hellsten Stelle ≥ 3:1 erreicht (Widget). */
    class KontrastToenung(val mindest: Int) : GlasFuellung()
}

/**
 * Form einer Glasfläche: Ecke in px (Figma-Glättung 60 % wie im Kit 27), [kapsel] = halbe Höhe,
 * [nurOben] = unten gerade (Blätter).
 */
class GlasForm private constructor(val eckePx: Float, val kapsel: Boolean, val nurOben: Boolean) {
    override fun equals(other: Any?) =
        other is GlasForm && other.eckePx == eckePx && other.kapsel == kapsel && other.nurOben == nurOben

    override fun hashCode() = (eckePx.hashCode() * 31 + kapsel.hashCode()) * 31 + nurOben.hashCode()

    companion object {
        @JvmStatic
        fun ecke(px: Float) = GlasForm(px, kapsel = false, nurOben = false)

        @JvmStatic
        fun kapsel() = GlasForm(0f, kapsel = true, nurOben = false)

        @JvmStatic
        fun nurOben(px: Float) = GlasForm(px, kapsel = false, nurOben = true)
    }
}

/**
 * Alles, was eine Glasfläche von einer anderen unterscheidet – an einer Stelle (7c528076, Olaf 23.10.:
 * „wir brauchen MATERIAL … dann ist alles einheitlich“). [glas] null = kein Liquid Glass (Menü: gemessen
 * fast deckend, Michelle 21.10.), [stufe] gibt Sättigung, Helligkeit und Ersatzfläche, [ersatz] die Farbe
 * ohne Fassung oder Unschärfe (0 = Ersatzfläche der Stufe), [ersatzOhneFassung] die Farbe, wenn die
 * Unschärfe ginge, aber die Fassung fehlt (fremdes Bild), 0 = wie [ersatz]. [saettigung]/[helligkeit] ≥ 0
 * ersetzen die Werte der Stufe für den Ausschnitt.
 */
enum class GlasVariante(
    val glas: LiGlas?,
    val stufe: LiMaterial,
    val fuellung: GlasFuellung,
    val randAussen: Boolean = false,
    val schatten: Boolean = false,
    val lichtSeitlich: Boolean = false,
    private val saettigung: Float = -1f,
    private val helligkeit: Float = -1f,
    private val ersatzFarbe: (Context) -> Int = { 0 },
    private val ersatzOhneFassungFarbe: (Context) -> Int = { 0 },
) {
    /** Kapsel-Knöpfe (Wackelmodus, Tapeten-Editor): kleines Glas wie iOS 26/27 (5bcd0bf6). */
    KNOPF(
        LiGlas.KLEIN, LiMaterial.ULTRA_THIN, GlasFuellung.Schichten,
        ersatzFarbe = { ColorUtils.setAlphaComponent(it.getColor(R.color.lilaunch_dock_material), 220) },
    ),

    /** Hervorgehobener Knopf (Kit Prominent): kein Spread-Rand, Seitenkanten außen und Schatten wie Active. */
    KNOPF_GETOENT(
        LiGlas.GETOENT, LiMaterial.ULTRA_THIN, GlasFuellung.Schichten, randAussen = true, schatten = true,
        ersatzFarbe = {
            when {
                LiMaterialRegel.kontrastErhoeht(it) -> 0xFF0040DD.toInt()
                LiMaterial.istDunkel(it) -> 0xFF0091FF.toInt()
                else -> 0xFF0088FF.toInt()
            }
        },
    ),

    /**
     * Widget-Platte als Liquid Glass „Clear“ (iOS-Modus „Klar“): Schwarz 10 % (be035c82), stärker nach
     * Kontrast bis höchstens [KONTRAST_DECKEL] (d7c127a6); Rand außen, sonst unsichtbar auf der Platte.
     */
    // Olaf 23.10. (1cf51141): „gib ihm doch den selben wert wie dem zugeklappten ordner. der blur erfüllt seinen zweck,
    // wenn es um die lesbarkeit geht“ – dieselben Werte wie ORDNER, ohne Abdunklung nach Kontrast und ohne Mindesttönung
    WIDGET(
        LiGlas.ORDNER, LiMaterial.ORDNER, GlasFuellung.Schichten, saettigung = 1f, helligkeit = 1f,
        ersatzFarbe = { ctx ->
            app.lawnchair.icons.LiIconStyle.colors(ctx)?.let { ColorUtils.setAlphaComponent(it[0], 0x8C) } ?: 0
        },
        ersatzOhneFassungFarbe = { ColorUtils.setAlphaComponent(ORDNER.ersatz(it), 0x99) },
    ),

    /**
     * Kontextmenü: kein Glas – iPhone 26.5 fast deckend hell bei starkem Frost (Michelle 21.10., gemessen
     * ≈ 85 %); σ-50-Fassung, Frost 16 ließ die Streifen als Bänder durch (0.2.170).
     */
    MENUE(null, LiMaterial.REGULAR, GlasFuellung.Toenung(0xE6F7F7FA.toInt(), 0xD92C2C2E.toInt())),

    /**
     * Dock und Suchkapsel darüber (Kit 27 C.2 „Material wie Dock“, ad026645): Füllung des Kit-Dockmaterials
     * (#999999 / #333333 @33 % LUMINOSITY, Faktor 0,2), Schatten y 8 r 15 2 %, Randlinie und Seitenkanten außen.
     */
    DOCK(
        LiGlas.DOCK, LiMaterial.DOCK, GlasFuellung.Schichten, randAussen = true, schatten = true,
        // Ohne lesbare Fassung durchscheinend wie Lawnchairs Dock (Transparenz 60 %), deckend nur ohne
        // Systemunschärfe (ad026645, Michelle 0.2.141)
        ersatzOhneFassungFarbe = { ColorUtils.setAlphaComponent(LiMaterial.DOCK.ersatz(it), 153) },
    ),

    /**
     * Ordnersymbol und gezogener Ordner (ad026645: Innenglanz und Rand von „Small, Active=True“).
     * Ausschnitt unverändert, Sättigung/Helligkeit 1 (58b4ac27, 0.2.212: klar wie die physischen Vorlagen;
     * Messschalter --ef ordnersat / --ef ordnerhell). Ohne Fassung durchscheinend wie das Dock (#99…,
     * Michelle 0.2.126); bei Symbolstil „Dunkel“/„Eingefärbt“ die dunkle Platte (Michelle 0.2.60).
     */
    ORDNER(
        LiGlas.ORDNER, LiMaterial.ORDNER, GlasFuellung.Schichten, saettigung = 1f, helligkeit = 1f,
        ersatzFarbe = { ctx ->
            app.lawnchair.icons.LiIconStyle.colors(ctx)?.let { ColorUtils.setAlphaComponent(it[0], 0x8C) } ?: 0
        },
        ersatzOhneFassungFarbe = { ColorUtils.setAlphaComponent(ORDNER.ersatz(it), 0x99) },
    ),

    /** Blätter (Anpassen, Widget-Galerie): großes Glas, unten gerade. */
    BLATT(LiGlas.GROSS, LiMaterial.THICK, GlasFuellung.Schichten),

    /**
     * App-Mediathek (f5290c23): Glas ≈ +27 je Kanal heller als der Grund (Michelle 21.10.) ≈ Weiß 14 %;
     * der Grund ist schon unscharf (GlasGrund der Mediathek).
     */
    MEDIATHEK(
        LiGlas.REGULAR, LiMaterial.REGULAR, GlasFuellung.Toenung(0x24FFFFFF),
        ersatzFarbe = { it.getColor(R.color.lilaunch_folder_plate_tint) },
    ),

    /** Kategorie-Kacheln der Mediathek: Glanz an den senkrechten Seiten wie am iPhone (Michelle 22.10.). */
    MEDIATHEK_KACHEL(
        LiGlas.REGULAR, LiMaterial.REGULAR, GlasFuellung.Toenung(0x24FFFFFF), lichtSeitlich = true,
        ersatzFarbe = { it.getColor(R.color.lilaunch_folder_plate_tint) },
    ),
    ;

    fun ersatz(context: Context): Int = ersatzFarbe(context).takeIf { it != 0 } ?: stufe.ersatz(context)

    /** Sättigung des Ausschnitts: Variante, Messschalter (Ordner), sonst die Stufe. */
    fun saettigung(rezept: LiMaterial.Rezept): Float = when {
        this == ORDNER && LiGlasFlaeche.debugOrdnerSaettigung >= 0f -> LiGlasFlaeche.debugOrdnerSaettigung
        saettigung >= 0f -> saettigung
        else -> rezept.saettigung
    }

    fun helligkeit(rezept: LiMaterial.Rezept): Float = when {
        this == ORDNER && LiGlasFlaeche.debugOrdnerHelligkeit >= 0f -> LiGlasFlaeche.debugOrdnerHelligkeit
        helligkeit >= 0f -> helligkeit
        else -> rezept.helligkeit
    }

    fun ersatzOhneFassung(context: Context): Int = ersatzOhneFassungFarbe(context).takeIf { it != 0 } ?: ersatz(context)
}

/**
 * LiLaunch: der eine Glas-Baustein (7c528076). Eingaben nur [variante] und [form]; die Quelle bestimmt er
 * selbst ([GlasGrund] eines Vorfahren, sonst die Tapeten-Fassung). Fester Ablauf: Schatten → Linse
 * (Frost, Farbsaum, Glanzlicht) → Füllung → Innenglanz/Lichtkante → Burn → Rand. Ohne Fassung oder
 * Unschärfe die Ersatzfläche der Variante mit denselben Kanten. Jede Fläche steht im Register, damit
 * Messschalter überall wirken ([alleNeuZeichnen]).
 */
class LiGlasFlaeche(
    private val host: View,
    val variante: GlasVariante,
    form: GlasForm,
) : Drawable() {

    private val glas = variante.glas
    private val backdrop = BackdropPainter().also { it.watch(host) }
    private val path = Path()
    private val rect = RectF()
    private val layers = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private var corner = form.eckePx

    /** Form; ändert sie sich (Dock-Ecke folgt der Höhe), wird der Umriss neu gerechnet. */
    var form: GlasForm = form
        set(value) {
            if (value == field) return
            field = value
            umriss()
        }

    /** Deckkraft 0–1 für alle Schichten (Dock blendet mit seinen Symbolen ein und aus). */
    var deckkraft = 1f

    // Eigene Fläche statt der Grenzen ([setFlaeche]): kein Einzug für den Rand außen
    private var exakt = false

    // Eigener Umriss ([setPfad]), die Form zählt dann nicht
    private var eigenerPfad = false

    // Verschiebung der Leinwand gegenüber dem Host ([setVersatz]), sonst sein Scroll
    private var versatz: android.graphics.PointF? = null

    init {
        alle.add(this)
    }

    override fun onBoundsChange(bounds: Rect) {
        if (exakt) return
        rect.set(bounds)
        if (variante.randAussen) {
            val inset = RIM_INSET_DP * host.resources.displayMetrics.density
            rect.inset(inset, inset)
        }
        umriss()
    }

    /**
     * Fläche in Leinwand-Koordinaten des Hosts für Aufrufer, die selbst zeichnen (Dock, Suchkapsel in
     * dispatchDraw): genau diese Fläche, der Rand liegt außen darum.
     */
    fun setFlaeche(flaeche: RectF) {
        exakt = true
        if (flaeche == rect) return
        rect.set(flaeche)
        umriss()
    }

    /**
     * Eigener Umriss in Leinwand-Koordinaten (Ordner in Symbolform), [flaeche] umschließt ihn, [eckePx] ist
     * die Ecke für Linse und Kanten. Für Aufrufer, die selbst zeichnen.
     */
    fun setPfad(pfad: Path, flaeche: RectF, eckePx: Float) {
        exakt = true
        eigenerPfad = true
        path.set(pfad)
        rect.set(flaeche)
        corner = eckePx
    }

    /** Die Leinwand ist gegenüber dem Host um ([dx], [dy]) verschoben (Ordner-Platte unter der Zelle). */
    fun setVersatz(dx: Float, dy: Float) {
        val v = versatz ?: android.graphics.PointF().also { versatz = it }
        v.set(dx, dy)
    }

    private fun umriss() {
        if (eigenerPfad) return
        path.reset()
        corner = if (form.kapsel) rect.height() / 2f else form.eckePx
        val c = corner
        val bottom = if (form.nurOben) 0f else c
        val n = LiGlas.eckform(c, min(rect.width(), rect.height()) / 2f)
        if (n > 2f && !form.kapsel) {
            // Messschalter --ef eckform: Superellipse wie FORM_AGSL, damit Umriss und Brechung passen
            LiEcke.superellipse(path, rect, c, n, untenGerade = form.nurOben)
        } else if (form.nurOben || form.kapsel) {
            path.addRoundRect(rect, floatArrayOf(c, c, c, c, bottom, bottom, bottom, bottom), Path.Direction.CW)
        } else {
            // Figma-Eckenglättung 60 % wie im Kit 27 (5bcd0bf6); Umriss/Beschnitt bleibt der Kreisbogen,
            // die geglättete Fläche liegt ganz darin
            LiEcke.rechteck(path, rect, c)
        }
    }

    /** Lichtfleck der Berührung (Prüfliste 15, [app.lawnchair.ui.GlassPress]); Lage in View-Koordinaten. */
    fun setFinger(x: Float, y: Float, staerke: Float) {
        val glas = glas ?: return
        backdrop.glasFinger(glas, x, y, staerke)
        neuZeichnen()
    }

    /** Neu zeichnen – als Hintergrund über den Callback, selbst gezeichnet ([setFlaeche]) über den Host. */
    fun neuZeichnen() {
        // Eckform kann per Messschalter wechseln
        umriss()
        if (exakt) host.invalidate() else invalidateSelf()
    }

    /** Nächster Vorfahr, der seinen Grund anbietet, oder null (Tapete). */
    private fun grund(): GlasGrund? {
        var v: Any? = host
        while (v is View) {
            if (v is GlasGrund) return v
            v = v.parent
        }
        return null
    }

    override fun draw(canvas: Canvas) {
        val context = host.context
        val rezept = variante.stufe.rezept(context)
        val grund = grund()
        val unschaerfe = LiMaterialRegel.unschaerfeMoeglich(context)
        val paint = if (unschaerfe) {
            val v = versatz
            backdrop.paint(
                host, v?.x ?: -host.scrollX.toFloat(), v?.y ?: -host.scrollY.toFloat(), deckkraft,
                variante.saettigung(rezept), variante.helligkeit(rezept),
                glas, rect, corner, canvas,
                radialErlaubt = grund?.glasGrundUnscharf != true,
                quelle = grund?.glasQuelle(),
            )
        } else {
            null
        }
        if (variante.schatten && glas != null) backdrop.glasSchattenZeichnen(canvas, host, glas, path, rect, corner, deckkraft)
        if (paint == null) {
            farbe(if (unschaerfe) variante.ersatzOhneFassung(context) else variante.ersatz(context))
            canvas.drawPath(path, fill)
            kantenZeichnen(canvas)
            return
        }
        canvas.drawPath(path, paint)
        when (val f = variante.fuellung) {
            is GlasFuellung.Toenung -> {
                farbe(if (LiMaterial.istDunkel(context)) f.dunkel else f.hell)
                canvas.drawPath(path, fill)
            }
            is GlasFuellung.KontrastToenung -> {
                fill.color = f.mindest
                fill.alpha = (kontrastAlpha(f.mindest) * deckkraft * 255).toInt().coerceIn(0, 255)
                if (fill.alpha > 0) canvas.drawPath(path, fill)
            }
            GlasFuellung.Schichten -> {
                val glassLayers = if (glas != null && LiGlas.moeglich() && canvas.isHardwareAccelerated) {
                    glas.schichten(LiMaterial.istDunkel(context))
                } else {
                    null
                }
                (glassLayers ?: rezept).zeichnen(canvas, path, layers, deckkraft)
            }
        }
        kantenZeichnen(canvas)
    }

    /** Füllfarbe mit der [deckkraft] der Fläche. */
    private fun farbe(argb: Int) {
        fill.color = argb
        fill.alpha = ((argb ushr 24) * deckkraft).toInt().coerceIn(0, 255)
    }

    /**
     * Abdunklung (0–1), damit Weiß über der hellsten Stelle hinter der Fläche ≥ 3:1 erreicht (WCAG für
     * große Schrift – Uhr-Widget): L·(1 − a) ≤ 1,05/3 − 0,05; höchstens [KONTRAST_DECKEL]. Bis 0.2.197 4,5:1 – das
     * Widget wurde deutlich dunkler und blauer als Dock und Ordner (Olaf 22.10.: „farblich anders“).
     */
    private fun kontrastAlpha(mindest: Int): Float {
        val base = if (debugWidgetTint >= 0f) debugWidgetTint else (mindest ushr 24) / 255f
        val glas = glas ?: return base
        val verhaeltnis = if (debugWidgetKontrast >= 0f) debugWidgetKontrast.toDouble() else 3.0
        if (verhaeltnis <= 1.0) return base
        val hellste = LiWallpaper.luminanzUnter(host, rect, glas.frostDp, true)
        if (hellste < 0) return base
        val ziel = 1.05 / verhaeltnis - 0.05
        val noetig = if (hellste <= ziel) 0.0 else 1.0 - ziel / hellste
        return maxOf(base, noetig.toFloat()).coerceAtMost(maxOf(base, if (debugWidgetDeckel >= 0f) debugWidgetDeckel else KONTRAST_DECKEL))
    }

    /** Innenglanz, Lichtkante, Burn und Randlinie des Glases, auch über der Ersatzfläche. */
    private fun kantenZeichnen(canvas: Canvas) {
        val glas = glas ?: return
        backdrop.glasKante(canvas, host, glas, rect, corner, deckkraft, variante.lichtSeitlich)?.let { canvas.drawPath(path, it) }
        backdrop.glasBurn(canvas, host, glas, rect, corner, deckkraft)?.let { canvas.drawPath(path, it) }
        if (variante.randAussen) {
            backdrop.glasRandZeichnen(canvas, host, glas, path, rect, deckkraft)
        } else {
            backdrop.glasRand(host, glas, deckkraft)?.let { canvas.drawPath(path, it) }
        }
    }

    override fun getOutline(outline: Outline) {
        outline.setPath(path)
    }

    override fun setAlpha(alpha: Int) {
        deckkraft = alpha / 255f
    }

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    companion object {
        // Register aller Glasflächen (schwach, nur Hauptthread)
        private val alle: MutableSet<LiGlasFlaeche> = Collections.newSetFromMap(WeakHashMap())

        /** Alle Glasflächen neu zeichnen – nach jedem Messschalter, damit er überall gleich wirkt. */
        @JvmStatic
        fun alleNeuZeichnen() {
            alle.toList().forEach { it.neuZeichnen() }
        }

        /**
         * Messschalter für die Widget-Glasplatte (be035c82, Olaf: Widget „milchig“): Mindesttönung 0–1
         * (DEBUG_FOLDER --ef widgettoenung, < 0 = 10 %), Kontrastziel für weiße Schrift
         * (--ef widgetkontrast, < 0 = 3:1, ≤ 1 = keine Abdunklung nach Kontrast) und höchste Abdunklung
         * (--ef widgetdeckel 0–1, < 0 = [KONTRAST_DECKEL]).
         */
        @JvmField
        @Volatile
        var debugWidgetTint = -1f

        /** Messschalter Ordner (f4de4c32): Sättigung und Helligkeit des Ausschnitts, < 0 = Variante. */
        @JvmField
        @Volatile
        var debugOrdnerSaettigung = -1f

        @JvmField
        @Volatile
        var debugOrdnerHelligkeit = -1f

        @JvmField
        @Volatile
        var debugWidgetKontrast = -1f

        @JvmField
        @Volatile
        var debugWidgetDeckel = -1f

        /**
         * Höchste Abdunklung nach Kontrast (d7c127a6, Olaf 23.10.): ≈ 20 % wie am iPhone gemessen
         * (Michelle, messungen.md §2). Bis 0.2.220 65 % – über hellem Himmel ≈ 50 % Schwarz, das Widget
         * wurde eine graublaue Platte; die Zeiger bleiben auch ohne Abdunklung lesbar (--ef widgetkontrast 1).
         * Entspricht iOS-Widgets im Modus „Klar“ (gläsern); deckend nur in Hell/Dunkel.
         */
        private const val KONTRAST_DECKEL = 0.2f

        // Platz für Randlinie (0,5) und Seitenkanten (höchstens 0,5) außen
        private const val RIM_INSET_DP = 1f
    }
}
