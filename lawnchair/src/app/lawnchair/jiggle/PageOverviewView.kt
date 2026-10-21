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

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import app.lawnchair.LawnchairLauncher
import app.lawnchair.ui.CupertinoAlert
import app.lawnchair.wallpaper.LiWallpaper
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.CellLayout
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.views.BaseDragLayer

/**
 * LiLaunch: Seiten bearbeiten wie iOS 18 (Apple Support 108324, Karte da57d6a4). Im Wackelmodus
 * öffnet ein Tipp auf die Seitenpunkte diese Übersicht: alle Seiten als verkleinerte Bilder im
 * Raster, darunter ein Haken (eingeblendet) oder leerer Kreis (ausgeblendet). Halten und Ziehen
 * ordnet um, ausgeblendete Seiten tragen ein „–“ zum Entfernen. „Fertig“ führt zurück in den
 * Wackelmodus. Eine wählbare Startseite gibt es wie bei iOS nicht.
 */
class PageOverviewView(private val launcher: LawnchairLauncher) : AbstractFloatingView(launcher, null) {

    private class Page(val screenId: Int, val thumbnail: Bitmap)

    private val workspace = launcher.workspace
    private val pages = ArrayList<Page>()
    private val content = FrameLayout(launcher)
    private val grid = RecyclerView(launcher)
    private val adapter = PageAdapter()
    private var backdropReady = false
    private var backdropAnimator: ValueAnimator? = null
    private var backdropProgress = 0f

    init {
        orientation = VERTICAL
        // Tipp auf eine freie Stelle = Fertig
        content.setOnClickListener { close(true) }
        addView(content, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    fun show() {
        val dragLayer = launcher.dragLayer
        val starts = workspace.reorderablePageGroupStarts
        val size = thumbnailSize(dragLayer, starts.size())
        for (i in 0 until starts.size()) {
            val screenId = workspace.getScreenIdForPageIndex(starts[i])
            val layout = workspace.getScreenWithId(screenId) ?: continue
            pages += Page(screenId, snapshot(layout, size.first, size.second))
        }

        grid.layoutManager = GridLayoutManager(launcher, spanCount(pages.size))
        grid.adapter = adapter
        grid.overScrollMode = OVER_SCROLL_NEVER
        grid.clipToPadding = false
        ItemTouchHelper(DragCallback()).attachToRecyclerView(grid)
        val side = dp(SIDE_MARGIN_DP).toInt()
        content.addView(
            grid,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER).apply {
                leftMargin = side
                rightMargin = side
            },
        )

        // ad026645: „Fertig“ getönt wie im Wackelmodus (Kit Small Prominent)
        val done = launcher.jiggleMode.pillButton(R.string.lilaunch_jiggle_done, prominent = true) { close(true) }
        val bars = dragLayer.rootWindowInsets?.getInsets(WindowInsets.Type.systemBars())
        content.addView(
            done,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
                topMargin = dp(DONE_TOP_DP).toInt()
                rightMargin = dp(DONE_SIDE_DP).toInt()
                bottomMargin = bars?.bottom ?: 0
            },
        )

        val lp = BaseDragLayer.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        lp.ignoreInsets = true
        dragLayer.addView(this, lp)
        mIsOpen = true

        backdropReady = launcher.prepareFolderBackdrop()
        // Wie der geöffnete Ordner: mit unscharfer Fassung leicht, ohne sie stärker abgedunkelt,
        // damit vom Startbildschirm darunter nichts durchscheint (Michelle 0.2.45)
        val dark = Utilities.isDarkTheme(launcher)
        val scrim = when {
            backdropReady -> if (dark) 0.4f else 0.25f
            else -> if (dark) 0.6f else 0.45f
        }
        setBackgroundColor(ColorUtils.setAlphaComponent(Color.BLACK, (scrim * 255).toInt()))
        launcher.jiggleMode.fadeHomeForOverview(true, OPEN_MS)
        alpha = 0f
        grid.scaleX = START_SCALE
        grid.scaleY = START_SCALE
        animate().alpha(1f).setDuration(OPEN_MS).start()
        grid.animate().scaleX(1f).scaleY(1f).setDuration(OPEN_MS).start()
        animateBackdrop(1f, OPEN_MS)
    }

