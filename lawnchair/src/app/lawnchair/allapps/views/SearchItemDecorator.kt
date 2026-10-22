package app.lawnchair.allapps.views

import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import androidx.core.view.children
import androidx.recyclerview.widget.RecyclerView
import app.lawnchair.search.adapter.SearchAdapterItem
import com.android.launcher3.R
import com.android.launcher3.allapps.ActivityAllAppsContainerView

class SearchItemDecorator(private val appsView: ActivityAllAppsContainerView<*>) : RecyclerView.ItemDecoration() {
    private val context = appsView.context
    private val resources = context.resources

    private val searchDecorationPadding = resources.getDimensionPixelSize(R.dimen.search_decoration_padding)

    override fun getItemOffsets(
        outRect: Rect,
        view: View,
        parent: RecyclerView,
        state: RecyclerView.State,
    ) {
        outRect.inset(0, searchDecorationPadding)
    }

    override fun onDraw(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val adapterItems = appsView.mSearchRecyclerView.mApps.adapterItems
        val searchAdapterProvider = appsView.mainAdapterProvider
        drawIconPlatters(c, parent, adapterItems)
        parent.children.forEach { child ->
            val adapterPosition = parent.getChildAdapterPosition(child)
            if (adapterPosition >= 0 && adapterPosition < adapterItems.size) {
                val adapterItem = adapterItems[adapterPosition]
                val background = (adapterItem as? SearchAdapterItem)?.background
                if (background != null) {
                    val isHighlightedItem = child == searchAdapterProvider.highlightedItem
                    val inputHasFocus = appsView.searchUiManager.editText?.hasFocus() == true
                    val isFocused = isHighlightedItem && inputHasFocus
                    background.draw(c, child, isFocused)
                }
            }
        }
    }

    // LiLaunch (f5290c23): eine Glasplatte je Reihe App-Vorschläge (iOS „Siri-Vorschläge“) statt
    // einzelner Flächen je Symbol – Reihe = Symbole mit gleicher Oberkante
    private val platterRows = HashMap<Int, android.graphics.RectF>()

    private fun drawIconPlatters(c: Canvas, parent: RecyclerView, adapterItems: List<*>) {
        platterRows.clear()
        var background: SearchItemBackground? = null
        parent.children.forEach { child ->
            if (child !is SearchResultIcon) return@forEach
            val position = parent.getChildAdapterPosition(child)
            val item = adapterItems.getOrNull(position) as? SearchAdapterItem ?: return@forEach
            background = background ?: item.background
            val top = (child.top + child.translationY).toInt()
            val rect = platterRows.getOrPut(top) {
                android.graphics.RectF(child.left.toFloat(), top.toFloat(), child.right.toFloat(), top + child.height.toFloat())
            }
            rect.union(child.left.toFloat(), top.toFloat(), child.right.toFloat(), top + child.height.toFloat())
        }
        val bg = background ?: return
        // Platte über die volle Breite der Liste wie bei iOS, nicht nur über die belegten Zellen
        val side = searchDecorationPadding.toFloat()
        // Untereinanderliegende Reihen bilden eine Platte wie bei iOS (acht Vorschläge = zwei Reihen,
        // eine Fläche); getrennt nur durch eine Überschrift oder andere Ergebnisse dazwischen
        val gap = PLATTER_MERGE_GAP_DP * resources.displayMetrics.density
        val merged = ArrayList<android.graphics.RectF>()
        for (rect in platterRows.values.sortedBy { it.top }) {
            val last = merged.lastOrNull()
            if (last != null && rect.top - last.bottom <= gap) last.union(rect) else merged.add(android.graphics.RectF(rect))
        }
        for (rect in merged) {
            rect.left = parent.paddingLeft + side
            rect.right = parent.width - parent.paddingRight - side
            if (!bg.drawIconPlatter(c, parent, rect)) return
        }
    }

    private companion object {
        const val PLATTER_MERGE_GAP_DP = 16f
    }
}
