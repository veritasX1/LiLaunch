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
import li.material.LiEcke
import li.material.LiGlas
import li.material.LiMaterial
import li.material.LiMaterialRegel

/**
 * LiLaunch: Hintergrund einer Fläche aus [stufe] (Menü, Blatt, Kachel) mit gerundeten Ecken –
 * Ausschnitt der vorab unscharfen Fassung ([BackdropPainter]) plus die Schichten des Rezepts, ohne
 * Systemunschärfe oder ohne Fassung die deckende Ersatzfläche (4f88a970). [host] ist die View,
 * deren Hintergrund dies ist. [onlyTop]: Blätter, die unten am Rand anliegen. Mit [glas] ist die
 * Fläche Liquid Glass wie iOS 27 (5bcd0bf6): Linse, Füllung des Glases statt der Schichten von
 * [stufe], Innenglanz, Lichtkante und Randlinie – [stufe] bleibt für Sättigung und Ersatzfläche.
 * [capsule]: Rundung immer halbe Höhe (Kapsel-Knöpfe, auch bei großer Schrift). [fallback]: Farbe
 * ohne Fassung oder Unschärfe statt der deckenden Ersatzfläche, 0 = Ersatzfläche. [glassTint]: Tönung
 * über dem Glas statt Füllung/Schichten (Clear-Glas mit Abdunklung, z. B. Widget-Platte), 0 = keine.
 * [textContrast]: Die Tönung wird stärker, wenn weiße Schrift über der hellsten Stelle des Ausschnitts
 * sonst unter 4,5:1 fiele (HIG/WCAG für kleine Schrift); [glassTint] ist dann die Mindest-Abdunklung.
 * [rimOutside]: Fläche um [RIM_INSET_DP] eingerückt, Randlinie und Seitenkanten wie im Kit außen
 * (innen auf der dunklen Platte war die Linie unsichtbar, Michelle 0.2.155). [shadow]: Schatten des
 * Glases (Kit: y 8, Radius nach Stufe) vor der Fläche, nur außerhalb – der Aufrufer sorgt für Platz
 * (Eltern mit clipChildren = false).
 */
