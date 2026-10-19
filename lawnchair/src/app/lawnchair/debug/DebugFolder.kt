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
import com.android.launcher3.Launcher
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
 */
class DebugFolder(private val launcher: Launcher) {

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.hasExtra(EXTRA_SURFACES)) {
                LiWallpaper.debugSurfacesOff = intent.getIntExtra(EXTRA_SURFACES, 1) == 0
                (launcher as? LawnchairLauncher)?.invalidateWallpaperSurfaces()
                Log.d(TAG, "Dock/Ordnerplatten mit Ausschnitt: ${!LiWallpaper.debugSurfacesOff}")
            }
            if (!intent.hasExtra(EXTRA_MODE)) return
            val mode = intent.getIntExtra(EXTRA_MODE, BaseDepthController.FOLDER_BLUR_NORMAL)
                .coerceIn(BaseDepthController.FOLDER_BLUR_NORMAL, BaseDepthController.FOLDER_BLUR_WINDOW_LATE)
            BaseDepthController.sDebugFolderBlurMode = mode
            Log.d(TAG, "Ordner-Unschärfe Modus $mode")
        }
    }

    private var registered = false

    fun register() {
        if (!BuildConfig.DEBUG || registered) return
        // Exportiert, damit adb (Shell) senden kann – gibt es nur im Debug-Build
        ContextCompat.registerReceiver(
            launcher, receiver, IntentFilter(ACTION), ContextCompat.RECEIVER_EXPORTED,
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
    }
}
