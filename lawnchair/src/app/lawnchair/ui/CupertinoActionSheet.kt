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

package app.lawnchair.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher3.R

/**
 * LiLaunch: Aktionsblatt wie iOS 26/27 (UIAlertController, Stil „actionSheet“, HIG „Action sheets“,
 * Karte b3a754d4): unten eine Karte, darin der optionale Titel 13 pt grau und die Aktionen als graue
 * Kapseln untereinander (wie [CupertinoAlert]); „Abbrechen“ als letzte Kapsel, mit größerem Abstand
 * abgesetzt (HIG: „Place the Cancel button at the bottom“). Belegt (Kit iOS 27): Knöpfe Semibold,
 * keine 10-pt-Lücke mehr zwischen Titel und Aktionen, Glas groß 34 pt Ecke, Glas klein 48 pt hoch.
 * Annahmen bis Michelle am iPhone misst: Abstände, Schrift 17 pt, Seitenrand, „Abbrechen“ in
 * derselben Karte. iOS 26 zeigt Rückfragen am Auslöser als Blase – die Aufrufer übergeben keinen
 * Auslöser, deshalb bleibt das Blatt unten.
 */
class CupertinoActionSheet(private val context: Context) {

    fun show(title: CharSequence?, actions: List<CupertinoAlert.Action>) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(CORNER_DP)
                setColor(context.getColor(R.color.lilaunch_alert_material))
            }
            clipToOutline = true
            val inset = dp(CORNER_DP - BUTTON_HEIGHT_DP / 2).toInt()
            setPadding(inset, inset, inset, inset)
        }
        if (title != null) {
            card.addView(
                text(title, TITLE_SP, color = context.getColor(R.color.lilaunch_alert_secondary_text)).apply {
                    val side = dp(TITLE_SIDE_DP).toInt()
                    setPadding(side, dp(TITLE_TOP_DP).toInt(), side, dp(TITLE_BOTTOM_DP).toInt())
                },
            )
        }
        actions.forEachIndexed { i, action ->
            card.addView(button(dialog, action, isCancel = false), buttonParams(if (i > 0) GAP_DP else 0f))
        }
        val cancel = CupertinoAlert.Action(context.getText(android.R.string.cancel)) {}
        card.addView(button(dialog, cancel, isCancel = true), buttonParams(if (actions.isEmpty()) 0f else CANCEL_GAP_DP))

        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        column.addView(card)
        val side = dp(SIDE_DP).toInt()
        // Über die Gestenleiste heben (Michelle 0.2.49/0.2.51: „Abbrechen“ lag in der Gestenzone).
        // Bei Gestensteuerung ist navigationBars 0, die Zone steckt in mandatorySystemGestures. Der
        // Dialog bekommt die Insets nicht zuverlässig – Wert aus dem aufrufenden Fenster nehmen.
        val navBottom = (context as? Activity)?.window?.decorView?.rootWindowInsets?.let(::bottomInset) ?: 0
        column.setPadding(side, 0, side, side + navBottom)
        column.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(side, 0, side, side + maxOf(navBottom, bottomInset(insets)))
            insets
        }

        dialog.setContentView(column)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(DIM)
            setDecorFitsSystemWindows(false)
        }
        dialog.show()
    }

    private fun bottomInset(insets: WindowInsets) = maxOf(
        insets.getInsets(WindowInsets.Type.navigationBars()).bottom,
        insets.getInsets(WindowInsets.Type.mandatorySystemGestures()).bottom,
    )

    private fun buttonParams(topDp: Float) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(topDp).toInt()
        }

    /** Kapsel wie in [CupertinoAlert]: „Abbrechen“ in Textfarbe, Aktionen blau, destruktive rot. */
    private fun button(dialog: Dialog, action: CupertinoAlert.Action, isCancel: Boolean) = text(
        action.label,
        BUTTON_SP,
        color = context.getColor(
            when {
                action.destructive -> R.color.lilaunch_dialog_destructive
                isCancel -> R.color.lilaunch_jiggle_text
                else -> R.color.lilaunch_dialog_action
            },
        ),
    ).apply {
        typeface = semiboldTypeface()
        minHeight = dp(BUTTON_HEIGHT_DP).toInt()
        val pad = dp(BUTTON_SIDE_DP).toInt()
        setPadding(pad, 0, pad, 0)
        background = capsuleButtonBackground(context)
        setOnClickListener {
            dialog.dismiss()
            action.onClick()
        }
    }

    private fun text(value: CharSequence, sizeSp: Float, color: Int) = TextView(context).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics)

    private companion object {
        const val SIDE_DP = 8f

        // Kit iOS 27: Glas Regular groß 34 pt Ecke, klein 48 pt hoch; Rand = 34 − 24 = 10, konzentrisch
        const val CORNER_DP = 34f
        const val BUTTON_HEIGHT_DP = 48f

        // Annahmen (nicht belegt): Abstand der Kapseln, „Abbrechen“ abgesetzt, Schrift wie Alert-Knöpfe
        const val GAP_DP = 8f
        const val CANCEL_GAP_DP = 16f
        const val BUTTON_SIDE_DP = 16f
        const val BUTTON_SP = 17f
        const val TITLE_SP = 13f
        const val TITLE_SIDE_DP = 16f

        // Kit iOS 27: „Removed 10pt gap between Title/Message and actions“ – unten nur ein kleiner Rest
        const val TITLE_TOP_DP = 8f
        const val TITLE_BOTTOM_DP = 8f
        const val DIM = 0.3f
    }
}
