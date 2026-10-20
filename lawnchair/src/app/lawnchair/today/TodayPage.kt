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

package app.lawnchair.today

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.view.MotionEvent
import app.lawnchair.LawnchairLauncher
import app.lawnchair.preferences.PreferenceManager
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.LauncherState
import com.android.launcher3.widget.LauncherAppWidgetProviderInfo
import com.android.systemui.plugins.shared.LauncherOverlayManager.LauncherOverlayTouchProxy
import kotlin.math.abs

/**
 * LiLaunch (Karte 582a1950): Wischen nach rechts auf der ersten Seite öffnet die Ansicht „Heute“
 * ([TodayView]) – als linke Overlay-Seite, solange kein Feed-Dienst angebunden ist. Hält auch den
 * Ablauf „Widget hinzufügen“ (Erlaubnis zum Binden, Einrichten durch die App).
 */
class TodayPage(private val launcher: LawnchairLauncher) : LauncherOverlayTouchProxy {

    private var view: TodayView? = null
    private var tracking: TodayView? = null
    private var velocity = 0f
    private var progress = 0f
    /**
     * Offenes „Widget hinzufügen“ – dauerhaft gespeichert: Erteilt man die Bindeerlaubnis, beendet
     * Android den Prozess („Permission or app op changed“, Michelle 0.2.82 D2); [resumePending]
     * schließt den Vorgang beim nächsten Start ab.
     */
    private var pending: Pair<Int, TodayWidgets.Size>?
        get() = PreferenceManager.getInstance(launcher).lilaunchTodayPending.get().split(":").let { p ->
            val id = p.getOrNull(0)?.toIntOrNull() ?: return null
            val size = TodayWidgets.Size.entries.firstOrNull { it.name.first() == p.getOrNull(1)?.firstOrNull() }
                ?: return null
            id to size
        }
        set(value) {
            PreferenceManager.getInstance(launcher).lilaunchTodayPending
                .set(value?.let { "${it.first}:${it.second.name.first()}" } ?: "")
        }

    /** Beim Start: war ein Vorgang offen und ist das Widget inzwischen gebunden, abschließen. */
    fun resumePending() {
        val (id, _) = pending ?: return
        val provider = AppWidgetManager.getInstance(launcher).getAppWidgetInfo(id)
        if (provider == null) {
            pending = null
            launcher.appWidgetHolder.deleteAppWidgetId(id)
        } else {
            configure(id, provider)
        }
    }

    override fun onFlingVelocity(velocity: Float) {
        this.velocity = velocity
    }

