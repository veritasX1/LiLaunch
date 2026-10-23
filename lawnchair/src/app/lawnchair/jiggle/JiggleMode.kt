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
import android.content.Intent
import android.graphics.Color
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import androidx.core.content.ContextCompat
import app.lawnchair.ui.popup.CupertinoMenuView
import app.lawnchair.ui.preferences.PreferenceActivity
import android.graphics.Typeface
import android.graphics.drawable.InsetDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import app.lawnchair.LawnchairLauncher
import app.lawnchair.ui.CupertinoAlert
import app.lawnchair.ui.popup.LawnchairShortcut
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.BubbleTextView
import com.android.launcher3.CellLayout
import com.android.launcher3.LauncherSettings
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.accessibility.LauncherAccessibilityDelegate
import com.android.launcher3.dragndrop.DragOptions
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.widget.LauncherAppWidgetHostView
import com.android.launcher3.pageindicators.PageIndicatorDots
import com.android.launcher3.model.data.WorkspaceItemInfo
import com.android.launcher3.statemanager.StateManager
import com.android.launcher3.touch.ItemLongClickListener
import com.android.launcher3.views.BaseDragLayer
import com.android.launcher3.views.OptionsPopupView
import java.util.WeakHashMap
import kotlin.math.PI
import kotlin.math.hypot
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
    private val touchDown = WeakHashMap<View, PointF>()


    // Merkt sich, wo der Finger auf einem Symbol aufsetzt; der Klick selbst kennt keine Position.
    private val touchSlop = ViewConfiguration.get(launcher).scaledTouchSlop

    /**
     * Merkt den Fingeraufsatz (für das „–“) und startet wie bei iOS das Ziehen, sobald der Finger
     * sich bewegt – ohne langes Drücken. Schon ab halbem Touch-Slop, sonst nimmt der Workspace eine
     * waagerechte Bewegung als Blättern.
     */
    private val touchRecorder = View.OnTouchListener { v, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDown[v] = PointF(event.x, event.y)
                // Bogen am Widget schon beim Aufsetzen erkennen, bevor Langdruck/Ziehen beginnt
                if (v is LauncherAppWidgetHostView && isActive && isOnArc(v)) {
                    resizing.add(v)
                    v.cancelLongPress()
                }
            }
            MotionEvent.ACTION_MOVE -> maybeStartDrag(v, event)
            // Widgets haben keinen Klick-Weg über ItemClickHandler – das „–“ hier auswerten
            MotionEvent.ACTION_UP -> if (v is LauncherAppWidgetHostView && isActive && v in resizing) {
                resizing.remove(v)
                v.cancelLongPress()
                finishResize(v, event)
                touchDown.remove(v)
                return@OnTouchListener true
            } else if (v is LauncherAppWidgetHostView && isActive && isOnBadge(v)) {
                touchDown.remove(v)
                v.cancelLongPress()
                (v.tag as? ItemInfo)?.let { confirmRemoveWidget(v, it) }
                return@OnTouchListener true
            }
        }
        false
    }

    private fun maybeStartDrag(view: View, event: MotionEvent) {
        val down = touchDown[view] ?: return
        if (!isActive || !launcher.isInState(LauncherState.NORMAL)) return
        if (hypot(event.x - down.x, event.y - down.y) < touchSlop / 2f) return
        if (isOnBadge(view)) return
        if (view is LauncherAppWidgetHostView && (view in resizing || isOnArc(view))) {
            if (resizing.add(view)) view.cancelLongPress()
            return
        }
        val info = view.tag as? ItemInfo ?: return
        if (!ItemLongClickListener.canStartDrag(launcher)) return
        touchDown.remove(view)
        view.cancelLongPress()
        ItemLongClickListener.beginDrag(view, launcher, info, DragOptions())
    }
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
        hideStatusBar()
        showBar()
        showPageDotsCapsule(true)
        updateBadges()
        startWiggle()
    }

    /**
     * Wie iOS 18 (Apple Support 108324): Im Wackelmodus liegen die Seitenpunkte auf einer Kapsel,
     * ein Tipp darauf öffnet die Seitenübersicht ([PageOverviewView]).
     */
    private fun showPageDotsCapsule(show: Boolean) {
        val dots = launcher.workspace.pageIndicator as? PageIndicatorDots ?: return
        dots.setEditCapsule(
            show,
            ColorUtils.setAlphaComponent(launcher.getColor(R.color.lilaunch_dock_material), PILL_ALPHA),
            View.OnClickListener { openPageOverview() },
        )
        dots.contentDescription = if (show) launcher.getString(R.string.lilaunch_pages_edit) else null
        dots.importantForAccessibility =
            if (show) View.IMPORTANT_FOR_ACCESSIBILITY_YES else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
    }

    /**
     * Blendet Startseite, Dock, Seitenpunkte und „Bearbeiten“/„Fertig“ unter der Seitenübersicht
     * aus – wie bei iOS sind dort nur die Seitenbilder und ein „Fertig“ zu sehen (Michelle 0.2.45).
     */
    fun fadeHomeForOverview(hidden: Boolean, duration: Long) {
        val target = if (hidden) 0f else 1f
        listOfNotNull(launcher.workspace, launcher.hotseat, launcher.workspace.pageIndicator as? View, bar).forEach {
            it.animate().cancel()
            if (duration > 0) it.animate().alpha(target).setDuration(duration).start() else it.alpha = target
        }
    }

    /**
     * Wie iOS 18.0 (Bildschirmfotos Ars Technica 09/2024): Solange „Anpassen“ offen ist, stehen die
     * Symbole still, „–“, „Bearbeiten“/„Fertig“ und die Seitenkapsel sind weg, die Statusleiste ist da.
     */
    fun pauseForCustomize(paused: Boolean) {
        if (!isActive) return
        if (paused) {
            animator?.cancel()
            animator = null
            forEachItemView { resetWiggle(it) }
            showStatusBar()
        } else {
            hideStatusBar()
            startWiggle()
        }
        for ((view, badge) in badges) {
            badge.alpha = if (paused) 0 else 0xFF
            view.invalidate()
        }
        bar?.visibility = if (paused) View.INVISIBLE else View.VISIBLE
        showPageDotsCapsule(!paused)
    }

    fun openPageOverview() {
        if (!isActive) return
        if (AbstractFloatingView.getOpenView<PageOverviewView>(launcher, AbstractFloatingView.TYPE_OPTIONS_POPUP_DIALOG) != null) return
        AbstractFloatingView.closeAllOpenViews(launcher, false)
        PageOverviewView(launcher).show()
    }

    /**
     * Wie iOS (Referenz iPhone, Michelle 19.10.): Im Wackelmodus ist die Statusleiste aus, oben stehen
     * nur „Bearbeiten“ und „Fertig“. Der obere Abstand der Belegung bleibt (LauncherRootView).
     */
    private fun hideStatusBar() {
        launcher.rootView.setKeepTopInset(true)
        launcher.window?.insetsController?.let {
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            it.hide(WindowInsets.Type.statusBars())
        }
    }

    private fun showStatusBar() {
        launcher.window?.insetsController?.show(WindowInsets.Type.statusBars())
        launcher.rootView.setKeepTopInset(false)
    }

    /**
     * Klick auf ein Symbol im Wackelmodus. Liefert true, wenn er hier behandelt wurde. Wie iOS 18:
     * Das „–“ fragt nach dem Entfernen, ein Ordner öffnet sich sonst weiter, eine App tut nichts.
     */
    fun onItemClick(view: View): Boolean {
        if (!isActive) return false
        val onBadge = isOnBadge(view)
        return when {
            view is FolderIcon && onBadge -> {
                confirmRemoveFolder(view, view.mInfo)
                true
            }
            view is FolderIcon -> false
            onBadge && view.tag is WorkspaceItemInfo -> {
                confirmRemove(view, view.tag as WorkspaceItemInfo)
                true
            }
            else -> true
        }
    }

    /** Lag der letzte Fingeraufsatz auf dem „–“ (mit Mindest-Tippfläche)? */
    /** Widgets: weißer Bogen rechts unten zum Ändern der Größe (82c8a286). */
    private val arcs = HashMap<View, WidgetResize.ArcDrawable>()
    private val resizing = HashSet<View>()

    private fun addResizeArc(view: LauncherAppWidgetHostView) {
        if (view in arcs) return  // Marke nach Seitenwechsel neu (dcde2735), Bogen bleibt
        val layout = view.parent?.parent as? CellLayout ?: return
        if (WidgetResize.candidates(view, layout).size < 2) return
        val size = dp(ARC_SIZE_DP).toInt()
        val arc = WidgetResize.ArcDrawable(android.graphics.Color.WHITE, dp(ARC_STROKE_DP))
        arc.setBounds(view.width - size, view.height - size, view.width, view.height)
        view.overlay.add(arc)
        arcs[view] = arc
        view.addOnLayoutChangeListener { v, l, t, r, b, _, _, _, _ ->
            arcs[v]?.setBounds(r - l - size, b - t - size, r - l, b - t)
        }
    }

    /** Für LauncherAppWidgetHostView: Läuft gerade eine Größenänderung am Bogen? */
    fun isResizing(view: View) = isActive && view in resizing

    private fun isOnArc(view: View): Boolean {
        val arc = arcs[view] ?: return false
        val down = touchDown[view] ?: return false
        val slop = dp(MIN_TOUCH_DP) / 2
        return down.x >= arc.bounds.left - slop && down.y >= arc.bounds.top - slop
    }

    /** Ziehen am Bogen: Größe folgt beim Loslassen der nächstliegenden Apple-Größe. */
    private fun finishResize(view: LauncherAppWidgetHostView, event: MotionEvent) {
        val down = touchDown[view] ?: return
        val layout = view.parent?.parent as? CellLayout ?: return
        val target = WidgetResize.nearest(
            layout,
            WidgetResize.candidates(view, layout),
            view.width + (event.x - down.x),
            view.height + (event.y - down.y),
        ) ?: return
        if (WidgetResize.apply(launcher, view, layout, target.first, target.second)) {
            // Bogen sitzt nach dem neuen Layout an der neuen Ecke
            view.post {
                arcs[view]?.let { arc ->
                    val size = dp(ARC_SIZE_DP).toInt()
                    arc.setBounds(view.width - size, view.height - size, view.width, view.height)
                    view.invalidate()
                }
            }
        }
    }

    /** Widget-Marken im Overlay der Seite (dcde2735): Seite und Zeichnung je Widget. */
    private val floating = HashMap<View, Pair<ViewGroup, android.graphics.drawable.Drawable>>()

    /** Zeichnet [badge] (Grenzen im System von [view]) dort, wo [view] gerade liegt – samt Drehung und Verschiebung. */
    private class FollowingBadge(
        private val view: View,
        private val owner: ViewGroup,
        private val badge: android.graphics.drawable.Drawable,
    ) : android.graphics.drawable.Drawable() {
        override fun draw(canvas: android.graphics.Canvas) {
            // Auf eine andere Seite gezogen oder entfernt: hier nichts mehr zeichnen
            if (view.parent !== owner || !view.isAttachedToWindow || view.visibility != View.VISIBLE) return
            canvas.save()
            canvas.translate(view.left.toFloat(), view.top.toFloat())
            canvas.concat(view.matrix)
            badge.draw(canvas)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) = Unit
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }

    private fun isOnBadge(view: View): Boolean {
        val badge = badges[view] ?: return false
        val down = touchDown[view] ?: return false
        val slop = ((dp(MIN_TOUCH_DP) - badge.bounds.width()) / 2).coerceAtLeast(0f)
        return down.x >= badge.bounds.left - slop && down.x <= badge.bounds.right + slop &&
            down.y >= badge.bounds.top - slop && down.y <= badge.bounds.bottom + slop
    }

    fun exit() {
        if (!isActive) return
        isActive = false
        animator?.cancel()
        animator = null
        forEachItemView { resetWiggle(it) }
        for ((view, badge) in badges) {
            view.overlay.remove(badge)
            view.setOnTouchListener(null)
        }
        badges.clear()
        for ((parent, follow) in floating.values) parent.overlay.remove(follow)
        floating.clear()
        for ((view, arc) in arcs) view.overlay.remove(arc)
        arcs.clear()
        resizing.clear()
        touchDown.clear()
        bar?.let { launcher.dragLayer.removeView(it) }
        bar = null
        AbstractFloatingView.closeOpenViews(launcher, true, AbstractFloatingView.TYPE_OPTIONS_POPUP_DIALOG)
        showPageDotsCapsule(false)
        showStatusBar()
        // Leer gewordene Seiten erst jetzt entfernen
        launcher.workspace.removeEmptyReorderablePageGroups()
    }

    private fun startWiggle() {
        // Mit „Animationen entfernen“ in Android wackelt nichts, der Modus bleibt bedienbar.
        if (!ValueAnimator.areAnimatorsEnabled()) return
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1000L // nur Taktgeber, der Winkel kommt aus der verstrichenen Zeit
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            val startMs = android.view.animation.AnimationUtils.currentAnimationTimeMillis()
            val cell = launcher.deviceProfile.cellWidthPx.toFloat()
            addUpdateListener { _ ->
                // Neu sichtbare Seiten (Blättern) bekommen ihre Abzeichen beim nächsten Bild.
                updateBadges()
                val seconds = (android.view.animation.AnimationUtils.currentAnimationTimeMillis() - startMs) / 1000.0
                val density = launcher.resources.displayMetrics.density
                forEachItemView { view ->
                    view.rotation = wiggleAngle(view, seconds, cell)
                    wiggleOrbit(view, seconds, density)
                }
                // Die Seite zeichnet die Widget-Marken neu, sonst blieben sie beim Wackeln stehen
                for ((_, follow) in floating.values) follow.invalidateSelf()
            }
            start()
        }
    }

    /**
     * Winkel eines Symbols nach der iPhone-Messung (iOS 26.5, Michelle 21.10., 4ead6600): ±2,7° im
     * Mittel, jedes Symbol mit eigener Periode (0,250–0,275 s) und Phase, sodass die Phase zwischen
     * Nachbarn wandert; Ausschlag je Zyklus anders (0,35–1,55 × Mittel), gewechselt im Nulldurchgang;
     * Kurve oben abgeflacht, damit das Symbol an den Umkehrpunkten kurz verweilt. Widgets kleiner,
     * damit ihre Ecken nicht weiter ausschlagen als ein Symbol.
     */
    private fun wiggleAngle(view: View, seconds: Double, cell: Float): Float {
        val seed = System.identityHashCode(view)
        val period = (WIGGLE_PERIOD_MS - WIGGLE_PERIOD_SPREAD_MS / 2 + WIGGLE_PERIOD_SPREAD_MS * hash01(seed, -1)) / 1000.0
        val u = seconds / period + hash01(seed, -2)
        val cycle = kotlin.math.floor(u).toInt()
        val x = 2 * PI * (u - cycle)
        val shape = (sin(x) - WIGGLE_DWELL * sin(3 * x)) / (1 + WIGGLE_DWELL)
        val amplitude = WIGGLE_DEGREES * (0.35 + 1.2 * hash01(seed, cycle))
        val direction = if (seed and 1 == 0) 1f else -1f
        val size = maxOf(view.width, view.height).toFloat()
        val scale = if (size > cell && cell > 0f) (cell / size).coerceAtLeast(0.35f) else 1f
        return direction * scale * (amplitude * shape).toFloat()
    }

    /**
     * Kleine elliptische Kreisbahn des Mittelpunkts zur Drehung (Michelle 22.10., iPhone-Video über dem
     * Gitter: Schwerpunkt wandert x ±0,9 px, y ±1,3 px auf dem SE 2, phasenverschoben – „Epizykel“,
     * Olaf: „wie zwei rotierende Punkte“). Gleiche Periode und Phase wie [wiggleAngle], x und y um 90°
     * versetzt. Über den eigenen Verschiebe-Kanal, damit das Umsortieren seine Kanäle behält.
     */
    private fun wiggleOrbit(view: View, seconds: Double, density: Float) {
        val delegate = (view as? com.android.launcher3.Reorderable)?.translateDelegate ?: return
        val seed = System.identityHashCode(view)
        val period = (WIGGLE_PERIOD_MS - WIGGLE_PERIOD_SPREAD_MS / 2 + WIGGLE_PERIOD_SPREAD_MS * hash01(seed, -1)) / 1000.0
        val x = 2 * PI * (seconds / period + hash01(seed, -2))
        val direction = if (seed and 1 == 0) 1.0 else -1.0
        delegate.setTranslation(
            com.android.launcher3.util.MultiTranslateDelegate.INDEX_WIGGLE_ORBIT,
            (WIGGLE_ORBIT_X_DP * density * kotlin.math.cos(x)).toFloat(),
            (WIGGLE_ORBIT_Y_DP * density * direction * sin(x)).toFloat(),
        )
    }

    private fun resetWiggle(view: View) {
        view.rotation = 0f
        (view as? com.android.launcher3.Reorderable)?.translateDelegate
            ?.setTranslation(com.android.launcher3.util.MultiTranslateDelegate.INDEX_WIGGLE_ORBIT, 0f, 0f)
    }

    /** Gleichmäßig verteilte Pseudozufallszahl in [0, 1) aus Symbol und Zyklus, ohne Zuteilung. */
    private fun hash01(seed: Int, n: Int): Double {
        var h = seed * 0x9E3779B1.toInt() xor (n * 0x85EBCA77.toInt())
        h = h xor (h ushr 15)
        h *= 0x2C1B3C6D
        h = h xor (h ushr 12)
        return (h ushr 8) / 16777216.0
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
            // Ein Widget auf einer anderen Seite bekommt seine Marke dort neu (dcde2735)
            floating[view]?.let { (parent, follow) ->
                if (view.parent !== parent) {
                    parent.overlay.remove(follow)
                    floating.remove(view)
                    badges.remove(view)
                }
            }
            if (view !in badges && (view is BubbleTextView || view is FolderIcon || view is LauncherAppWidgetHostView)) {
                addBadge(view)
            }
        }
    }

    private fun addBadge(view: View) {
        when (view) {
            is BubbleTextView -> view.getIconBounds(tempRect)
            is FolderIcon -> view.getPreviewBounds(tempRect)
            // iOS 18: „–“ an der linken oberen Ecke des Widgets (Phase 3, 82c8a286)
            is LauncherAppWidgetHostView -> {
                tempRect.set(0, 0, view.width, view.height)
                addResizeArc(view)
            }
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
        if (view is LauncherAppWidgetHostView) {
            // dcde2735 (Olaf 22.10.: „–“ am Widget abgeschnitten): Widgets schneiden an ihrer runden Kontur ab
            // (clipToOutline), ihr eigenes Overlay mit. Die Marke liegt deshalb im Overlay der Seite, ragt wie bei
            // iOS über die Ecke und folgt Lage und Drehung des Widgets; die Grenzen bleiben für den Treffertest.
            badge.setBounds(left, top, left + size, top + size)
            val parent = view.parent as? ViewGroup ?: return
            val follow = FollowingBadge(view, parent, badge).apply { setBounds(0, 0, parent.width, parent.height) }
            parent.overlay.add(follow)
            floating[view] = parent to follow
        } else {
            badge.setBounds(left.coerceAtLeast(0), top.coerceAtLeast(0), left.coerceAtLeast(0) + size, top.coerceAtLeast(0) + size)
            view.overlay.add(badge)
        }
        view.setOnTouchListener(touchRecorder)
        badges[view] = badge
    }

    /**
     * Nur für den Debug-Broadcast (DEBUG_FOLDER --es a11yremove): löst die Bedienungshilfe-Aktion
     * am Symbol mit diesem Namen genauso aus wie ein Bildschirmleser. Liefert, was gefunden wurde.
     */
    fun debugPerformRemoveAction(title: String): String {
        if (!isActive) return "Wackelmodus ist aus"
        fun nameOf(view: View) = when (view) {
            is FolderIcon -> view.mInfo.title?.toString()
            else -> (view.tag as? ItemInfo)?.title?.toString()
        }
        val view = badges.keys.firstOrNull { nameOf(it) == title }
            ?: return "kein Symbol „$title“, vorhanden: ${badges.keys.mapNotNull { nameOf(it) }.sorted()}"
        // Derselbe Weg wie ein Bildschirmleser: über den LauncherAccessibilityDelegate des Symbols
        val id = LauncherAccessibilityDelegate.LILAUNCH_JIGGLE_REMOVE
        return "„$title“ Aktion $id ausgelöst: ${view.performAccessibilityAction(id, null)}"
    }

    fun confirmRemove(view: View, info: WorkspaceItemInfo) {
        val uninstall = LawnchairShortcut.UNINSTALL.getShortcut(launcher, info, view)
        val actions = ArrayList<DialogAction>()
        if (uninstall != null) {
            actions += DialogAction(R.string.lilaunch_remove_delete_app, destructive = true) { uninstall.onClick(view) }
        }
        actions += DialogAction(R.string.lilaunch_remove_from_home) {
            launcher.removeItem(view, info, true, "LiLaunch: im Wackelmodus vom Home-Bildschirm entfernt")
            badges.remove(view)?.let { view.overlay.remove(it) }
        }
        showRemoveDialog(
            launcher.getString(R.string.lilaunch_remove_title, info.title),
            launcher.getString(
                // 5358a2d7: derselbe Text, ob die App sich löschen lässt oder nicht (wie iOS)
                R.string.lilaunch_remove_message,
            ),
            actions,
        )
    }

    fun confirmRemoveFolder(view: FolderIcon, info: FolderInfo) {
        val title = info.title?.takeIf { it.isNotBlank() } ?: launcher.getString(R.string.lilaunch_folder_untitled)
        showRemoveDialog(
            launcher.getString(R.string.lilaunch_remove_title, title),
            launcher.getString(R.string.lilaunch_remove_folder_message),
            listOf(
                // HIG „Alerts“: rot nur, wenn man die Aktion nicht ausdrücklich gewählt hat (Michelle 19.10.)
                DialogAction(R.string.lilaunch_remove_from_home) {
                    launcher.removeItem(view, info, true, "LiLaunch: Ordner im Wackelmodus entfernt")
                    badges.remove(view)?.let { view.overlay.remove(it) }
                },
            ),
        )
    }

    /**
     * Wie iOS 18 (Richard 20.10., Apples Texte): Widget entfernen fragt nach, eine Rückgängig-Leiste
     * gibt es nicht (Michelle 15101fb6).
     */
    fun confirmRemoveWidget(view: View, info: ItemInfo) {
        val name = (view as? android.appwidget.AppWidgetHostView)?.appWidgetInfo
            ?.loadLabel(launcher.packageManager)
            ?: info.title?.toString().orEmpty()
        showRemoveDialog(
            launcher.getString(R.string.lilaunch_widget_remove_title, name),
            launcher.getString(R.string.lilaunch_widget_remove_message),
            listOf(
                DialogAction(R.string.lilaunch_page_remove_action, destructive = true) {
                    launcher.removeItem(view, info, true, "LiLaunch: Widget nach Rückfrage entfernt")
                },
            ),
        )
    }

    private class DialogAction(val labelRes: Int, val destructive: Boolean = false, val onClick: () -> Unit)

    /** Wie iOS 18: Hinweisbox mittig, Aktionen mit Trennlinien (CupertinoAlert). */
    private fun showRemoveDialog(title: CharSequence, message: CharSequence, actions: List<DialogAction>) {
        CupertinoAlert(launcher).show(
            title,
            message,
            actions.map { CupertinoAlert.Action(launcher.getText(it.labelRes), it.destructive, it.onClick) },
            noPreferred = true,
        )
    }

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, launcher.resources.displayMetrics)

    private fun showBar() {
        val container = FrameLayout(launcher)
        val edit = pillButton(R.string.lilaunch_jiggle_edit) { showEditMenu(it) }
        val done = pillButton(R.string.lilaunch_jiggle_done, prominent = true) { exit() }
        container.addView(edit, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL))
        container.addView(done, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL))
        val side = dp(BAR_SIDE_MARGIN_DP).toInt()
        container.setPadding(side, 0, side, 0)
        // Schatten und Seitenkanten von „Fertig“ (GETOENT) reichen über die Knöpfe hinaus
        container.clipChildren = false
        container.clipToPadding = false

        val lp = BaseDragLayer.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.gravity = Gravity.TOP
        // Lage selbst rechnen (placeBar), nicht um die Statusleiste verschoben
        lp.ignoreInsets = true
        launcher.dragLayer.addView(container, lp)
        bar = container
        container.post { placeBar(container) }
    }

    /**
     * Michelle 0.2.36: Die Kapseln schnitten die Oberkante der obersten Symbole ab. Jetzt sitzen
     * sie mittig zwischen dem unteren, leeren Teil der Statusleiste und den „–“ der obersten Reihe.
     */
    private fun placeBar(container: View) {
        // Statusleiste ist aus: Die Kapseln stehen wie bei iOS ganz oben, über den „–“
        val statusBar = launcher.dragLayer.insets.top
        val bandTop = dp(BAR_TOP_DP)
        var bandBottom = statusBar + dp(BAND_FALLBACK_DP)
        val xy = FloatArray(2)
        for ((view, badge) in badges) {
            val info = view.tag as? ItemInfo ?: continue
            if (info.container != LauncherSettings.Favorites.CONTAINER_DESKTOP || info.cellY != 0) continue
            xy[0] = badge.bounds.left.toFloat()
            xy[1] = badge.bounds.top.toFloat()
            launcher.dragLayer.getDescendantCoordRelativeToSelf(view, xy)
            if (xy[1] > bandTop) bandBottom = minOf(bandBottom, xy[1])
        }
        // Sichtbare Kapsel möglichst oben (iOS: ab 3 pt), aber nie über die „–“ hinaus
        val visualInset = (dp(MIN_TOUCH_DP) - dp(PILL_HEIGHT_DP)) / 2f
        val top = minOf(bandTop, bandBottom - dp(PILL_HEIGHT_DP) - dp(BAR_GAP_DP))
        container.translationY = top - visualInset
    }

    /**
     * Schriftfarbe einer Glaskapsel nach der Helligkeit des Glasausschnitts darunter: Schwarz oder Weiß, je
     * nachdem was den höheren Kontrast hat (WCAG, Kipppunkt bei L ≈ 0,18). Ohne Fassung bleibt die Farbe.
     */
    private fun adaptiveLabel(label: TextView, inset: Int) {
        val rect = android.graphics.RectF()
        var hell: Boolean? = null
        val listener = android.view.ViewTreeObserver.OnPreDrawListener {
            rect.set(0f, inset.toFloat(), label.width.toFloat(), (label.height - inset).toFloat())
            val l = app.lawnchair.wallpaper.LiWallpaper.luminanzUnter(label, rect, li.material.LiGlas.KLEIN.frostDp, false)
            if (l >= 0) {
                val jetzt = l > LABEL_KIPPPUNKT
                if (jetzt != hell) {
                    hell = jetzt
                    label.setTextColor(if (jetzt) Color.BLACK else Color.WHITE)
                }
            }
            true
        }
        label.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = v.viewTreeObserver.addOnPreDrawListener(listener)
            override fun onViewDetachedFromWindow(v: View) = v.viewTreeObserver.removeOnPreDrawListener(listener)
        })
    }

    /**
     * Kapsel-Knopf wie „Bearbeiten“/„Fertig“, auch für die Seitenübersicht. [prominent]: getönt wie
     * iOS 27 „Fertig“ (Kit „Regular – Small, Prominent=True“, LiGlas.GETOENT, Schrift weiß).
     */
    fun pillButton(labelRes: Int, prominent: Boolean = false, onClick: (View) -> Unit): TextView {
        return TextView(launcher).apply {
            setText(labelRes)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(if (prominent) Color.WHITE else launcher.getColor(R.color.lilaunch_jiggle_text))
            minHeight = dp(MIN_TOUCH_DP).toInt()
            gravity = Gravity.CENTER
            // Tippfläche 44 dp (HIG Standard, ad026645; vorher 34), sichtbar nur eine flachere Kapsel
            val visualInset = ((dp(MIN_TOUCH_DP) - dp(PILL_HEIGHT_DP)) / 2f).toInt()
            // Kleines Liquid Glass wie iOS 26/27 (5bcd0bf6), Werte und Ersatzfarbe in GlasVariante.KNOPF(_GETOENT)
            // (7c528076). 1c1dbf2f: Radius immer halbe Höhe (200 % Schrift)
            val plate = app.lawnchair.wallpaper.LiGlasFlaeche(
                this,
                if (prominent) app.lawnchair.wallpaper.GlasVariante.KNOPF_GETOENT else app.lawnchair.wallpaper.GlasVariante.KNOPF,
                app.lawnchair.wallpaper.GlasForm.kapsel(),
            )
            // Prüfliste 15: Glas leuchtet unter dem Finger und federt beim Drücken (GlassPress)
            app.lawnchair.ui.GlassPress.install(this) { x, y, s -> plate.setFinger(x, y, s) }
            // Schrift auf klarem Glas nach dem Grund wie iOS (6d191e64: „Bearbeiten“ schwarz auf dunklem Bild)
            if (!prominent) adaptiveLabel(this, visualInset)
            background = InsetDrawable(
                plate,
                0,
                visualInset,
                0,
                visualInset,
            )
            // 1c1dbf2f: erst nach dem Hintergrund, sonst übernimmt die View dessen Padding (links/rechts 0)
            // und der Text füllt die Kapsel ganz aus; iOS 18: ≈ 20 pt Innenabstand je Seite
            val h = dp(PILL_PADDING_DP).toInt()
            setPadding(h, visualInset, h, visualInset)
            setOnClickListener { onClick(it) }
            // Karte 926fb979: für TalkBack ausdrücklich ein Knopf
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            ViewCompat.setAccessibilityDelegate(
                this,
                object : AccessibilityDelegateCompat() {
                    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.className = Button::class.java.name
                    }
                },
            )
        }
    }


    /** „Bearbeiten“: dasselbe iOS-Menü wie beim langen Drücken (Michelle 0.2.57, S2). */
    private fun showEditMenu(anchor: View) {
        // Über Bildschirmkoordinaten, damit die translationY der Leiste zählt – das Menü hängt
        // unter „Bearbeiten“, der Knopf bleibt sichtbar (Michelle, Ars-Bild step-2)
        val a = IntArray(2)
        val d = IntArray(2)
        anchor.getLocationOnScreen(a)
        launcher.dragLayer.getLocationOnScreen(d)
        val onScreen = Rect(a[0] - d[0], a[1] - d[1], a[0] - d[0] + anchor.width, a[1] - d[1] + anchor.height)
        val items = listOf(
            CupertinoMenuView.Item(
                launcher.getText(R.string.lilaunch_jiggle_add_widget),
                ContextCompat.getDrawable(launcher, R.drawable.ic_widget),
            ) { WidgetGallery(launcher).show() }, // iOS-18-Galerie (82c8a286)
            // Wie iOS 18: Blatt mit Größe und Erscheinungsbild, der Wackelmodus bleibt
            CupertinoMenuView.Item(
                launcher.getText(R.string.lilaunch_jiggle_customize),
                ContextCompat.getDrawable(launcher, R.drawable.ic_palette),
            ) { CustomizeSheet(launcher).show() },
            CupertinoMenuView.Item(
                launcher.getText(R.string.lilaunch_jiggle_edit_pages),
                ContextCompat.getDrawable(launcher, R.drawable.lilaunch_ic_edit_pages),
            ) { openPageOverview() },
            // Nicht in iOS 18 (dort über den Sperrbildschirm); ohne das Lawnchair-Menü sonst nicht erreichbar
            CupertinoMenuView.Item(
                launcher.getText(R.string.wallpapers),
                ContextCompat.getDrawable(launcher, R.drawable.ic_wallpaper),
                group = 1,
            ) {
                exit()
                OptionsPopupView.startWallpaperPicker(anchor)
            },
            // e58f26b2: sonst einziger Weg über Android-Einstellungen › Standard-Apps (Olaf fand ihn nicht)
            CupertinoMenuView.Item(
                launcher.getText(R.string.settings_button_text),
                ContextCompat.getDrawable(launcher, R.drawable.ic_setting),
                group = 1,
            ) {
                exit()
                launcher.startActivity(Intent(launcher, PreferenceActivity::class.java))
            },
        )
        CupertinoMenuView(launcher).show(launcher.dragLayer, RectF(onScreen), items, dim = false)
    }

    companion object {
        // Geeicht am Messweg (drehung.py): 2,7 ergab im Mittel ±1,5–1,6°, iPhone ±2,7° (Michelle 0.2.167)
        private const val WIGGLE_DEGREES = 4.6
        private const val WIGGLE_PERIOD_MS = 262.5
        private const val WIGGLE_PERIOD_SPREAD_MS = 25.0
        // Anteil der dritten Oberschwingung: flacht die Spitzen ab (Verweilen an den Umkehrpunkten)
        private const val WIGGLE_DWELL = 0.12
        // Kontrast Weiß und Schwarz gleich bei Leuchtdichte ≈ 0,18 (1,05/(L+0,05) = (L+0,05)/0,05)
        private const val LABEL_KIPPPUNKT = 0.18
        // Kreisbahn des Mittelpunkts (SE 2: ±0,9 / ±1,3 px = ±0,45 / ±0,65 pt), Erstwerte zum Eichen
        private const val WIGGLE_ORBIT_X_DP = 0.5
        private const val WIGGLE_ORBIT_Y_DP = 0.7
        private const val BAR_SIDE_MARGIN_DP = 50f
        // HIG „Accessibility“: Tippfläche 44 × 44 (Minimum 28) – „Bearbeiten“/„Fertig“, „–“ und Bogen
        private const val MIN_TOUCH_DP = 44f
        private const val PILL_HEIGHT_DP = 27f
        private const val PILL_PADDING_DP = 20f

        private const val BAR_TOP_DP = 16f
        private const val BAR_GAP_DP = 2f
        private const val BAND_FALLBACK_DP = 24f
        private const val PILL_ALPHA = 220
        private const val BADGE_SIZE_DP = 22f
        private const val BADGE_INSET_DP = 4f
        private const val ARC_SIZE_DP = 28f
        private const val ARC_STROKE_DP = 4f
        private const val BADGE_MINUS_DP = 2.2f
    }
}
