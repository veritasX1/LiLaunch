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
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.annotation.WorkerThread
import app.lawnchair.preferences.PreferenceManager
import java.io.File

/**
 * LiLaunch (Karte ec34e814, Phase 4): Foto-Shuffle wie iOS 18 – mehrere eigene Fotos wechseln sich
 * als Hintergrundbild ab, beim Sperren, stündlich oder täglich. Fotos nur über den System-
 * Fotoauswähler (keine Berechtigung), als verkleinerte Kopie in no_backup (keine Sicherung außer
 * Haus); gesetzt wird über [LiWallpaper.set], damit die unscharfe Fassung mitkommt.
 */
object LiShuffle {

    private const val TAG = "LiShuffle"
    private const val DIR = "shuffle"
    private const val MAX_PHOTOS = 50
    private const val HOUR_MS = 60L * 60 * 1000

    const val OFF = "off"
    const val ON_LOCK = "lock"
    const val HOURLY = "hourly"
    const val DAILY = "daily"

    private fun dir(context: Context) = File(context.noBackupFilesDir, DIR)

    fun photos(context: Context): List<File> =
        dir(context).listFiles { f -> f.isFile }?.sortedBy { it.name }.orEmpty()

    /** Ersetzt die Auswahl durch [uris] (Kopien, auf Bildschirmgröße verkleinert). */
    @WorkerThread
    fun replacePhotos(context: Context, uris: List<Uri>): Int {
        val target = dir(context)
        target.deleteRecursively()
        target.mkdirs()
        val metrics = context.resources.displayMetrics
        val maxSide = maxOf(metrics.widthPixels, metrics.heightPixels)
        var count = 0
        uris.take(MAX_PHOTOS).forEachIndexed { i, uri ->
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
                val bitmap = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                } ?: return@runCatching
                File(target, "%03d.jpg".format(i)).outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)
                }
                bitmap.recycle()
                count++
            }.onFailure { Log.w(TAG, "Foto nicht übernommen", it) }
        }
        PreferenceManager.getInstance(context).lilaunchShuffleIndex.set(-1)
        return count
    }

    /** 57e94363: Kopien löschen und den Wechsel beenden, das aktuelle Hintergrundbild bleibt. */
    @WorkerThread
    fun removePhotos(context: Context) {
        dir(context).deleteRecursively()
        val prefs = PreferenceManager.getInstance(context)
        prefs.lilaunchShuffleMode.set(OFF)
        prefs.lilaunchShuffleIndex.set(-1)
    }

    /** Nächstes Foto setzen, wenn [reason] zur gewählten Häufigkeit passt (bzw. die Zeit um ist). */
    @WorkerThread
    fun maybeAdvance(context: Context, reason: String) {
        val prefs = PreferenceManager.getInstance(context)
        val mode = prefs.lilaunchShuffleMode.get()
        val due = when (mode) {
            ON_LOCK -> reason == ON_LOCK
            HOURLY -> System.currentTimeMillis() - (prefs.lilaunchShuffleLast.get().toLongOrNull() ?: 0L) >= HOUR_MS
            DAILY -> System.currentTimeMillis() - (prefs.lilaunchShuffleLast.get().toLongOrNull() ?: 0L) >= 24 * HOUR_MS
            else -> false
        }
        if (!due) return
        advance(context)
    }

    @WorkerThread
    fun advance(context: Context) {
        val list = photos(context)
        if (list.isEmpty()) return
        val prefs = PreferenceManager.getInstance(context)
        val next = (prefs.lilaunchShuffleIndex.get() + 1).mod(list.size)
        if (LiWallpaper.set(context, Uri.fromFile(list[next]))) {
            prefs.lilaunchShuffleIndex.set(next)
            prefs.lilaunchShuffleLast.set(System.currentTimeMillis().toString())
        }
    }
}
