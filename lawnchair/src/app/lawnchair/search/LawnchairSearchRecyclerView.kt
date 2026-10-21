package app.lawnchair.search

import android.content.Context
import android.util.AttributeSet
import com.android.launcher3.R
import com.android.launcher3.allapps.SearchRecyclerView

class LawnchairSearchRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
    defStyleRes: Int = 0,
) : SearchRecyclerView(context, attrs, defStyleAttr, defStyleRes) {

    override fun setPadding(left: Int, top: Int, right: Int, bottom: Int) {
        // LiLaunch (f5290c23): volle Breite mit 16 pt Rand wie Spotlight (Michelle 0.2.171: Spalte erst
        // ab x 284 von 1080) statt des App-Übersicht-Rands × Faktor
        if (li.material.LiMaterialRegel.unschaerfeMoeglich(context)) {
            val side = (SPOTLIGHT_SIDE_DP * resources.displayMetrics.density).toInt()
            // Das Suchfeld steht unten (AllAppsSearchInput): oben kein Platz für es, unten so viel, dass
            // die letzten Treffer über dem Feld enden
            val field = resources.getDimensionPixelSize(R.dimen.search_box_height) + side
            super.setPadding(side, side / 2, side, bottom + field)
            clipToPadding = false
            return
        }
        val extraPadding = resources.getDimensionPixelSize(R.dimen.search_result_recycler_view_padding)
        super.setPadding(left + extraPadding, top, right + extraPadding, bottom)
    }

    private companion object {
        const val SPOTLIGHT_SIDE_DP = 16f
    }
}
