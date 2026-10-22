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
 * sichtbar ist ([start]/[stop]), und nie bei „Animationen entfernen“. Ab Werk aus, bis die Werte am iPhone
 * gemessen sind; Messschalter DEBUG_FOLDER --ez neigung true.
 *
 * [onChange] wird höchstens alle [MIN_ABSTAND_MS] und nur bei spürbarer Änderung gerufen, damit die
 * Glasflächen nicht dauernd neu zeichnen (Akku).
 */
class LiNeigung(private val context: Context, private val onChange: () -> Unit) : SensorEventListener {

    private val sensors = context.getSystemService(SensorManager::class.java)
    private var running = false
    private var gefiltert = 0f
    private var letzteZeit = 0L
    private var letzteMeldung = 0L
    private var gemeldet = 0f

    fun start() {
        if (running || !enabled || !ValueAnimator.areAnimatorsEnabled()) return
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        running = sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        letzteZeit = 0L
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
    }

    override fun onSensorChanged(event: SensorEvent) {
        // Seitliche Neigung: x-Anteil der Schwerkraft (−1 … 1), im Hochformat links/rechts
        val roh = (event.values[0] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
        val jetzt = SystemClock.uptimeMillis()
        val dt = if (letzteZeit == 0L) 0L else jetzt - letzteZeit
        letzteZeit = jetzt
        val k = if (dt == 0L) 1f else (1f - exp(-dt / TAU_MS)).toFloat()
        gefiltert += (roh - gefiltert) * k
        val drehung = -gefiltert * maxDrehung
        if (abs(drehung - gemeldet) < MIN_AENDERUNG || jetzt - letzteMeldung < MIN_ABSTAND_MS) return
        gemeldet = drehung
        letzteMeldung = jetzt
        LiGlas.lichtDrehung = drehung
        onChange()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        /** Messschalter: Neigung an/aus (ab Werk aus bis zur Eichung). */
        @JvmStatic
        @Volatile
        var enabled = false

        /** Größte Drehung der Lichtachse in Bogenmaß bei voller Seitenneigung (≈ 20°), Erstwert. */
        @JvmStatic
        @Volatile
        var maxDrehung = 0.35f

        private const val TAU_MS = 180.0
        private const val MIN_AENDERUNG = 0.01f
        private const val MIN_ABSTAND_MS = 33L
    }
}
