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

package app.lawnchair.applibrary

import android.view.MotionEvent
import app.lawnchair.LawnchairLauncher
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherState
import com.android.systemui.plugins.shared.LauncherOverlayManager.LauncherOverlayTouchProxy

/**
 * LiLaunch (Karte 582a1950): Wischt man auf der letzten Seite weiter nach links, kommt die
 * App-Mediathek herein – über denselben Weg wie die linke Overlay-Seite (OverlayEdgeEffect am
 * rechten Rand des Workspace, siehe Workspace.setRightOverlay). [scrollProgress] ist die Zugweite
 * als Anteil der Breite.
 */
class AppLibrary(private val launcher: LawnchairLauncher) : LauncherOverlayTouchProxy {

    private var view: AppLibraryView? = null
    private var velocity = 0f
    private var progress = 0f

    /**
     * Öffnet die Mediathek ohne Wischen nach links (5d02e19a, Olaf 22.10.: sie ersetzt den Android-
     * Drawer, Wisch nach oben auf der Startseite). Gleiche Bedingungen wie beim Wischen.
     */
    fun open() {
        if (!launcher.isInState(LauncherState.NORMAL) || launcher.jiggleMode.isActive ||
            AbstractFloatingView.getTopOpenView(launcher) != null
        ) {
            return
        }
        AppLibraryView(launcher).also {
            it.attach()
            it.settle(true)
        }
    }

    override fun onFlingVelocity(velocity: Float) {
        this.velocity = velocity
    }

    override fun onOverlayMotionEvent(ev: MotionEvent, scrollProgress: Float) {
        if (app.lawnchair.wallpaper.LiWallpaper.debugBackdropLog) {
            android.util.Log.d(
                "LiLaunchLage",
                "ereignis ${ev.actionMasked} x ${ev.x} verlauf ${ev.historySize} zug $scrollProgress um ${ev.eventTime}",
            )
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                velocity = 0f
                progress = 0f
                view = null
                if (!launcher.isInState(LauncherState.NORMAL) || launcher.jiggleMode.isActive ||
                    AbstractFloatingView.getTopOpenView(launcher) != null
                ) {
                    return
                }
                view = AppLibraryView(launcher).also { it.attach() }
            }
            MotionEvent.ACTION_MOVE -> {
                progress = scrollProgress.coerceIn(0f, 1f)
                view?.setProgress(progress)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val library = view ?: return
                view = null
                val flingPx = FLING_DP * launcher.resources.displayMetrics.density
                // Wischen nach links = negative Geschwindigkeit
                val open = ev.actionMasked == MotionEvent.ACTION_UP &&
                    if (kotlin.math.abs(velocity) > flingPx) velocity < 0 else progress > OPEN_THRESHOLD
                library.settle(open)
            }
        }
    }

    private companion object {
        const val FLING_DP = 500f
        const val OPEN_THRESHOLD = 0.35f
    }
}
