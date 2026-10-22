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

import android.animation.ValueAnimator
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.exp
import li.material.LiGlas

/**
 * LiLaunch (9030f59b, Olaf 22.10.): Neigung des Geräts aus dem Schwerkraftsensor, stark gedämpft, für
 * einen Glanz, der dem Licht dezent folgt wie bei echtem Glas. Läuft nur, solange der Startbildschirm
 * sichtbar ist ([start]/[stop]), und nie bei „Animationen entfernen“. Ab Werk an (Olaf 22.10.);
 * Messschalter DEBUG_FOLDER --ez neigung true, --ef neigungmax <Grad>, --ef parallax <dp> (negativ =
 * umgekehrte Richtung, 0 = aus). Parallaxe nur der Symbol-Ebene; Tapete und Dock stehen wie bei iOS.
 *
 * [onChange] wird höchstens alle [MIN_ABSTAND_MS] und nur bei spürbarer Änderung gerufen, damit die
 * Glasflächen nicht dauernd neu zeichnen (Akku).
 */
class LiNeigung(
    private val context: Context,
    private val onChange: () -> Unit,
    /** Parallaxe der Symbol-Ebene in px (x, y) gegen die stehende Tapete; Dock bleibt wie bei iOS stehen. */
    private val onParallax: (Float, Float) -> Unit = { _, _ -> },
) : SensorEventListener {

    private val sensors = context.getSystemService(SensorManager::class.java)
    private var running = false
    private var gefiltert = 0f
    private var letzteZeit = 0L
    private var letzteMeldung = 0L
    private var gemeldet = 0f

    // Parallaxe: schnelle Neigung minus langsam nachgeführte Grundhaltung (iOS reagiert auf Bewegung,
    // nicht auf die absolute Haltung)
    private var schnellX = 0f
    private var schnellY = 0f
    private var grundX = Float.NaN
    private var grundY = Float.NaN
    private var parallaxX = 0f
    private var parallaxY = 0f

    fun start() {
        if (running || !enabled || !ValueAnimator.areAnimatorsEnabled()) return
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        // Mit Parallaxe flüssiger abtasten (Symbole bewegen sich sichtbar), sonst sparsam
        val rate = if (parallaxDp > 0f) SensorManager.SENSOR_DELAY_GAME else SensorManager.SENSOR_DELAY_UI
        running = sensors.registerListener(this, sensor, rate)
        letzteZeit = 0L
        grundX = Float.NaN
        grundY = Float.NaN
    }

    fun stop() {
        if (!running) return
        sensors?.unregisterListener(this)
        running = false
        if (LiGlas.lichtDrehung != 0f) {
            LiGlas.lichtDrehung = 0f
            gefiltert = 0f
            gemeldet = 0f
            onChange()
        }
        if (parallaxX != 0f || parallaxY != 0f) {
            parallaxX = 0f
            parallaxY = 0f
            onParallax(0f, 0f)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        // Seitliche Neigung: x-Anteil der Schwerkraft (−1 … 1), im Hochformat links/rechts
        val roh = (event.values[0] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
        val jetzt = SystemClock.uptimeMillis()
        val dt = if (letzteZeit == 0L) 0L else jetzt - letzteZeit
        letzteZeit = jetzt
        val k = if (dt == 0L) 1f else (1f - exp(-dt / TAU_MS)).toFloat()
        gefiltert += (roh - gefiltert) * k
        if (parallaxDp > 0f) parallax(roh, (event.values[1] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f), dt)
        val drehung = -gefiltert * maxDrehung
        if (abs(drehung - gemeldet) < MIN_AENDERUNG || jetzt - letzteMeldung < MIN_ABSTAND_MS) return
        gemeldet = drehung
        letzteMeldung = jetzt
        LiGlas.lichtDrehung = drehung
        onChange()
    }

    private fun parallax(x: Float, y: Float, dt: Long) {
        if (grundX.isNaN()) {
            grundX = x
            grundY = y
            schnellX = x
            schnellY = y
        }
        val kSchnell = if (dt == 0L) 1f else (1f - exp(-dt / PARALLAX_TAU_MS)).toFloat()
        val kGrund = if (dt == 0L) 0f else (1f - exp(-dt / GRUND_TAU_MS)).toFloat()
        schnellX += (x - schnellX) * kSchnell
        schnellY += (y - schnellY) * kSchnell
        grundX += (x - grundX) * kGrund
        grundY += (y - grundY) * kGrund
        val dichte = context.resources.displayMetrics.density
        // Volle Auslenkung bei ≈ 30° Schwenk gegen die Grundhaltung (Erstwert, Michelle: ±6 / ±3,5 pt)
        val px = ((schnellX - grundX) / VOLL_BEI).coerceIn(-1f, 1f) * parallaxDp * dichte
        val py = ((schnellY - grundY) / VOLL_BEI).coerceIn(-1f, 1f) * parallaxDp * PARALLAX_Y_ANTEIL * dichte
        if (abs(px - parallaxX) < 0.5f && abs(py - parallaxY) < 0.5f) return
        parallaxX = px
        parallaxY = py
        onParallax(px * parallaxRichtung, py * parallaxRichtung)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        /** Neigung an/aus; ab Werk an seit Olafs Fühltest 22.10. („sieht gut aus“), Messschalter --ez neigung. */
        @JvmStatic
        @Volatile
        var enabled = true

        /** Größte Drehung der Lichtachse in Bogenmaß bei voller Seitenneigung (≈ 20°), Erstwert. */
        @JvmStatic
        @Volatile
        var maxDrehung = 0.35f

        /** Größte Parallaxe waagerecht in dp (Michelle 22.10. am iPhone: ±6 pt); 0 = aus. */
        @JvmStatic
        @Volatile
        var parallaxDp = 6f

        /** 1 oder −1: Richtung der Parallaxe (am iPhone noch nicht bestimmt). */
        @JvmStatic
        @Volatile
        var parallaxRichtung = 1f

        private const val PARALLAX_Y_ANTEIL = 3.5f / 6f
        private const val PARALLAX_TAU_MS = 60.0
        private const val GRUND_TAU_MS = 1500.0
        private const val VOLL_BEI = 0.5f
        private const val TAU_MS = 180.0
        private const val MIN_AENDERUNG = 0.01f
        private const val MIN_ABSTAND_MS = 33L
    }
}