    /** Seitenbild im Seitenverhältnis des Bildschirms: Hintergrund (unscharfe Fassung) + Belegung. */
    private fun thumbnailSize(dragLayer: View, count: Int): Pair<Int, Int> {
        val spans = spanCount(count)
        val available = dragLayer.width - 2 * dp(SIDE_MARGIN_DP) - spans * 2 * dp(CELL_PADDING_DP)
        val width = (available / spans).toInt().coerceAtLeast(1)
        val height = (width.toFloat() * dragLayer.height / dragLayer.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
        return width to height
    }

    private fun snapshot(layout: CellLayout, width: Int, height: Int): Bitmap {
        val dragLayer = launcher.dragLayer
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val scale = width.toFloat() / dragLayer.width.coerceAtLeast(1)
        val clip = Path().apply {
            val r = width * CORNER_FRACTION
            addRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), r, r, Path.Direction.CW)
        }
        canvas.clipPath(clip)
        val background = LiWallpaper.surfaceBitmap()
        if (background != null) {
            canvas.drawBitmap(background, null, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            canvas.drawColor(ColorUtils.setAlphaComponent(launcher.getColor(R.color.lilaunch_dock_material), FALLBACK_ALPHA))
        }
        // Eine ausgeblendete Seite war vielleicht nie gelayoutet (GONE seit dem Start)
        if (layout.width == 0 || layout.height == 0) {
            val w = workspace.width - workspace.paddingLeft - workspace.paddingRight
            val h = workspace.height - workspace.paddingTop - workspace.paddingBottom
            layout.measure(
                MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY),
            )
            layout.layout(0, 0, w, h)
        }
        // Lage der Seite auf dem Bildschirm wie die gerade sichtbare Seite
        val origin = IntArray(2)
        workspace.getLocationInWindow(origin)
        val root = IntArray(2)
        dragLayer.getLocationInWindow(root)
        canvas.scale(scale, scale)
        canvas.translate(
            (origin[0] - root[0] + workspace.paddingLeft).toFloat(),
            (origin[1] - root[1] + layout.top).toFloat(),
        )
        layout.draw(canvas)
        return bitmap
    }

    private fun spanCount(count: Int) = if (count <= 4) 2 else 3

    private fun animateBackdrop(to: Float, duration: Long) {
        if (!backdropReady) return
        backdropAnimator?.cancel()
        backdropAnimator = ValueAnimator.ofFloat(backdropProgress, to).apply {
            this.duration = duration
            addUpdateListener {
                backdropProgress = it.animatedValue as Float
                launcher.setFolderBlurProgress(backdropProgress)
            }
            start()
        }
    }

    private fun toggleHidden(position: Int) {
        val hidden = !workspace.isReorderablePageGroupHidden(position)
        if (workspace.setReorderablePageGroupHidden(position, hidden)) {
            adapter.notifyItemChanged(position)
        } else {
            // Die letzte sichtbare Seite bleibt
            grid.performHapticFeedback(HapticFeedbackConstants.REJECT)
        }
    }

    private fun confirmRemove(position: Int) {
        CupertinoAlert(launcher).show(
            launcher.getString(R.string.lilaunch_page_remove_title),
            launcher.getString(R.string.lilaunch_page_remove_message),
            listOf(
                CupertinoAlert.Action(launcher.getText(R.string.lilaunch_page_remove_action), destructive = true) {
                    val index = pages.indexOfFirst { it.screenId == pages.getOrNull(position)?.screenId }
                    if (index >= 0 && workspace.removeHiddenReorderablePageGroup(index)) {
                        pages.removeAt(index)
                        adapter.notifyItemRemoved(index)
                        (grid.layoutManager as GridLayoutManager).spanCount = spanCount(pages.size)
                    }
                },
            ),
        )
    }

    override fun handleClose(animate: Boolean) {
        animate().cancel()
        mIsOpen = false
        launcher.jiggleMode.fadeHomeForOverview(false, if (animate) CLOSE_MS else 0L)
        if (!animate) {
            backdropAnimator?.cancel()
            if (backdropReady) launcher.setFolderBlurProgress(0f)
            removeFromParent()
            return
        }
        animateBackdrop(0f, CLOSE_MS)
        grid.animate().scaleX(START_SCALE).scaleY(START_SCALE).setDuration(CLOSE_MS).start()
        animate().alpha(0f).setDuration(CLOSE_MS).setListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) = removeFromParent()
        }).start()
    }

    private fun removeFromParent() {
        (parent as? ViewGroup)?.removeView(this)
        pages.forEach { it.thumbnail.recycle() }
        pages.clear()
    }

    override fun isOfType(type: Int) = type and TYPE_OPTIONS_POPUP_DIALOG != 0

    // Berührungen behandelt die Übersicht selbst (Raster, Fertig, freie Fläche)
    override fun onControllerInterceptTouchEvent(ev: MotionEvent) = false

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private inner class DragCallback : ItemTouchHelper.SimpleCallback(
        ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
        0,
    ) {
        override fun isLongPressDragEnabled() = true

        override fun onMove(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
            val from = viewHolder.bindingAdapterPosition
            val to = target.bindingAdapterPosition
            if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
            if (!workspace.moveReorderablePageGroup(from, to)) return false
            pages.add(to, pages.removeAt(from))
            adapter.notifyItemMoved(from, to)
            return true
        }

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

        override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
            super.onSelectedChanged(viewHolder, actionState)
            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                viewHolder?.itemView?.animate()?.scaleX(DRAG_SCALE)?.scaleY(DRAG_SCALE)?.setDuration(LIFT_MS)?.start()
            }
        }

        override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
            super.clearView(recyclerView, viewHolder)
            viewHolder.itemView.animate().scaleX(1f).scaleY(1f).setDuration(LIFT_MS).start()
            // Positionen haben sich verschoben – Beschriftungen „Seite n“ neu
            adapter.notifyItemRangeChanged(0, pages.size)
        }
    }

    private class Holder(
        root: View,
        val thumbnail: ImageView,
        val minus: ImageView,
        val check: ImageView,
    ) : RecyclerView.ViewHolder(root)

    private inner class PageAdapter : RecyclerView.Adapter<Holder>() {
        override fun getItemCount() = pages.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val pad = dp(CELL_PADDING_DP).toInt()
            // Sichtbar 24 dp, Tippfläche 44 dp (HIG); die Mitte bleibt an der Bildecke. Die Fläche
            // liegt ganz im Rahmen – was über ein Elternteil hinausragt, bekommt keine Berührung
            // (Michelle 0.2.46: nur 26 dp wirksam).
            val badgeSize = dp(MINUS_TOUCH_DP).toInt()
            val minusInset = ((badgeSize - dp(MINUS_DP)) / 2).toInt()
            val minusOffset = (dp(MINUS_DP) / 3 + minusInset).toInt().coerceAtMost(pad)
            val root = LinearLayout(launcher).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(pad - minusOffset, pad - minusOffset, pad - minusOffset, pad)
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val frame = FrameLayout(launcher).apply { setPadding(minusOffset, minusOffset, minusOffset, 0) }
            val thumbnail = ImageView(launcher).apply {
                adjustViewBounds = true
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            frame.addView(thumbnail, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val minus = ImageView(launcher).apply {
                setPadding(minusInset, minusInset, minusInset, minusInset)
                setImageDrawable(
                    MinusBadgeDrawable(
                        launcher.getColor(R.color.lilaunch_jiggle_badge),
                        launcher.getColor(R.color.lilaunch_jiggle_text),
                        dp(MINUS_THICKNESS_DP),
                    ),
                )
            }
            frame.addView(
                minus,
                FrameLayout.LayoutParams(badgeSize, badgeSize, Gravity.TOP or Gravity.START),
            )
            frame.clipChildren = false
            root.clipChildren = false
            root.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val touch = dp(CHECK_TOUCH_DP).toInt()
            val check = ImageView(launcher).apply {
                val inset = ((touch - dp(CHECK_DP)) / 2).toInt()
                setPadding(inset, inset, inset, inset)
            }
            root.addView(check, LinearLayout.LayoutParams(touch, touch).apply { topMargin = dp(CHECK_GAP_DP).toInt() })
            return Holder(root, thumbnail, minus, check)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val page = pages[position]
            val hidden = workspace.isReorderablePageGroupHidden(position)
            val title = launcher.getString(R.string.lilaunch_page_n, position + 1)
            holder.thumbnail.setImageBitmap(page.thumbnail)
            holder.thumbnail.contentDescription = title
            holder.check.setImageResource(if (hidden) R.drawable.lilaunch_ic_page_hidden else R.drawable.lilaunch_ic_page_shown)
            holder.check.contentDescription = title
            holder.check.accessibilityDelegate = object : AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = CheckBox::class.java.name
                    info.isCheckable = true
                    // Zustand beim Abfragen lesen, nicht beim Binden (Michelle 0.2.84: checked=true
                    // trotz abgewählter Seite)
                    val index = holder.bindingAdapterPosition
                    info.isChecked = index == RecyclerView.NO_POSITION ||
                        !workspace.isReorderablePageGroupHidden(index)
                }
            }
            holder.check.setOnClickListener {
                val index = holder.bindingAdapterPosition
                if (index != RecyclerView.NO_POSITION) toggleHidden(index)
            }
            // Wie iOS: nur ausgeblendete Seiten lassen sich entfernen
            holder.minus.visibility = if (hidden) VISIBLE else GONE
            holder.minus.contentDescription = launcher.getString(R.string.lilaunch_page_remove_n, position + 1)
            holder.minus.setOnClickListener {
                val index = holder.bindingAdapterPosition
                if (index != RecyclerView.NO_POSITION) confirmRemove(index)
            }
            // Ein Tipp aufs Seitenbild tut nichts (kein Schließen wie die freie Fläche)
            holder.thumbnail.setOnClickListener { }
        }
    }

    private companion object {
        const val FALLBACK_ALPHA = 0x99
        const val SIDE_MARGIN_DP = 24f
        // Platz für die 44-dp-Tippfläche des „–“, die über die Bildecke hinausragt
        const val CELL_PADDING_DP = 18f
        const val CORNER_FRACTION = 0.1f
        const val CHECK_DP = 24f
        const val CHECK_TOUCH_DP = 44f
        const val CHECK_GAP_DP = 4f
        const val MINUS_DP = 24f
        const val MINUS_TOUCH_DP = 44f
        const val MINUS_THICKNESS_DP = 2.2f
        // Gleiche Höhe wie „Fertig“ im Wackelmodus (Michelle 0.2.116: ≈ 5 dp zu hoch)
        const val DONE_TOP_DP = 13f
        // Wie „Fertig“ im Wackelmodus (JiggleMode.BAR_SIDE_MARGIN_DP), Michelle c9d8ee28 Punkt 11
        const val DONE_SIDE_DP = 50f
        const val START_SCALE = 1.08f
        const val DRAG_SCALE = 1.06f
        const val OPEN_MS = 250L
        const val CLOSE_MS = 200L
        const val LIFT_MS = 150L
    }
}
