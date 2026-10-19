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
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher3.R

/**
 * LiLaunch: Aktionsblatt wie iOS 18 (UIAlertController, Stil „actionSheet“, HIG „Action sheets“):
 * unten, seitlich 8 pt Abstand, Aktionen in einer Gruppe mit 14 pt Ecken und Trennlinien, darunter
 * mit 8 pt Abstand „Abbrechen“ fett in eigener Gruppe. Schrift 20 pt, optionaler Titel 13 pt grau.
 */
class CupertinoActionSheet(private val context: Context) {

    fun show(title: CharSequence?, actions: List<CupertinoAlert.Action>) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val group = group()
        if (title != null) {
            group.addView(
                text(title, TITLE_SP, bold = false, color = context.getColor(R.color.lilaunch_alert_secondary_text)).apply {
                    val side = dp(TITLE_SIDE_DP).toInt()
                    setPadding(side, dp(TITLE_VERTICAL_DP).toInt(), side, dp(TITLE_VERTICAL_DP).toInt())
                },
            )
            group.addView(separator())
        }
        actions.forEachIndexed { i, action ->
            if (i > 0) group.addView(separator())
            group.addView(button(dialog, action, bold = false))
        }
        column.addView(group)

        val cancelGroup = group()
        cancelGroup.addView(button(dialog, CupertinoAlert.Action(context.getText(android.R.string.cancel)) {}, bold = true))
        column.addView(
            cancelGroup,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(GAP_DP).toInt()
            },
        )
        val side = dp(SIDE_DP).toInt()
        column.setPadding(side, 0, side, side)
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

    private fun group() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            cornerRadius = dp(CORNER_DP)
            setColor(context.getColor(R.color.lilaunch_alert_material))
        }
        clipToOutline = true
    }

    private fun button(dialog: Dialog, action: CupertinoAlert.Action, bold: Boolean) = text(
        action.label,
        BUTTON_SP,
        bold = bold,
        color = context.getColor(if (action.destructive) R.color.lilaunch_dialog_destructive else R.color.lilaunch_dialog_action),
    ).apply {
        minHeight = dp(BUTTON_HEIGHT_DP).toInt()
        val ripple = TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
        setBackgroundResource(ripple.resourceId)
        setOnClickListener {
            dialog.dismiss()
            action.onClick()
        }
    }

    private fun text(value: CharSequence, sizeSp: Float, bold: Boolean, color: Int) = TextView(context).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    /** 0,33 pt bei iOS = eine Gerätezeile. */
    private fun separator() = View(context).apply {
        setBackgroundColor(context.getColor(R.color.lilaunch_alert_separator))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
    }

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics)

    private companion object {
        const val SIDE_DP = 8f
        const val GAP_DP = 8f
        const val CORNER_DP = 14f
        const val BUTTON_HEIGHT_DP = 57f
        const val BUTTON_SP = 20f
        const val TITLE_SP = 13f
        const val TITLE_SIDE_DP = 16f
        const val TITLE_VERTICAL_DP = 14f
        const val DIM = 0.3f
    }
}
