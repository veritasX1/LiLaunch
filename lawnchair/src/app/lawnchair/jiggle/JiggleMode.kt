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

package app.lawnchair.jiggle

import android.animation.ValueAnimator
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import app.lawnchair.LawnchairLauncher
import app.lawnchair.ui.popup.LawnchairShortcut
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.BubbleTextView
import com.android.launcher3.CellLayout
import com.android.launcher3.LauncherState
import com.android.launcher3.LauncherState.EDIT_MODE
import com.android.launcher3.R
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.logging.StatsLogManager.LauncherEvent
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.WorkspaceItemInfo
import com.android.launcher3.popup.SystemShortcut
import com.android.launcher3.statemanager.StateManager
import com.android.launcher3.views.BaseDragLayer
import com.android.launcher3.views.OptionsPopupView
import com.android.launcher3.views.OptionsPopupView.OptionItem
import java.util.WeakHashMap
import kotlin.math.PI
import kotlin.math.sin

/**
 * LiLaunch: Wackelmodus wie iOS 18. Langes Drücken auf den Hintergrund lässt Symbole und Widgets
 * wackeln, oben stehen „Bearbeiten“ (Widget hinzufügen, Anpassen, Seiten bearbeiten) und „Fertig“.
 * Apps und Ordner tragen ein „–“; Tippen auf eine App fragt wie iOS, ob sie vom Home-Bildschirm
 * entfernt oder gelöscht werden soll.
 * Kein eigener LauncherState: der Startbildschirm bleibt in NORMAL, Ziehen funktioniert wie sonst.
 */
class JiggleMode(private val launcher: LawnchairLauncher) {

    var isActive = false
        private set

    private var animator: ValueAnimator? = null
    private var bar: View? = null
    private val badges = WeakHashMap<View, MinusBadgeDrawable>()
    private val tempRect = Rect()

    private val stateListener = object : StateManager.StateListener<LauncherState> {
        override fun onStateTransitionStart(toState: LauncherState) {
            // Beim Ziehen eines Symbols geht der Launcher kurz in SPRING_LOADED – wie iOS bleibt der
            // Wackelmodus dabei bestehen, nur die Leiste weicht den Ablageflächen „Entfernen“ usw.
            when (toState) {
                LauncherState.SPRING_LOADED -> bar?.visibility = View.INVISIBLE
                LauncherState.NORMAL -> {
                    bar?.visibility = View.VISIBLE
                    // Abgelegte Symbole sind neue Views; ohne Animation (siehe startWiggle) sonst ohne „–“
                    if (isActive) updateBadges()
                }
                else -> exit()
            }
        }
    }

    init {
        launcher.stateManager.addStateListener(stateListener)
    }

    fun enter() {
        if (isActive || !launcher.isInState(LauncherState.NORMAL)) return
        isActive = true
        AbstractFloatingView.closeAllOpenViews(launcher)
        launcher.workspace.performHapticFeedback(
            HapticFeedbackConstants.LONG_PRESS,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING,
        )
        showBar()
        updateBadges()
        startWiggle()
    }

    /**
     * Klick auf ein Symbol im Wackelmodus. Liefert true, wenn er hier behandelt wurde; Ordner öffnen
     * sich weiter wie gewohnt.
     */
    fun onItemClick(view: View): Boolean {
        if (!isActive || view is FolderIcon) return false
        val info = view.tag as? WorkspaceItemInfo ?: return false
        confirmRemove(view, info)
        return true
    }

    fun exit() {
        if (!isActive) return
        isActive = false
        animator?.cancel()
        animator = null
        forEachItemView { it.rotation = 0f }
        for ((view, badge) in badges) view.overlay.remove(badge)
        badges.clear()
        bar?.let { launcher.dragLayer.removeView(it) }
        bar = null
    }