    override fun onOverlayMotionEvent(ev: MotionEvent, scrollProgress: Float) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                velocity = 0f
                progress = 0f
                tracking = null
                if (!launcher.isInState(LauncherState.NORMAL) || launcher.jiggleMode.isActive ||
                    AbstractFloatingView.getTopOpenView(launcher) != null
                ) {
                    return
                }
                tracking = TodayView(launcher, this).also {
                    view = it
                    it.attach()
                }
            }
            MotionEvent.ACTION_MOVE -> {
                progress = scrollProgress.coerceIn(0f, 1f)
                tracking?.setProgress(progress)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val today = tracking ?: return
                tracking = null
                val flingPx = FLING_DP * launcher.resources.displayMetrics.density
                // Wischen nach rechts = positive Geschwindigkeit
                val open = ev.actionMasked == MotionEvent.ACTION_UP &&
                    if (abs(velocity) > flingPx) velocity > 0 else progress > OPEN_THRESHOLD
                today.settle(open)
            }
        }
    }

    fun onClosed(closed: TodayView) {
        if (view === closed) view = null
    }

    /** Widget hinzufügen: Kennung holen, binden (ggf. mit Rückfrage des Systems), einrichten. */
    fun addWidget(provider: AppWidgetProviderInfo, size: TodayWidgets.Size) {
        val id = launcher.appWidgetHolder.allocateAppWidgetId()
        pending = id to size
        val manager = AppWidgetManager.getInstance(launcher)
        if (manager.bindAppWidgetIdIfAllowed(id, provider.profile, provider.provider, null)) {
            configure(id, provider)
        } else {
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, provider.profile)
            launcher.startActivityForResult(intent, REQUEST_BIND)
        }
    }

    private fun configure(id: Int, provider: AppWidgetProviderInfo) {
        val info = LauncherAppWidgetProviderInfo.fromProviderInfo(launcher, provider)
        if (info.configure != null && !info.isConfigurationOptional) {
            launcher.appWidgetHolder.startConfigActivity(launcher, id, REQUEST_CONFIGURE)
        } else {
            finish(id)
        }
    }

    private fun finish(id: Int) {
        val size = pending?.takeIf { it.first == id }?.second ?: return
        pending = null
        TodayWidgets.add(launcher, TodayWidgets.Entry(id, size))
        view?.rebuild()
    }

    /** Aus LawnchairLauncher.onActivityResult; true = hier behandelt. */
    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != REQUEST_BIND && requestCode != REQUEST_CONFIGURE) return false
        val id = pending?.first ?: return true
        if (resultCode != Activity.RESULT_OK) {
            pending = null
            launcher.appWidgetHolder.deleteAppWidgetId(id)
            return true
        }
        if (requestCode == REQUEST_BIND) {
            val provider = AppWidgetManager.getInstance(launcher).getAppWidgetInfo(id)
            if (provider == null) {
                pending = null
                launcher.appWidgetHolder.deleteAppWidgetId(id)
            } else {
                configure(id, provider)
            }
        } else {
            finish(id)
        }
        return true
    }

    private companion object {
        const val FLING_DP = 500f
        const val OPEN_THRESHOLD = 0.35f
        const val REQUEST_BIND = 0x4c49_0001
        const val REQUEST_CONFIGURE = 0x4c49_0002
    }
}

/** Widgets der Ansicht „Heute“, gespeichert als „kennung:größe;…“ (S/M/L), in Reihenfolge. */
object TodayWidgets {

    enum class Size { SMALL, MEDIUM, LARGE }

    data class Entry(val id: Int, val size: Size)

    fun load(context: Context): List<Entry> =
        PreferenceManager.getInstance(context).lilaunchTodayWidgets.get().split(";").mapNotNull { part ->
            val (id, size) = part.split(":").takeIf { it.size == 2 } ?: return@mapNotNull null
            Entry(id.toIntOrNull() ?: return@mapNotNull null, Size.entries.firstOrNull { it.name.first() == size.firstOrNull() } ?: Size.SMALL)
        }

    private fun save(context: Context, list: List<Entry>) {
        PreferenceManager.getInstance(context).lilaunchTodayWidgets
            .set(list.joinToString(";") { "${it.id}:${it.size.name.first()}" })
    }

    fun add(context: Context, entry: Entry) = save(context, load(context) + entry)

    fun remove(context: Context, id: Int) = save(context, load(context).filterNot { it.id == id })

    /** Kennungen, die Launcher3 beim Aufräumen nicht löschen darf (gespeichert + offener Vorgang). */
    @JvmStatic
    fun protectedIds(context: Context): IntArray {
        val prefs = PreferenceManager.getInstance(context)
        val pending = prefs.lilaunchTodayPending.get().substringBefore(':').toIntOrNull()
        return (load(context).map { it.id } + listOfNotNull(pending)).toIntArray()
    }

    /** Apple-Größe aus der vorgesehenen Zellengröße: hoch ≥ 3 → groß, breit ≥ 3 → mittel, sonst klein. */
    fun sizeOf(context: Context, provider: AppWidgetProviderInfo): Size {
        val info = LauncherAppWidgetProviderInfo.fromProviderInfo(context, provider)
        info.initSpans(context, InvariantDeviceProfile.INSTANCE.get(context))
        return when {
            info.spanY >= 3 -> Size.LARGE
            info.spanX >= 3 -> Size.MEDIUM
            else -> Size.SMALL
        }
    }
}
