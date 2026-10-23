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

package app.lawnchair.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.core.content.ContextCompat
import app.lawnchair.LawnchairLauncher
import app.lawnchair.wallpaper.LiWallpaper
import com.android.launcher3.BuildConfig
import com.android.launcher3.CellLayout
import com.android.launcher3.Launcher
import com.android.launcher3.folder.FolderIcon
import com.android.quickstep.util.BaseDepthController

/**
 * LiLaunch (nur Debug-Build): Teile der Ordner-Unschärfe einzeln abschalten, damit sich in
 * derselben APK messen lässt, welcher Teil Zeit kostet.
 *
 *     adb shell am broadcast -a io.github.veritasx1.lilaunch.DEBUG_FOLDER --ei mode <0–5>
 *
 * 0 normal (vorab unscharfe Fassung des Hintergrundbilds wird überblendet), 1 ohne Unschärfe (Lawnchairs Feder-Animation pur), 2 nur Fenster-Unschärfe des
 * Hintergrundbilds, 3 nur Unschärfe von Startseite und Dock, 4 wie Trebuchet (Fenster-Unschärfe
 * folgt dem Ordner von Anfang an, Startseite und Dock blenden aus), 5 bisheriger Weg bis 0.2.17
 * (Fenster-Unschärfe ab Fortschritt 0,6). Gilt bis zum nächsten Start.
 *
 *     adb shell am broadcast -a io.github.veritasx1.lilaunch.DEBUG_FOLDER --ei surfaces <0|1>
 *
 * Dock und geschlossene Ordner: 1 mit Ausschnitt der unscharfen Fassung (normal), 0 wie bis 0.2.18
 * (nur getönte Fläche). Ohne „mode“ bleibt der Ordner-Modus unverändert.
 *
 *     adb shell am broadcast -a io.github.veritasx1.lilaunch.DEBUG_FOLDER --ef sigma <dp>
 *
 * Unschärfe der Fassung (Dock, Ordnerplatten, offener Ordner) mit diesem Sigma neu rechnen, 0 =
 * Vorgabe 50 (54abdfce, Bildvergleich Sketch-Radius ↔ Sigma). Geht nur mit einem Hintergrundbild,
 * das ab 0.2.96 in LiLaunch gesetzt wurde; das Ergebnis steht im Logcat.
 *
 *     adb shell am broadcast -a io.github.veritasx1.lilaunch.DEBUG_FOLDER --ez backdroplog true
 *
 * Loggt für jede Fläche mit Ausschnitt der Fassung (Tag LiLaunchBackdrop) Zoom-Stand, Bildschirm-
 * Matrix und Bildgröße, sobald sich etwas ändert (Michelle 0.2.101: Menüplatte mit Maßstab 1,0).
 *
 *     adb shell am broadcast -a io.github.veritasx1.lilaunch.DEBUG_FOLDER --ez bottom true
 *
 * Setzt den ersten Ordner der sichtbaren Seite auf den ersten freien Platz der untersten Reihe,
 * z. B. um zu prüfen, ob der Name beim Umbenennen über der Tastatur bleibt.
 *
 *     adb shell am broadcast -a io.github.veritasx1.lilaunch.DEBUG_FOLDER --ei focusloss <ms>
 *
 * Ruft nach <ms> denselben Abbruch auf wie ein echter Fokusverlust (Karte 53d904b7) – so lässt
 * sich ein hängendes Ziehen prüfen, ohne die Mitteilungsleiste zu öffnen.
 *
 *     adb shell am broadcast -a io.github.veritasx1.lilaunch.DEBUG_FOLDER --es a11yremove "<Name>"
 *
 * Löst im Wackelmodus die Bedienungshilfe-Aktion „Entfernen“ am Symbol mit diesem Namen aus, wie
 * ein Bildschirmleser es täte (Karte 926fb979); das Ergebnis steht im Logcat.
 *
 *     adb shell "am broadcast -a io.github.veritasx1.lilaunch.DEBUG_FOLDER --es a11yaction 'Digitaluhr|Größe anpassen'"
 *
 * Den ganzen Befehl in doppelte, den Wert in einfache Anführungszeichen setzen – sonst trennt die
 * Geräte-Shell am „|“ (Michelle 0.2.140). Löst eine beliebige Bedienungshilfe-Aktion (Beschriftung
 * wie TalkBack sie ansagt, am moto g84 z. B. „Größe anpassen“) am ersten Element dieses Namens auf
 * der sichtbaren Seite oder im Dock aus – ohne
 * TalkBack (36df8ebd); Logcat nennt das Ergebnis oder die vorhandenen Elemente bzw. Aktionen.
 *
 *     adb shell am broadcast -a io.github.veritasx1.lilaunch.DEBUG_FOLDER --es shuffle <lock|hourly|daily|off|next>
 *
 * Foto-Shuffle ohne Fotoauswähler prüfen (ec34e814, Michelle 0.2.86): Testbilder vorher mit
 * adb push nach /data/local/tmp und per run-as nach no_backup/shuffle kopieren; „next“ setzt das
 * nächste Foto sofort, die anderen Werte stellen die Häufigkeit ein.
 */