    private fun startWiggle() {
        // Mit „Animationen entfernen“ in Android wackelt nichts, der Modus bleibt bedienbar.
        if (!ValueAnimator.areAnimatorsEnabled()) return
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = WIGGLE_PERIOD_MS
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                // Neu sichtbare Seiten (Blättern) bekommen ihre Abzeichen beim nächsten Bild.
                updateBadges()
                val t = anim.animatedFraction
                forEachItemView { view ->
                    // Jedes Symbol mit eigener Phase und Richtung, damit es nicht im Gleichtakt wackelt.
                    val seed = System.identityHashCode(view)
                    val phase = (seed % 1000) / 1000f
                    val direction = if (seed and 1 == 0) 1f else -1f
                    view.rotation = direction * WIGGLE_DEGREES * sin(2 * PI * (t + phase)).toFloat()
                }
            }
            start()
        }
    }

    private inline fun forEachItemView(action: (View) -> Unit) {
        val layouts = ArrayList<CellLayout>()
        launcher.workspace.forEachVisiblePage { layouts.add(it as CellLayout) }
        layouts.addAll(launcher.hotseat.pageLayouts)
        for (layout in layouts) {
            val items = layout.shortcutsAndWidgets
            for (i in 0 until items.childCount) action(items.getChildAt(i))
        }
    }

    private fun updateBadges() {
        forEachItemView { view ->
            if (view !in badges && (view is BubbleTextView || view is FolderIcon)) addBadge(view)
        }
    }

    private fun addBadge(view: View) {
        when (view) {
            is BubbleTextView -> view.getIconBounds(tempRect)
            is FolderIcon -> view.getPreviewBounds(tempRect)
            else -> return
        }
        val size = dp(BADGE_SIZE_DP).toInt()
        // Mitte des Abzeichens leicht innerhalb der Symbolecke, damit es nicht abgeschnitten wird.
        val inset = dp(BADGE_INSET_DP).toInt()
        val left = tempRect.left + inset - size / 2
        val top = tempRect.top + inset - size / 2
        val badge = MinusBadgeDrawable(
            launcher.getColor(R.color.lilaunch_jiggle_badge),
            launcher.getColor(R.color.lilaunch_jiggle_text),
            dp(BADGE_MINUS_DP),
        )
        badge.setBounds(left.coerceAtLeast(0), top.coerceAtLeast(0), left.coerceAtLeast(0) + size, top.coerceAtLeast(0) + size)
        view.overlay.add(badge)
        badges[view] = badge
    }

    private fun confirmRemove(view: View, info: WorkspaceItemInfo) {
        val uninstall = LawnchairShortcut.UNINSTALL.getShortcut(launcher, info, view)
        val builder = AlertDialog.Builder(launcher)
            .setTitle(launcher.getString(R.string.lilaunch_remove_title, info.title))
            .setMessage(
                if (uninstall != null) R.string.lilaunch_remove_message else R.string.lilaunch_remove_message_home_only,
            )
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.lilaunch_remove_from_home) { _, _ ->
                launcher.removeItem(view, info, true, "LiLaunch: im Wackelmodus vom Home-Bildschirm entfernt")
                badges.remove(view)?.let { view.overlay.remove(it) }
            }
        if (uninstall != null) {
            builder.setPositiveButton(R.string.lilaunch_remove_delete_app) { _, _ -> uninstall.onClick(view) }
        }
        builder.show()
    }

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, launcher.resources.displayMetrics)

    private fun showBar() {
        val container = FrameLayout(launcher)
        val edit = pillButton(R.string.lilaunch_jiggle_edit) { showEditMenu(it) }
        val done = pillButton(R.string.lilaunch_jiggle_done) { exit() }
        container.addView(edit, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL))
        container.addView(done, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL))
        val side = dp(BAR_SIDE_MARGIN_DP).toInt()
        container.setPadding(side, dp(BAR_TOP_MARGIN_DP).toInt(), side, 0)

        val lp = BaseDragLayer.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.gravity = Gravity.TOP
        launcher.dragLayer.addView(container, lp)
        bar = container
    }

    private fun pillButton(labelRes: Int, onClick: (View) -> Unit): TextView {
        return TextView(launcher).apply {
            setText(labelRes)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(launcher.getColor(R.color.lilaunch_jiggle_text))
            val h = dp(14f).toInt()
            val v = dp(7f).toInt()
            setPadding(h, v, h, v)
            minHeight = dp(MIN_TOUCH_DP).toInt()
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                cornerRadius = dp(MIN_TOUCH_DP)
                setColor(ColorUtils.setAlphaComponent(launcher.getColor(R.color.lilaunch_dock_material), PILL_ALPHA))
            }
            setOnClickListener { onClick(it) }
        }
    }

    private fun showEditMenu(anchor: View) {
        val pos = IntArray(2)
        anchor.getLocationInWindow(pos)
        val target = RectF(
            pos[0].toFloat(),
            pos[1].toFloat(),
            (pos[0] + anchor.width).toFloat(),
            (pos[1] + anchor.height).toFloat(),
        )
        val items = listOf(
            OptionItem(launcher, R.string.lilaunch_jiggle_add_widget, SystemShortcut.Widgets.getDrawableId(), LauncherEvent.IGNORE) {
                launcher.openWidgetPicker()
            },
            OptionItem(launcher, R.string.lilaunch_jiggle_customize, R.drawable.ic_palette, LauncherEvent.IGNORE) {
                // Bis eine eigene Anpassen-Ansicht (Hell/Dunkel/Getönt, Größe) da ist: Startbildschirm-Einstellungen
                exit()
                val intent = Intent(Intent.ACTION_APPLICATION_PREFERENCES)
                    .setPackage(launcher.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                launcher.startActivitySafely(it, intent, null as ItemInfo?)
                true
            },
            OptionItem(launcher, R.string.lilaunch_jiggle_edit_pages, R.drawable.enter_home_gardening_icon, LauncherEvent.IGNORE) {
                launcher.stateManager.goToState(EDIT_MODE)
                true
            },
            // Nicht in iOS 18 (dort über den Sperrbildschirm); ohne das Lawnchair-Menü sonst nicht erreichbar
            OptionItem(launcher, R.string.wallpapers, R.drawable.ic_wallpaper, LauncherEvent.IGNORE) {
                exit()
                OptionsPopupView.startWallpaperPicker(it)
            },
        )
        OptionsPopupView.show<LawnchairLauncher>(launcher, target, items, false)
    }

    companion object {
        private const val WIGGLE_DEGREES = 1.6f
        private const val WIGGLE_PERIOD_MS = 260L
        private const val BAR_TOP_MARGIN_DP = 6f
        private const val BAR_SIDE_MARGIN_DP = 16f
        private const val MIN_TOUCH_DP = 34f
        private const val PILL_ALPHA = 220
        private const val BADGE_SIZE_DP = 22f
        private const val BADGE_INSET_DP = 4f
        private const val BADGE_MINUS_DP = 2.2f
    }
}
