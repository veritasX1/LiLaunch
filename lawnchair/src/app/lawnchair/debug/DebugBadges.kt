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
import android.os.Process
import android.util.Log
import androidx.core.content.ContextCompat
import com.android.launcher3.BuildConfig
import com.android.launcher3.Launcher

/**
 * LiLaunch (nur Debug-Build): Beispielzahlen an App- und Ordnersymbolen, damit sich das
 * Kennzeichen ohne Mitteilungszugriff prüfen lässt – es werden keine echten Mitteilungen gelesen.
 *
 *     adb shell am broadcast -a io.github.veritasx1.lilaunch.DEBUG_BADGE --es package <paket> --ei count 5
 *     adb shell am broadcast -a io.github.veritasx1.lilaunch.DEBUG_BADGE --ez clear true
 *
 * count 0 entfernt die Zahl eines Pakets, clear entfernt alle Beispielzahlen.
 */
class DebugBadges(private val launcher: Launcher) {

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val dots = launcher.popupDataProvider
            if (intent.getBooleanExtra(EXTRA_CLEAR, false)) {
                dots.clearDebugDotCounts()
                Log.d(TAG, "alle Beispielzahlen entfernt")
                return
            }
            val packageName = intent.getStringExtra(EXTRA_PACKAGE) ?: return
            val count = intent.getIntExtra(EXTRA_COUNT, 0)
            dots.setDebugDotCount(packageName, Process.myUserHandle(), count)
            Log.d(TAG, "$packageName → $count")
        }
    }

    private var registered = false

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
        const val TAG = "LiLaunchDebugBadges"
        const val ACTION = "io.github.veritasx1.lilaunch.DEBUG_BADGE"
        const val EXTRA_PACKAGE = "package"
        const val EXTRA_COUNT = "count"
        const val EXTRA_CLEAR = "clear"
    }
}
