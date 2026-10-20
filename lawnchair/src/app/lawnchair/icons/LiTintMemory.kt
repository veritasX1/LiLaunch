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

package app.lawnchair.icons

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.wallpaper.LiWallpaper
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * LiLaunch: Symbol-Darstellung je Hintergrundbild wie iOS 18 (Karte 8bfd5d7b) – wechselt man das
 * Bild und wieder zurück, kommen Stil, Farbe und Sättigung dieses Bilds wieder. Schlüssel ist ein
 * Abdruck des Bildinhalts (Raster der unscharfen Fassung, vergröbert) – die Kennung des Systems taugt
 * nicht, Android vergibt bei jedem Setzen eine neue (Michelle 0.2.75: A id 35, erneut gesetzt id 37).
 * Gespeichert als „schlüssel=stil|farbton|sättigung;…“.
 */
object LiTintMemory {

    private const val MAX_ENTRIES = 12

    /** Schlüssel des Bilds, zu dem die aktuelle Darstellung gehört (zuletzt gemerkt/hergestellt). */
    @Volatile
    private var appliedKey: String? = null

    /**
     * Abgleich nach jedem Hintergrund-Abgleich: Hat das Bild gewechselt, die gemerkte Darstellung
     * herstellen, sonst die aktuelle für das neue Bild merken. Hängt bewusst nicht davon ab, ob
     * LiWallpaper eine neue Fassung meldet – SetWallpaperActivity legt sie schon selbst ab
     * (Michelle 0.2.77: zurück zu A zeigte die Darstellung von B).
     */
    fun sync(context: Context) {
        val id = wallpaperId(context) ?: return
        if (id == appliedKey) return
        if (!restore(context)) remember(context)
    }

    /** Merkt die aktuelle Darstellung für das aktuelle Hintergrundbild. */
    fun remember(context: Context) {
        val id = wallpaperId(context) ?: return
        appliedKey = id
        val prefs = PreferenceManager.getInstance(context)
        val entry = listOf(
            prefs.lilaunchIconStyle.get(),
            prefs.lilaunchIconTintHue.get().toString(),
            prefs.lilaunchIconTintSaturation.get().toString(),
        ).joinToString("|")
        val map = load(prefs).apply { remove(id); put(id, entry) }
        while (map.size > MAX_ENTRIES) map.remove(map.keys.first())
        prefs.lilaunchIconLooks.set(map.entries.joinToString(";") { "${it.key}=${it.value}" })
    }

    /** Stellt die gemerkte Darstellung des aktuellen Hintergrundbilds her; true, wenn es eine gab. */
    fun restore(context: Context): Boolean {
        val id = wallpaperId(context) ?: return false
        val prefs = PreferenceManager.getInstance(context)
        val parts = load(prefs)[id]?.split("|") ?: return false
        if (parts.size != 3) return false
        val hue = parts[1].toFloatOrNull() ?: return false
        val saturation = parts[2].toFloatOrNull() ?: return false
        appliedKey = id
        if (prefs.lilaunchIconStyle.get() == parts[0] &&
            prefs.lilaunchIconTintHue.get() == hue &&
            prefs.lilaunchIconTintSaturation.get() == saturation
        ) {
            return true
        }
        prefs.lilaunchIconTintHue.set(hue)
        prefs.lilaunchIconTintSaturation.set(saturation)
        prefs.lilaunchIconStyle.set(parts[0])
        return true
    }

    /** Ob für das aktuelle Hintergrundbild schon eine Darstellung gemerkt ist. */
    fun hasEntry(context: Context): Boolean {
        val id = wallpaperId(context) ?: return false
        return load(PreferenceManager.getInstance(context)).containsKey(id)
    }

    /**
     * Startfarbe für „Eingefärbt“ wie iOS 18: vorherrschende Farbe des Hintergrunds. Farbton als
     * nach Sättigung × Helligkeit gewichtetes Mittel auf dem Farbkreis, Sättigung gemittelt.
     */
    fun suggestTint(bitmap: Bitmap): Pair<Float, Float>? {
        val hsv = FloatArray(3)
        var x = 0.0
        var y = 0.0
        var weights = 0.0
        var saturation = 0.0
        val stepX = (bitmap.width / SAMPLES).coerceAtLeast(1)
        val stepY = (bitmap.height / SAMPLES).coerceAtLeast(1)
        for (py in 0 until bitmap.height step stepY) {
            for (px in 0 until bitmap.width step stepX) {
                Color.colorToHSV(bitmap.getPixel(px, py), hsv)
                val w = (hsv[1] * hsv[2]).toDouble()
                val rad = Math.toRadians(hsv[0].toDouble())
                x += cos(rad) * w
                y += sin(rad) * w
                weights += w
                saturation += hsv[1] * w
            }
        }
        if (weights < MIN_WEIGHT) return null
        val hue = ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
        val sat = (saturation / weights).toFloat().coerceIn(MIN_SATURATION, MAX_SATURATION)
        return hue to sat
    }

    private const val SAMPLES = 32
    private const val MIN_WEIGHT = 1.0
    private const val MIN_SATURATION = 0.35f
    private const val MAX_SATURATION = 0.85f

    private fun load(prefs: PreferenceManager): LinkedHashMap<String, String> {
        val map = LinkedHashMap<String, String>()
        prefs.lilaunchIconLooks.get().split(";").forEach {
            val i = it.indexOf('=')
            if (i > 0) map[it.substring(0, i)] = it.substring(i + 1)
        }
        return map
    }

    /** Abdruck des aktuellen Hintergrundbilds; ohne LiLaunch-Fassung die Kennung des Systems. */
    private fun wallpaperId(context: Context): String? {
        LiWallpaper.currentBlurred()?.let { return fingerprint(it) }
        return runCatching {
            WallpaperManager.getInstance(context).getWallpaperId(WallpaperManager.FLAG_SYSTEM)
        }.getOrNull()?.takeIf { it >= 0 }?.let { "id$it" }
    }

    /** 8 × 16 Punkte der unscharfen Fassung, je Kanal auf 32 Stufen vergröbert, als Prüfsumme. */
    private fun fingerprint(bitmap: Bitmap): String {
        val crc = java.util.zip.CRC32()
        for (gy in 0 until KEY_ROWS) {
            for (gx in 0 until KEY_COLUMNS) {
                val x = ((gx + 0.5f) * bitmap.width / KEY_COLUMNS).toInt().coerceIn(0, bitmap.width - 1)
                val y = ((gy + 0.5f) * bitmap.height / KEY_ROWS).toInt().coerceIn(0, bitmap.height - 1)
                val c = bitmap.getPixel(x, y)
                crc.update(Color.red(c) shr 3)
                crc.update(Color.green(c) shr 3)
                crc.update(Color.blue(c) shr 3)
            }
        }
        return "b" + java.lang.Long.toHexString(crc.value)
    }

    private const val KEY_COLUMNS = 8
    private const val KEY_ROWS = 16
}