class MaterialPlateDrawable @JvmOverloads constructor(
    private val host: View,
    private val stufe: LiMaterial,
    private val cornerPx: Float,
    private val onlyTop: Boolean = false,
    private val glas: LiGlas? = null,
    private val capsule: Boolean = false,
    private val fallback: Int = 0,
    private val glassTint: Int = 0,
    private val textContrast: Boolean = false,
    private val rimOutside: Boolean = false,
    private val shadow: Boolean = false,
    /** Glanz an den senkrechten Kanten (Licht von der Seite), z. B. Kacheln der App-Mediathek. */
    private val lichtSeitlich: Boolean = false,
    /** Liegt auf einem schon unscharfen Grund (Mediathek): kein radialer Frost, nie schärfer als der Grund. */
    private val aufUnscharfemGrund: Boolean = false,
) : Drawable() {

    private val backdrop = BackdropPainter().also { it.watch(host) }

    /**
     * Eigene Glas-Quelle in Bildschirmgröße statt der Tapeten-Fassung (867bf1a7: Knöpfe der
     * Tapeten-Vorschau zeigten die alte Systemtapete statt des Vorschaubilds), null = Tapete.
     */
    var quelle: (() -> Bitmap?)? = null
    private val path = Path()
    private val rect = RectF()
    private val layers = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    // Rundung der Fläche: fest oder bei [capsule] halbe Höhe
    private var corner = cornerPx

    override fun onBoundsChange(bounds: Rect) {
        rect.set(bounds)
        if (rimOutside) {
            val inset = RIM_INSET_DP * host.resources.displayMetrics.density
            rect.inset(inset, inset)
        }
        path.reset()
        corner = if (capsule) rect.height() / 2f else cornerPx
        val c = corner
        val bottom = if (onlyTop) 0f else c
        if (onlyTop || capsule) {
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
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val context = host.context
        val rezept = stufe.rezept(context)
        val paint = if (LiMaterialRegel.unschaerfeMoeglich(context)) {
            backdrop.paint(
                host, -host.scrollX.toFloat(), -host.scrollY.toFloat(), 1f, rezept.saettigung, rezept.helligkeit,
                glas, rect, corner, canvas, radialErlaubt = !aufUnscharfemGrund, quelle = quelle?.invoke(),
            )
        } else {
            null
        }
        if (shadow && glas != null) backdrop.glasSchattenZeichnen(canvas, host, glas, path, rect, corner, 1f)
        if (paint == null) {
            fill.color = if (fallback != 0) fallback else stufe.ersatz(context)
            canvas.drawPath(path, fill)
            drawGlassEdges(canvas)
            return
        }
        canvas.drawPath(path, paint)
        if (glassTint != 0) {
            fill.color = glassTint
            if (textContrast && glas != null) fill.alpha = (contrastAlpha(glas) * 255).toInt().coerceIn(0, 255)
            if (fill.alpha == 0) {
                drawGlassEdges(canvas)
                return
            }
            canvas.drawPath(path, fill)
            drawGlassEdges(canvas)
            return
        }
        val glassLayers = if (glas != null && LiGlas.moeglich() && canvas.isHardwareAccelerated) {
            glas.schichten(LiMaterial.istDunkel(context))
        } else {
            null
        }
        (glassLayers ?: rezept).zeichnen(canvas, path, layers)
        drawGlassEdges(canvas)
    }

    /**
     * Abdunklung (0–1), damit Weiß über der hellsten Stelle hinter der Fläche ≥ 3:1 erreicht (WCAG für
     * große Schrift – Uhr-Widget): L·(1 − a) ≤ 1,05/3 − 0,05; höchstens [KONTRAST_DECKEL]. Bis 0.2.197 4,5:1 – das
     * Widget wurde deutlich dunkler und blauer als Dock und Ordner (Olaf 22.10.: „farblich anders“).
     */
    private fun contrastAlpha(glas: LiGlas): Float {
        val base = if (debugWidgetTint >= 0f) debugWidgetTint else (glassTint ushr 24) / 255f
        val verhaeltnis = if (debugWidgetKontrast >= 0f) debugWidgetKontrast.toDouble() else 3.0
        if (verhaeltnis <= 1.0) return base
        val hellste = LiWallpaper.luminanzUnter(host, rect, glas.frostDp, true)
        if (hellste < 0) return base
        val ziel = 1.05 / verhaeltnis - 0.05
        val noetig = if (hellste <= ziel) 0.0 else 1.0 - ziel / hellste
        return maxOf(base, noetig.toFloat()).coerceAtMost(maxOf(base, if (debugWidgetDeckel >= 0f) debugWidgetDeckel else KONTRAST_DECKEL))
    }

    /** Innenglanz, Lichtkante und Randlinie des Glases, auch über der Ersatzfläche. */
    private fun drawGlassEdges(canvas: Canvas) {
        val glas = glas ?: return
        backdrop.glasKante(canvas, host, glas, rect, corner, 1f, lichtSeitlich)?.let { canvas.drawPath(path, it) }
        backdrop.glasBurn(canvas, host, glas, rect, corner, 1f)?.let { canvas.drawPath(path, it) }
        if (rimOutside) {
            backdrop.glasRandZeichnen(canvas, host, glas, path, rect, 1f)
        } else {
            backdrop.glasRand(host, glas, 1f)?.let { canvas.drawPath(path, it) }
        }
    }

    override fun getOutline(outline: Outline) {
        outline.setPath(path)
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    companion object {
        /**
         * Messschalter für die Widget-Glasplatte (be035c82, Olaf: Widget „milchig“): Mindesttönung 0–1
         * (DEBUG_FOLDER --ef widgettoenung, < 0 = 20 %) und Kontrastziel für weiße Schrift
         * (--ef widgetkontrast, < 0 = 3:1, ≤ 1 = keine Abdunklung nach Kontrast), höchste Abdunklung
         * (--ef widgetdeckel 0–1, < 0 = [KONTRAST_DECKEL]).
         */
        @JvmField
        @Volatile
        var debugWidgetTint = -1f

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
