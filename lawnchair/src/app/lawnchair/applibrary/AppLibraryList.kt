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

import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import app.lawnchair.LawnchairLauncher
import com.android.launcher3.model.data.AppInfo
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/**
 * LiLaunch (Karte 582a1950): Alphabetische Liste der App-Mediathek wie iOS 18 – Tipp ins Suchfeld
 * oder Wischen nach unten in der Mediathek. Abschnitte „#“ und A–Z, rechts die Buchstabenleiste
 * (Richard 20.10. aus Apples Vorlage: 16 breit, SF Pro Semibold 11, 13 je Buchstabe). Startbar,
 * nicht löschbar. Filtert beim Tippen (Namensanfang und Wortanfänge zuerst, dann enthält).
 */
class AppLibraryList(
    private val launcher: LawnchairLauncher,
    private val textColor: Int,
    private val unit: Float,
    /** Gedrückthalten einer Zeile (ffc0c1bf): Menü und Ziehen auf den Home-Bildschirm, mit dem Symbol als Ziehbild. */
    private val onLongPress: (View, AppInfo) -> Boolean = { _, _ -> false },
) : FrameLayout(launcher) {

    private val scroll = ScrollView(launcher)
    private val rows = LinearLayout(launcher)
    private val index = LinearLayout(launcher)
    private val headers = LinkedHashMap<String, View>()
    private var apps: List<AppInfo> = emptyList()

    // Gefaltete Namen (ohne Akzente, klein) je App, einmal je setApps statt bei jedem Vergleich (84c4b547)
    private val folded = HashMap<AppInfo, String>()
    private val collator = Collator.getInstance()

    init {
        rows.orientation = LinearLayout.VERTICAL
        scroll.isVerticalScrollBarEnabled = false
        scroll.overScrollMode = OVER_SCROLL_NEVER
        scroll.clipToPadding = false
        scroll.addView(rows, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(scroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        index.orientation = LinearLayout.VERTICAL
        index.gravity = Gravity.CENTER_HORIZONTAL
        addView(index, LayoutParams((INDEX_W_PT * unit).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL))
        index.setOnTouchListener { v, ev -> onIndexTouch(v, ev) }
    }

    /** Abstand oben (unter dem stehenden Suchfeld) und unten (Navigationsleiste). */
    fun setInsets(top: Int, bottom: Int) {
        scroll.setPadding(0, top, 0, bottom)
    }

    fun setApps(list: List<AppInfo>) {
        apps = list.sortedWith { a, b -> collator.compare(a.title.toString(), b.title.toString()) }
        folded.clear()
        apps.forEach { folded[it] = fold(it.title.toString()) }
        filter("")
    }

    private fun foldedTitle(app: AppInfo) = folded.getOrPut(app) { fold(app.title.toString()) }

    /** Baut die Liste für [query]; leer = alle Apps mit Abschnitten und Buchstabenleiste. */
    fun filter(query: String) {
        rows.removeAllViews()
        headers.clear()
        val q = fold(query.trim())
        if (q.isEmpty()) {
            var section: String? = null
            apps.forEach { app ->
                val s = sectionOf(app)
                if (s != section) {
                    section = s
                    val header = header(s)
                    headers[s] = header
                    rows.addView(header)
                }
                rows.addView(row(app))
            }
            buildIndex()
            index.visibility = VISIBLE
        } else {
            // Namensanfang, dann Wortanfang, dann irgendwo enthalten – jeweils alphabetisch
            val ranked = apps.mapNotNull { app ->
                val name = foldedTitle(app)
                when {
                    name.startsWith(q) -> 0 to app
                    name.split(' ', '-', '.').any { it.startsWith(q) } -> 1 to app
                    name.contains(q) -> 2 to app
                    else -> null
                }
            }.sortedBy { it.first }.map { it.second }
            ranked.forEach { rows.addView(row(it)) }
            if (ranked.isEmpty()) {
                // Wie iOS: leere Trefferliste sagt es (Michelle 0.2.81)
                rows.addView(TextView(launcher).apply {
                    text = launcher.getString(com.android.launcher3.R.string.lilaunch_library_no_results)
                    setTextColor(textColor)
                    alpha = 0.6f
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, ROW_TEXT_PT * unit)
                    setPadding(0, (ROW_H_PT * unit).toInt(), 0, 0)
                })
            }
            index.visibility = GONE
        }
        scroll.scrollTo(0, 0)
    }

    private fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
        .replace(MARKS, "").lowercase(Locale.getDefault())

    private fun sectionOf(app: AppInfo): String {
        val first = foldedTitle(app).firstOrNull()?.uppercaseChar() ?: return "#"
        return if (first in 'A'..'Z') first.toString() else "#"
    }

    private fun header(letter: String) = TextView(launcher).apply {
        text = letter
        setTextColor(textColor)
        alpha = 0.6f
        setTextSize(TypedValue.COMPLEX_UNIT_PX, HEADER_PT * unit)
        typeface = Typeface.create(Typeface.DEFAULT, 600, false)
        setPadding((SIDE_PT * unit).toInt(), (HEADER_TOP_PT * unit).toInt(), 0, (4 * unit).toInt())
        isFocusable = false
    }

    private fun row(app: AppInfo): View {
        val row = LinearLayout(launcher)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding((SIDE_PT * unit).toInt(), 0, ((SIDE_PT + INDEX_W_PT) * unit).toInt(), 0)
        val icon = ImageView(launcher)
        icon.setImageDrawable(app.newIcon(launcher, 0))
        icon.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        val size = (ROW_ICON_PT * unit).toInt()
        row.addView(icon, LinearLayout.LayoutParams(size, size))
        val name = TextView(launcher)
        name.text = app.title
        name.setTextColor(textColor)
        name.setTextSize(TypedValue.COMPLEX_UNIT_PX, ROW_TEXT_PT * unit)
        name.maxLines = 1
        name.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        row.addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            leftMargin = (ROW_GAP_PT * unit).toInt()
        })
        row.contentDescription = app.title
        row.tag = app
        row.isClickable = true
        row.setOnClickListener { launcher.startActivitySafely(icon, app.intent, app) }
        icon.tag = app
        row.setOnLongClickListener { onLongPress(icon, app) }
        row.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (ROW_H_PT * unit).toInt())
        return row
    }

    private fun buildIndex() {
        index.removeAllViews()
        (listOf("#") + ('A'..'Z').map { it.toString() }).forEach { letter ->
            index.addView(TextView(launcher).apply {
                text = letter
                gravity = Gravity.CENTER
                setTextColor(launcher.getColor(com.android.launcher3.R.color.lilaunch_dialog_action))
                setTextSize(TypedValue.COMPLEX_UNIT_PX, INDEX_TEXT_PT * unit)
                typeface = Typeface.create(Typeface.DEFAULT, 600, false)
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (INDEX_STEP_PT * unit).toInt()))
        }
    }

    private var lastLetter: String? = null

    /** Finger über der Buchstabenleiste: zum Abschnitt springen (fehlt er, zum nächsten danach). */
    private fun onIndexTouch(v: View, ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            lastLetter = null
            return true
        }
        val count = index.childCount.takeIf { it > 0 } ?: return true
        val i = (ev.y / v.height * count).toInt().coerceIn(0, count - 1)
        val letters = listOf("#") + ('A'..'Z').map { it.toString() }
        val target = letters.drop(i).firstOrNull { headers.containsKey(it) } ?: return true
        if (target != lastLetter) {
            lastLetter = target
            headers[target]?.let { scroll.scrollTo(0, it.top) }
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        return true
    }

    private companion object {
        val MARKS = Regex("\\p{M}")
        const val SIDE_PT = 20f
        const val HEADER_PT = 13f
        const val HEADER_TOP_PT = 14f
        const val ROW_H_PT = 56f
        const val ROW_ICON_PT = 40f
        const val ROW_GAP_PT = 14f
        const val ROW_TEXT_PT = 17f
        const val INDEX_W_PT = 16f
        const val INDEX_TEXT_PT = 11f
        const val INDEX_STEP_PT = 13f
    }
}