class DebugFolder(private val launcher: Launcher) {

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.hasExtra(EXTRA_SURFACES)) {
                LiWallpaper.debugSurfacesOff = intent.getIntExtra(EXTRA_SURFACES, 1) == 0
                (launcher as? LawnchairLauncher)?.invalidateWallpaperSurfaces()
                Log.d(TAG, "Dock/Ordnerplatten mit Ausschnitt: ${!LiWallpaper.debugSurfacesOff}")
            }
            if (intent.hasExtra(EXTRA_SIGMA)) {
                val sigma = intent.getFloatExtra(EXTRA_SIGMA, 0f)
                val appContext = context.applicationContext
                com.android.launcher3.util.Executors.UI_HELPER_EXECUTOR.execute {
                    val done = LiWallpaper.debugSetSigma(appContext, sigma)
                    launcher.runOnUiThread { (launcher as? LawnchairLauncher)?.invalidateWallpaperSurfaces() }
                    Log.d(TAG, "Fassung Sigma ${if (sigma > 0f) sigma else 50f} dp: ${if (done) "neu gerechnet" else "keine Quelle (Bild vor 0.2.96 gesetzt?)"}")
                }
            }
            if (intent.hasExtra(EXTRA_SHEET)) {
                // Nur zum Prüfen (5bcd0bf6): Blätter ohne Tippen auf Koordinaten öffnen
                val l = launcher as? LawnchairLauncher
                when (val which = intent.getStringExtra(EXTRA_SHEET)) {
                    "anpassen" -> l?.let { app.lawnchair.jiggle.CustomizeSheet(it).show() }
                    "widgets" -> l?.let { app.lawnchair.jiggle.WidgetGallery(it).show() }
                    "hinweis" -> app.lawnchair.ui.CupertinoAlert(launcher).show(
                        "Testhinweis",
                        "Nur zum Prüfen des Glases, keine Aktion.",
                        listOf(app.lawnchair.ui.CupertinoAlert.Action("OK") {}),
                    )
                    // Michelle 0.2.134 (b3a754d4): Aktionsblatt, Popover und Textfeld ohne Umweg prüfen;
                    // keine der Aktionen tut etwas
                    "aktionen", "popover" -> {
                        val actions = listOf(
                            app.lawnchair.ui.CupertinoAlert.Action("Erste Aktion") {},
                            app.lawnchair.ui.CupertinoAlert.Action("Zweite Aktion") {},
                            app.lawnchair.ui.CupertinoAlert.Action("Löschen", destructive = true) {},
                        )
                        // Gedachter Knopf oben rechts wie im Kit-Beispiel (12740:35185): 44 × 44 bei y 62, 16 vom Rand
                        val anchor = if (which == "popover") {
                            val d = launcher.resources.displayMetrics.density
                            val w = launcher.resources.displayMetrics.widthPixels
                            android.graphics.Rect(w - (60 * d).toInt(), (62 * d).toInt(), w - (16 * d).toInt(), (106 * d).toInt())
                        } else {
                            null
                        }
                        app.lawnchair.ui.CupertinoActionSheet(launcher).show("Testblatt", actions, anchorOnScreen = anchor)
                    }
                    "eingabe" -> app.lawnchair.ui.CupertinoAlert(launcher).show(
                        "Testeingabe",
                        "„OK“ erst mit Text aktiv, keine Aktion.",
                        listOf(app.lawnchair.ui.CupertinoAlert.Action.withText("OK") {}),
                        textField = app.lawnchair.ui.CupertinoAlert.TextFieldSpec(hint = "Platzhalter", isValid = { it.isNotBlank() }),
                    )
                    else -> Log.d(TAG, "Blatt unbekannt: $which (anpassen|widgets|hinweis|aktionen|popover|eingabe)")
                }
            }
            if (intent.hasExtra(EXTRA_GLAS_SIGMA)) {
                val sigma = intent.getFloatExtra(EXTRA_GLAS_SIGMA, 0f)
                val appContext = context.applicationContext
                com.android.launcher3.util.Executors.UI_HELPER_EXECUTOR.execute {
                    val done = LiWallpaper.debugSetGlassSigma(appContext, sigma)
                    launcher.runOnUiThread { (launcher as? LawnchairLauncher)?.invalidateWallpaperSurfaces() }
                    Log.d(TAG, "Glas-Fassung Sigma ${if (sigma > 0f) sigma else 20f} dp: ${if (done) "neu gerechnet" else "keine Quelle"}")
                }
            }
            // σ je Glasstufe (Michelle 23.10.: Ordner/Small 1, Medium/Large ≈ 2,7, Dock ≈ 0,5), Grund bleibt
            for ((extra, frost) in listOf(EXTRA_SIGMA_DOCK to 3f, EXTRA_SIGMA_KLEIN to 6f, EXTRA_SIGMA_GROSS to 16f)) {
                if (!intent.hasExtra(extra)) continue
                val sigma = intent.getFloatExtra(extra, -1f)
                val appContext = context.applicationContext
                com.android.launcher3.util.Executors.UI_HELPER_EXECUTOR.execute {
                    val done = LiWallpaper.debugSetStufenSigma(appContext, frost, sigma)
                    launcher.runOnUiThread { (launcher as? LawnchairLauncher)?.invalidateWallpaperSurfaces() }
                    Log.d(TAG, "Glasstufe Frost $frost: σ ${if (sigma > 0f) sigma else "Werk"} dp: ${if (done) "neu gerechnet" else "keine Quelle"}")
                }
            }
            if (intent.hasExtra(EXTRA_GLAS_REGLER)) {
                // Glas-Regler „Klar … Getönt“ (9a3df121): 0 = klar, 0,5 = Kyant, 1 = getönt; Fassungen neu
                val wert = intent.getFloatExtra(EXTRA_GLAS_REGLER, 0.5f)
                val appContext = context.applicationContext
                com.android.launcher3.util.Executors.UI_HELPER_EXECUTOR.execute {
                    val done = LiWallpaper.glasReglerSetzen(appContext, wert)
                    launcher.runOnUiThread { (launcher as? LawnchairLauncher)?.invalidateWallpaperSurfaces() }
                    Log.d(TAG, "Glas-Regler $wert: ${if (done) "neu gerechnet" else "keine Quelle"}")
                }
            }
            if (intent.hasExtra(EXTRA_LINSE) || intent.hasExtra(EXTRA_STAERKE) || intent.hasExtra(EXTRA_INNEN) ||
                intent.hasExtra(EXTRA_WOELBUNG) || intent.hasExtra(EXTRA_FARBSAUM) || intent.hasExtra(EXTRA_LINSE_ANTEIL) ||
                intent.hasExtra(EXTRA_FLAECHEN_GLANZ) || intent.hasExtra(EXTRA_RAND_GLANZ) ||
                intent.hasExtra(EXTRA_FUELLUNG) || intent.hasExtra(EXTRA_RADIAL) || intent.hasExtra(EXTRA_LUPE) ||
                intent.hasExtra(EXTRA_FUNKELN) || intent.hasExtra(EXTRA_GLANZLICHT) || intent.hasExtra(EXTRA_GLANZ_BUENDEL) || intent.hasExtra(EXTRA_SNELLIUS) || intent.hasExtra(EXTRA_GLAS_SAT) || intent.hasExtra(EXTRA_INNENGLANZ) || intent.hasExtra(EXTRA_RAND_EXPO) || intent.hasExtra(EXTRA_LINSENKURVE) || intent.hasExtra(EXTRA_BAND_PT) || intent.hasExtra(EXTRA_BAND_ANTEIL) || intent.hasExtra(EXTRA_ECKFORM) || intent.hasExtra(EXTRA_BAND_FROST) || intent.hasExtra(EXTRA_BAND_FLACH) || intent.hasExtra(EXTRA_SAUM_AUS) || intent.hasExtra(EXTRA_FINGER_STAERKE) || intent.hasExtra(EXTRA_FINGER_X) || intent.hasExtra(EXTRA_FINGER_Y) || intent.hasExtra(EXTRA_STAERKE_ZU_FASE) ||
                intent.hasExtra(EXTRA_KANTE) || intent.hasExtra(EXTRA_RANDLINIE) || intent.hasExtra(EXTRA_KYANT)
            ) {
                // Kyants Glas (Olaf 23.10.) gegen die Kit-Eichung: --ez kyant true (ab Werk aus bis zu Olafs Abnahme)
                if (intent.hasExtra(EXTRA_KYANT)) {
                    li.material.LiGlas.kyant = intent.getBooleanExtra(EXTRA_KYANT, false)
                    // große Flächen nach iOS 27 nur leicht unscharf: Fassungen zum Glasweg neu rechnen
                    val appContext = context.applicationContext
                    com.android.launcher3.util.Executors.UI_HELPER_EXECUTOR.execute {
                        LiWallpaper.glasNeuRechnen(appContext)
                        launcher.runOnUiThread { (launcher as? LawnchairLauncher)?.invalidateWallpaperSurfaces() }
                    }
                }
                // Nur zum Eichen gegen das iPhone (Michelle 21.10.): Linsenbreite/-stärke in dp, 0 = Stufe
                if (intent.hasExtra(EXTRA_LINSE)) li.material.LiGlas.debugLinseDp = intent.getFloatExtra(EXTRA_LINSE, 0f)
                if (intent.hasExtra(EXTRA_STAERKE)) li.material.LiGlas.debugStaerkeDp = intent.getFloatExtra(EXTRA_STAERKE, 0f)
                if (intent.hasExtra(EXTRA_INNEN)) li.material.LiGlas.debugInnen = intent.getBooleanExtra(EXTRA_INNEN, false)
                if (intent.hasExtra(EXTRA_WOELBUNG)) li.material.LiGlas.debugWoelbung = intent.getFloatExtra(EXTRA_WOELBUNG, -1f)
                if (intent.hasExtra(EXTRA_FARBSAUM)) li.material.LiGlas.debugFarbsaum = intent.getFloatExtra(EXTRA_FARBSAUM, -1f)
                if (intent.hasExtra(EXTRA_LINSE_ANTEIL)) li.material.LiGlas.debugLinseAnteil = intent.getFloatExtra(EXTRA_LINSE_ANTEIL, -1f)
                if (intent.hasExtra(EXTRA_FLAECHEN_GLANZ)) li.material.LiGlas.debugFlaechenGlanz = intent.getFloatExtra(EXTRA_FLAECHEN_GLANZ, -1f)
                if (intent.hasExtra(EXTRA_RAND_GLANZ)) li.material.LiGlas.debugRandGlanz = intent.getFloatExtra(EXTRA_RAND_GLANZ, -1f)
                if (intent.hasExtra(EXTRA_FUELLUNG)) li.material.LiGlas.debugFuellung = intent.getFloatExtra(EXTRA_FUELLUNG, -1f)
                if (intent.hasExtra(EXTRA_RADIAL)) li.material.LiGlas.debugRadial = intent.getFloatExtra(EXTRA_RADIAL, -1f)
                if (intent.hasExtra(EXTRA_LUPE)) li.material.LiGlas.debugLupe = intent.getFloatExtra(EXTRA_LUPE, -1f)
                if (intent.hasExtra(EXTRA_FUNKELN)) li.material.LiGlas.debugFunkeln = intent.getFloatExtra(EXTRA_FUNKELN, -1f)
                if (intent.hasExtra(EXTRA_GLANZLICHT)) li.material.LiGlas.debugGlanzlicht = intent.getFloatExtra(EXTRA_GLANZLICHT, -1f)
                if (intent.hasExtra(EXTRA_GLANZ_BUENDEL)) li.material.LiGlas.debugGlanzBuendel = intent.getFloatExtra(EXTRA_GLANZ_BUENDEL, -1f)
                if (intent.hasExtra(EXTRA_SNELLIUS)) li.material.LiGlas.debugSnellius = intent.getFloatExtra(EXTRA_SNELLIUS, -1f)
                if (intent.hasExtra(EXTRA_GLAS_SAT)) li.material.LiGlas.debugSaettigung = intent.getFloatExtra(EXTRA_GLAS_SAT, -1f)
                if (intent.hasExtra(EXTRA_INNENGLANZ)) li.material.LiGlas.debugInnenglanz = intent.getFloatExtra(EXTRA_INNENGLANZ, -1f)
                if (intent.hasExtra(EXTRA_RAND_EXPO)) li.material.LiGlas.debugRandExpo = intent.getFloatExtra(EXTRA_RAND_EXPO, -1f)
                // Blender-Kurve (Olaf 23.10., Tafel 5): 0 = aus, 1 = an, < 0 = Werk; Band in pt; Ecken-Superellipse n
                if (intent.hasExtra(EXTRA_LINSENKURVE)) li.material.LiGlas.debugLinsenkurve = intent.getFloatExtra(EXTRA_LINSENKURVE, -1f)
                if (intent.hasExtra(EXTRA_BAND_PT)) li.material.LiGlas.debugBandPt = intent.getFloatExtra(EXTRA_BAND_PT, -1f)
                if (intent.hasExtra(EXTRA_BAND_ANTEIL)) li.material.LiGlas.debugBandAnteil = intent.getFloatExtra(EXTRA_BAND_ANTEIL, -1f)
                if (intent.hasExtra(EXTRA_ECKFORM)) li.material.LiGlas.debugEckform = intent.getFloatExtra(EXTRA_ECKFORM, -1f)
                // Rand-Artefakte der Kurve (Michelle 0.2.227): Frost-Faktor × Versatz, flach unter t pt, Saum aus unter t pt
                if (intent.hasExtra(EXTRA_BAND_FROST)) li.material.LiGlas.debugBandFrost = intent.getFloatExtra(EXTRA_BAND_FROST, -1f)
                if (intent.hasExtra(EXTRA_BAND_FLACH)) li.material.LiGlas.debugBandFlach = intent.getFloatExtra(EXTRA_BAND_FLACH, -1f)
                if (intent.hasExtra(EXTRA_SAUM_AUS)) li.material.LiGlas.debugSaumAus = intent.getFloatExtra(EXTRA_SAUM_AUS, -1f)
                if (intent.hasExtra(EXTRA_FINGER_STAERKE)) li.material.LiGlas.debugFingerStaerke = intent.getFloatExtra(EXTRA_FINGER_STAERKE, -1f)
                if (intent.hasExtra(EXTRA_FINGER_X)) li.material.LiGlas.debugFingerX = intent.getFloatExtra(EXTRA_FINGER_X, 0.5f)
                if (intent.hasExtra(EXTRA_FINGER_Y)) li.material.LiGlas.debugFingerY = intent.getFloatExtra(EXTRA_FINGER_Y, 0.5f)
                if (intent.hasExtra(EXTRA_STAERKE_ZU_FASE)) li.material.LiGlas.debugStaerkeZuFase = intent.getFloatExtra(EXTRA_STAERKE_ZU_FASE, -1f)
                if (intent.hasExtra(EXTRA_KANTE)) li.material.LiGlas.debugKante = intent.getFloatExtra(EXTRA_KANTE, -1f)
                if (intent.hasExtra(EXTRA_RANDLINIE)) li.material.LiGlas.debugRandlinie = intent.getFloatExtra(EXTRA_RANDLINIE, -1f)
                (launcher as? LawnchairLauncher)?.invalidateWallpaperSurfaces()
                Log.d(TAG, "Linse ${li.material.LiGlas.debugLinseDp} dp, Stärke ${li.material.LiGlas.debugStaerkeDp} dp (0 = Stufe), innen ${li.material.LiGlas.debugInnen}, Wölbung ${li.material.LiGlas.debugWoelbung} (< 0 = Stufe)")
            }
            if (intent.hasExtra(EXTRA_MUSTERSEITE)) {
                // Alle Glas-Varianten nebeneinander (7c528076); Tippen schließt
                val an = intent.getBooleanExtra(EXTRA_MUSTERSEITE, true)
                launcher.runOnUiThread { (launcher as? LawnchairLauncher)?.let { GlasMusterseite.zeigen(it, an) } }
                Log.d(TAG, "Glas-Musterseite: $an")
            }
            if (intent.hasExtra(EXTRA_SCHATTEN)) {
                // Nur zum Prüfen (b3a754d4, helle Kapsel am Popover 0.2.136): Glasschatten aus/an
                app.lawnchair.ui.glassShadowOff = !intent.getBooleanExtra(EXTRA_SCHATTEN, true)
                Log.d(TAG, "Glasschatten: ${!app.lawnchair.ui.glassShadowOff}")
            }
            if (intent.hasExtra(EXTRA_GLAS)) {
                li.material.LiGlas.aus = !intent.getBooleanExtra(EXTRA_GLAS, true)
                (launcher as? LawnchairLauncher)?.invalidateWallpaperSurfaces()
                Log.d(TAG, "Liquid Glass: ${li.material.LiGlas.moeglich()}")
            }
            if (intent.hasExtra(EXTRA_ORDNER_SAT) || intent.hasExtra(EXTRA_ORDNER_HELL)) {
                // Geschlossener Ordner eichen (f4de4c32): Sättigung und Helligkeit des Ausschnitts
                // (< 0 = Variante ORDNER, 7c528076)
                app.lawnchair.wallpaper.LiGlasFlaeche.debugOrdnerSaettigung =
                    intent.getFloatExtra(EXTRA_ORDNER_SAT, app.lawnchair.wallpaper.LiGlasFlaeche.debugOrdnerSaettigung)
                app.lawnchair.wallpaper.LiGlasFlaeche.debugOrdnerHelligkeit =
                    intent.getFloatExtra(EXTRA_ORDNER_HELL, app.lawnchair.wallpaper.LiGlasFlaeche.debugOrdnerHelligkeit)
                (launcher as? LawnchairLauncher)?.invalidateWallpaperSurfaces()
                Log.d(TAG, "Ordner: Sättigung ${app.lawnchair.wallpaper.LiGlasFlaeche.debugOrdnerSaettigung}, " +
                    "Helligkeit ${app.lawnchair.wallpaper.LiGlasFlaeche.debugOrdnerHelligkeit} (< 0 = Variante)")
            }
            if (intent.hasExtra(EXTRA_ORDNER_LINSE)) {
                com.android.launcher3.folder.Folder.sGlassOwnBackdrop = intent.getBooleanExtra(EXTRA_ORDNER_LINSE, false)
                Log.d(TAG, "Offener Ordner mit eigener Tapeten-Linse: ${com.android.launcher3.folder.Folder.sGlassOwnBackdrop}")
            }
            if (intent.hasExtra(EXTRA_WIDGET_TOENUNG) || intent.hasExtra(EXTRA_WIDGET_KONTRAST) || intent.hasExtra(EXTRA_WIDGET_DECKEL)) {
                app.lawnchair.wallpaper.LiGlasFlaeche.debugWidgetTint =
                    intent.getFloatExtra(EXTRA_WIDGET_TOENUNG, app.lawnchair.wallpaper.LiGlasFlaeche.debugWidgetTint)
                app.lawnchair.wallpaper.LiGlasFlaeche.debugWidgetKontrast =
                    intent.getFloatExtra(EXTRA_WIDGET_KONTRAST, app.lawnchair.wallpaper.LiGlasFlaeche.debugWidgetKontrast)
                app.lawnchair.wallpaper.LiGlasFlaeche.debugWidgetDeckel =
                    intent.getFloatExtra(EXTRA_WIDGET_DECKEL, app.lawnchair.wallpaper.LiGlasFlaeche.debugWidgetDeckel)
                launcher.workspace.mapOverItems { _, view ->
                    view.background?.invalidateSelf()
                    view.invalidate()
                    false
                }
                Log.d(TAG, "Widget: Tönung ${app.lawnchair.wallpaper.LiGlasFlaeche.debugWidgetTint}, " +
                    "Kontrast ${app.lawnchair.wallpaper.LiGlasFlaeche.debugWidgetKontrast}, Deckel ${app.lawnchair.wallpaper.LiGlasFlaeche.debugWidgetDeckel} (< 0 = Standard)")
            }
            if (intent.hasExtra(EXTRA_ORDNER_STUFEN)) {
                com.android.quickstep.util.BaseDepthController.sDebugFolderBlurSteps = intent.getIntExtra(EXTRA_ORDNER_STUFEN, 0)
                Log.d(TAG, "Ordner-Unschärfe in ${com.android.quickstep.util.BaseDepthController.sDebugFolderBlurSteps} Stufen (≤ 0 = 12)")
            }
            if (intent.hasExtra(EXTRA_NEIGUNG) || intent.hasExtra(EXTRA_NEIGUNG_MAX) || intent.hasExtra(EXTRA_PARALLAX)) {
                // Bewegungspaket (9030f59b): Glanz folgt der Neigung; Größte Drehung in Grad
                app.lawnchair.wallpaper.LiNeigung.enabled = intent.getBooleanExtra(EXTRA_NEIGUNG, app.lawnchair.wallpaper.LiNeigung.enabled)
                if (intent.hasExtra(EXTRA_PARALLAX)) {
                    val dp = intent.getFloatExtra(EXTRA_PARALLAX, 6f)
                    app.lawnchair.wallpaper.LiNeigung.parallaxDp = kotlin.math.abs(dp)
                    app.lawnchair.wallpaper.LiNeigung.parallaxRichtung = if (dp < 0f) -1f else 1f
                }
                if (intent.hasExtra(EXTRA_NEIGUNG_MAX)) {
                    app.lawnchair.wallpaper.LiNeigung.maxDrehung = Math.toRadians(intent.getFloatExtra(EXTRA_NEIGUNG_MAX, 20f).toDouble()).toFloat()
                }
                (launcher as? LawnchairLauncher)?.neigung?.let {
                    it.stop()
                    if (app.lawnchair.wallpaper.LiNeigung.enabled) it.start()
                }
                Log.d(TAG, "Neigung: ${app.lawnchair.wallpaper.LiNeigung.enabled}, max ${Math.toDegrees(app.lawnchair.wallpaper.LiNeigung.maxDrehung.toDouble())}°")
            }
            if (intent.hasExtra(EXTRA_VERSCHUB)) {
                // Gummiband prüfen (1f1d6ac8): Startseite steht verschoben, das Glas muss die Tapete an der
                // neuen Stelle zeigen – mit --ez muster true bleiben die Streifen am Bildschirm stehen
                com.android.launcher3.Workspace.sDebugVerschubPx = intent.getFloatExtra(EXTRA_VERSCHUB, 0f)
                launcher.workspace.invalidate()
                Log.d(TAG, "Verschiebung: ${com.android.launcher3.Workspace.sDebugVerschubPx} px")
            }
            if (intent.hasExtra(EXTRA_MUSTER)) {
                LiWallpaper.debugMuster = intent.getBooleanExtra(EXTRA_MUSTER, false)
                (launcher as? LawnchairLauncher)?.invalidateWallpaperSurfaces()
                launcher.dragLayer?.invalidate()
                Log.d(TAG, "Messmuster: ${LiWallpaper.debugMuster}")
            }
            if (intent.hasExtra(EXTRA_BACKDROP_LOG)) {
                LiWallpaper.debugBackdropLog = intent.getBooleanExtra(EXTRA_BACKDROP_LOG, false)
                (launcher as? LawnchairLauncher)?.invalidateWallpaperSurfaces()
                Log.d(TAG, "Backdrop-Log: ${LiWallpaper.debugBackdropLog}, ${LiWallpaper.debugZoomState()}")
            }
            if (intent.getBooleanExtra(EXTRA_BOTTOM, false)) moveFolderToBottomRow()
            intent.getStringExtra(EXTRA_SHUFFLE)?.let { value ->
                val appContext = context.applicationContext
                com.android.launcher3.util.Executors.UI_HELPER_EXECUTOR.execute {
                    if (value == "next") {
                        app.lawnchair.wallpaper.LiShuffle.advance(appContext)
                    } else {
                        app.lawnchair.preferences.PreferenceManager.getInstance(appContext).lilaunchShuffleMode.set(value)
                    }
                    Log.d(TAG, "Foto-Shuffle: $value, Fotos ${app.lawnchair.wallpaper.LiShuffle.photos(appContext).size}")
                }
            }
            intent.getStringExtra(EXTRA_A11Y_REMOVE)?.let { name ->
                val result = (launcher as? LawnchairLauncher)?.jiggleMode?.debugPerformRemoveAction(name)
                Log.d(TAG, "Bedienungshilfe-Aktion: $result")
            }
            intent.getStringExtra(EXTRA_A11Y_ACTION)?.let { spec ->
                Log.d(TAG, "Bedienungshilfe-Aktion: ${performA11yAction(spec)}")
            }
            if (intent.hasExtra(EXTRA_FOCUS_LOSS)) {
                val delay = intent.getIntExtra(EXTRA_FOCUS_LOSS, 0).toLong().coerceAtLeast(0)
                launcher.dragLayer.postDelayed({
                    Log.d(TAG, "Fokusverlust nachgestellt, Ziehen läuft: ${launcher.dragController.isDragging}")
                    (launcher as? LawnchairLauncher)?.cancelDragOnFocusLoss()
                }, delay)
            }
            if (!intent.hasExtra(EXTRA_MODE)) return
            val mode = intent.getIntExtra(EXTRA_MODE, BaseDepthController.FOLDER_BLUR_NORMAL)
                .coerceIn(BaseDepthController.FOLDER_BLUR_NORMAL, BaseDepthController.FOLDER_BLUR_WINDOW_LATE)
            BaseDepthController.sDebugFolderBlurMode = mode
            Log.d(TAG, "Ordner-Unschärfe Modus $mode")
        }
    }

    private var registered = false

    /** „Name|Aktion“: Aktion mit dieser Beschriftung am ersten passenden Element (Seite, dann Dock). */
    private fun performA11yAction(spec: String): String {
        val name = spec.substringBefore('|').trim()
        val actionName = spec.substringAfter('|', "").trim()
        val workspace = launcher.workspace
        // Hotseat ist hier nicht als CellLayout typisiert – beide ausdrücklich casten
        val layouts = listOfNotNull<CellLayout>(workspace.getPageAt(workspace.currentPage) as? CellLayout, launcher.hotseat as? CellLayout)
        val views = layouts.flatMap { layout ->
            val children = layout.shortcutsAndWidgets
            (0 until children.childCount).map { children.getChildAt(it) }
        }
        val view = views.firstOrNull { a11yLabel(it).equals(name, ignoreCase = true) }
            ?: return "kein Element „$name“ (sichtbar: ${views.joinToString { "„${a11yLabel(it)}“" }})"
        val info = view.createAccessibilityNodeInfo()
        val action = info.actionList.firstOrNull { it.label?.toString().equals(actionName, ignoreCase = true) }
            ?: return "keine Aktion „$actionName“ an „$name“ (vorhanden: ${info.actionList.mapNotNull { it.label }.joinToString { "„$it“" }})"
        return "„$actionName“ an „$name“: ${view.performAccessibilityAction(action.id, null)}"
    }

    private fun a11yLabel(view: android.view.View): String =
        ((view as? android.widget.TextView)?.text ?: view.contentDescription
            ?: (view.tag as? com.android.launcher3.model.data.ItemInfo)?.title)?.toString().orEmpty()

    private fun moveFolderToBottomRow() {
        val workspace = launcher.workspace
        val page = workspace.getPageAt(workspace.currentPage) as? CellLayout ?: return
        val children = page.shortcutsAndWidgets
        val folder = (0 until children.childCount).map { children.getChildAt(it) }
            .firstOrNull { it is FolderIcon } as? FolderIcon
        if (folder == null) {
            Log.w(TAG, "Kein Ordner auf der sichtbaren Seite")
            return
        }
        val info = folder.folder.info
        val row = page.countY - 1
        if (info.cellY == row) {
            Log.d(TAG, "Ordner „${info.title}“ liegt schon in der untersten Reihe")
            return
        }
        val column = (0 until page.countX).firstOrNull { !page.isOccupied(it, row) }
        if (column == null) {
            Log.w(TAG, "Unterste Reihe ist voll")
            return
        }
        launcher.modelWriter.moveItemInDatabase(
            info, info.container, info.screenId, column, row,
        )
        launcher.model.forceReload()
        Log.d(TAG, "Ordner „${info.title}“ nach Spalte $column, Reihe $row")
    }

    fun register() {
        if (!BuildConfig.DEBUG || registered) return
        // Exportiert, damit adb (Shell) senden kann – gibt es nur im Debug-Build. Nur mit DUMP, das
        // hat die Shell, aber keine normale App (6b933ebd, Richard/Michelle 21.10.)
        ContextCompat.registerReceiver(
            launcher, receiver, IntentFilter(ACTION), android.Manifest.permission.DUMP, null, ContextCompat.RECEIVER_EXPORTED,
        )
        registered = true
    }

    fun unregister() {
        if (!registered) return
        launcher.unregisterReceiver(receiver)
        registered = false
    }

    private companion object {
        const val TAG = "LiLaunchDebugFolder"
        const val ACTION = "io.github.veritasx1.lilaunch.DEBUG_FOLDER"
        const val EXTRA_MODE = "mode"
        const val EXTRA_SURFACES = "surfaces"
        const val EXTRA_BOTTOM = "bottom"
        const val EXTRA_FOCUS_LOSS = "focusloss"
        const val EXTRA_A11Y_REMOVE = "a11yremove"
        const val EXTRA_A11Y_ACTION = "a11yaction"
        const val EXTRA_SHUFFLE = "shuffle"
        const val EXTRA_SIGMA = "sigma"
        const val EXTRA_BACKDROP_LOG = "backdroplog"
        const val EXTRA_GLAS = "glas"
        const val EXTRA_SCHATTEN = "schatten"
        const val EXTRA_GLAS_SIGMA = "glassigma"
        const val EXTRA_SIGMA_DOCK = "sigmadock"
        const val EXTRA_SIGMA_KLEIN = "sigmaklein"
        const val EXTRA_SIGMA_GROSS = "sigmagross"
        const val EXTRA_LINSE = "linse"
        const val EXTRA_STAERKE = "staerke"
        const val EXTRA_INNEN = "innen"
        const val EXTRA_MUSTER = "muster"
        const val EXTRA_VERSCHUB = "verschub"
        const val EXTRA_WOELBUNG = "woelbung"
        const val EXTRA_FARBSAUM = "farbsaum"
        const val EXTRA_LINSE_ANTEIL = "linseanteil"
        const val EXTRA_FLAECHEN_GLANZ = "flaechenglanz"
        const val EXTRA_RAND_GLANZ = "randglanz"
        const val EXTRA_FUELLUNG = "fuellung"
        const val EXTRA_RADIAL = "radial"
        const val EXTRA_LUPE = "lupe"
        const val EXTRA_FUNKELN = "funkeln"
        const val EXTRA_GLANZLICHT = "glanzlicht"
        const val EXTRA_GLANZ_BUENDEL = "glanzbuendel"
        const val EXTRA_SNELLIUS = "snellius"
        const val EXTRA_GLAS_SAT = "glassat"
        const val EXTRA_KYANT = "kyant"
        const val EXTRA_GLAS_REGLER = "glasregler"
        const val EXTRA_INNENGLANZ = "innenglanz"
        const val EXTRA_MUSTERSEITE = "musterseite"
        const val EXTRA_RAND_EXPO = "randexpo"
        const val EXTRA_LINSENKURVE = "linsenkurve"
        const val EXTRA_BAND_PT = "bandpt"
        const val EXTRA_BAND_ANTEIL = "bandanteil"
        const val EXTRA_ECKFORM = "eckform"
        const val EXTRA_BAND_FROST = "bandfrost"
        const val EXTRA_BAND_FLACH = "bandflach"
        const val EXTRA_SAUM_AUS = "saumaus"
        const val EXTRA_FINGER_STAERKE = "fingerstaerke"
        const val EXTRA_FINGER_X = "fingerx"
        const val EXTRA_FINGER_Y = "fingery"
        const val EXTRA_STAERKE_ZU_FASE = "staerkezufase"
        const val EXTRA_KANTE = "kante"
        const val EXTRA_RANDLINIE = "randlinie"
        const val EXTRA_WIDGET_TOENUNG = "widgettoenung"
        const val EXTRA_WIDGET_KONTRAST = "widgetkontrast"
        const val EXTRA_WIDGET_DECKEL = "widgetdeckel"
        const val EXTRA_ORDNER_STUFEN = "ordnerstufen"
        const val EXTRA_NEIGUNG = "neigung"
        const val EXTRA_NEIGUNG_MAX = "neigungmax"
        const val EXTRA_PARALLAX = "parallax"
        const val EXTRA_ORDNER_SAT = "ordnersat"
        const val EXTRA_ORDNER_HELL = "ordnerhell"
        const val EXTRA_ORDNER_LINSE = "ordnerlinse"
        const val EXTRA_SHEET = "blatt"
    }
}
