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

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextPaint
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher3.R
import li.material.LiGlas
import li.material.LiMaterial
import li.material.LiMaterialEffekt
import li.material.LiMaterialRegel

/**
 * LiLaunch: Hinweisbox wie iOS 18 (UIAlertController, Stil „alert“): 270 pt breit und mittig,
 * Titel 17 pt fett, Text 13 pt, darunter die Aktionen mit Trennlinien (Michelle 19.10. zu 0.2.24,
 * Karte 15101fb6). Nach HIG „Alerts“: Eine Aktion steht neben „Abbrechen“ (Abbrechen vorn), mehrere
 * stehen untereinander mit „Abbrechen“ unten; „Abbrechen“ ist fett.
 */
class CupertinoAlert(private val context: Context) {

    class Action(val label: CharSequence, val destructive: Boolean = false, val onClick: () -> Unit)

    @JvmOverloads
    fun show(
        title: CharSequence,
        message: CharSequence?,
        actions: List<Action>,
        cancelLabel: CharSequence = context.getText(android.R.string.cancel),
        onCancel: () -> Unit = {},
    ) {
        // Durchscheinendes Theme: nur dann zeigt das System die Fensterunschärfe (Michelle 0.2.110, LiMenue)
        val dialog = Dialog(context, android.R.style.Theme_Translucent_NoTitleBar)
        dialog.setOnCancelListener { onCancel() }
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            // Material wie iOS 18: hell REGULAR, dunkel THICK (LiMaterial, Apples Vorlage), Unschärfe
            // vom System hinter dem Fenster; ohne Systemunschärfe die Ersatzfläche. Darüber Rand,
            // Innenglanz und Lichtkante von Liquid Glass (5bcd0bf6, HIG: Alerts nutzen „regular“)
            background = WindowMaterialDrawable(context, stufe(), dp(CORNER_DP), LiGlas.GROSS)
            clipToOutline = true
        }
        val side = dp(TEXT_SIDE_DP).toInt()
        box.addView(
            text(title, TITLE_SP, bold = true, color = context.getColor(R.color.lilaunch_jiggle_text)).apply {
                setPadding(side, dp(TITLE_TOP_DP).toInt(), side, if (message == null) dp(TEXT_BOTTOM_DP).toInt() else 0)
            },
        )
        if (message != null) {
            box.addView(
                text(message, MESSAGE_SP, bold = false, color = context.getColor(R.color.lilaunch_jiggle_text)).apply {
                    setPadding(side, dp(MESSAGE_TOP_DP).toInt(), side, dp(TEXT_BOTTOM_DP).toInt())
                },
            )
        }

        // Ohne weitere Aktion wird „Abbrechen“ zum einzigen Knopf, z. B. „OK“ bei einer Meldung
        val cancel = Action(cancelLabel, onClick = onCancel)
        box.addView(separator(horizontal = true))
        // Nebeneinander nur, wenn beide Beschriftungen in eine Hälfte passen (Michelle 0.2.27:
        // „Vom Home-Bildschirm entfernen“ brach dreizeilig um), sonst gestapelt
        if (actions.size == 1 && fitsHalf(cancel.label, bold = true) && fitsHalf(actions[0].label, bold = false)) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(button(dialog, cancel, bold = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(separator(horizontal = false))
            row.addView(button(dialog, actions[0], bold = false), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            box.addView(row)
        } else {
            for (action in actions) {
                box.addView(button(dialog, action, bold = false))
                box.addView(separator(horizontal = true))
            }
            box.addView(button(dialog, cancel, bold = true))
        }

        dialog.setContentView(box)
        dialog.window?.apply {
            // Umriss mit Ecken gibt der Unschärfe die Form der Box
            setBackgroundDrawable(
                GradientDrawable().apply {
                    cornerRadius = dp(CORNER_DP)
                    setColor(Color.TRANSPARENT)
                },
            )
            setLayout(dp(WIDTH_DP).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
            // Wie iOS abdunkeln – ohne FLAG_DIM_BEHIND wirkte die Stärke nicht (Michelle 0.2.57, D1)
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(DIM)
            LiMaterialEffekt.fensterUnschaerfe(this, stufe().aufloesen(context))
        }
        dialog.show()
    }

    private fun stufe() = if (LiMaterial.istDunkel(context)) LiMaterial.THICK else LiMaterial.REGULAR

    private fun fitsHalf(label: CharSequence, bold: Boolean): Boolean {
        val paint = TextPaint().apply {
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, BUTTON_SP, context.resources.displayMetrics)
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        return paint.measureText(label.toString()) <= dp(WIDTH_DP) / 2 - 2 * dp(BUTTON_SIDE_DP) - 1
    }

    private fun button(dialog: Dialog, action: Action, bold: Boolean) = text(
        action.label,
        BUTTON_SP,
        bold = bold,
        color = context.getColor(if (action.destructive) R.color.lilaunch_dialog_destructive else R.color.lilaunch_dialog_action),
    ).apply {
        minHeight = dp(BUTTON_HEIGHT_DP).toInt()
        setPadding(dp(BUTTON_SIDE_DP).toInt(), 0, dp(BUTTON_SIDE_DP).toInt(), 0)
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
    private fun separator(horizontal: Boolean) = View(context).apply {
        setBackgroundColor(context.getColor(R.color.lilaunch_alert_separator))
        layoutParams = if (horizontal) {
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
        } else {
            LinearLayout.LayoutParams(1, ViewGroup.LayoutParams.MATCH_PARENT)
        }
    }

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics)

    private companion object {
        const val WIDTH_DP = 270f
        const val CORNER_DP = 14f
        const val TEXT_SIDE_DP = 16f
        const val TITLE_TOP_DP = 19f
        const val MESSAGE_TOP_DP = 2f
        const val TEXT_BOTTOM_DP = 19f
        const val BUTTON_HEIGHT_DP = 44f
        const val BUTTON_SIDE_DP = 8f
        const val TITLE_SP = 17f
        const val MESSAGE_SP = 13f
        const val BUTTON_SP = 17f
        const val DIM = 0.3f
    }
}

/**
 * Fläche eines eigenen Fensters mit Fensterunschärfe: Helligkeit des Rezepts als schwarze Schicht,
 * darüber die Schichten; ohne Systemunschärfe die Ersatzfläche der Stufe. Mit [glas] zusätzlich
 * Innenglanz, Lichtkante und Randlinie (ab Android 13, sonst ohne).
 *
 * Die Unschärfe setzt das System hinter das Fenster, nicht in diese Leinwand: Mischmodi treffen
 * deshalb nur auf das, was hier schon gezeichnet ist. Die erste Schicht mischt sich mit einem leeren
 * Fenster und wirkt wie „normal“. Die Füllung von [LiGlas.GROSS] taugt so nur hell (≈ Weiß @73 %,
 * nah an REGULAR); dunkel würde sie ganz deckend (#1A1A1A, LIGHTEN) – dort bleibt das Rezept.
 */
class WindowMaterialDrawable @JvmOverloads constructor(
    private val context: Context,
    private val stufe: LiMaterial,
    private val cornerPx: Float,
    private val glas: LiGlas? = null,
) : android.graphics.drawable.Drawable() {
    private val path = android.graphics.Path()
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val layers = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val rect = android.graphics.RectF()

    // Typ Any, weil LiGlas.Pinsel erst ab Android 13 geladen werden darf (wie BackdropPainter)
    private var pinsel: Any? = null

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        rect.set(bounds)
        path.reset()
        path.addRoundRect(rect, cornerPx, cornerPx, android.graphics.Path.Direction.CW)
    }

    override fun draw(canvas: android.graphics.Canvas) {
        if (!LiMaterialRegel.unschaerfeMoeglich(context)) {
            paint.color = stufe.ersatz(context)
            canvas.drawPath(path, paint)
            drawGlassEdges(canvas)
            return
        }
        val dunkel = LiMaterial.istDunkel(context)
        val glassLayers = if (glas != null && !dunkel && LiGlas.moeglich()) glas.schichten(false) else null
        if (glassLayers != null) {
            // Eigener Pinsel: zeichnen() hinterlässt den Mischmodus der letzten Schicht (hier DARKEN)
            glassLayers.zeichnen(canvas, path, layers)
        } else {
            val rezept = stufe.rezept(context)
            if (rezept.helligkeit < 1f) {
                paint.color = Color.argb(((1f - rezept.helligkeit) * 255).toInt(), 0, 0, 0)
                canvas.drawPath(path, paint)
            }
            rezept.zeichnen(canvas, path, paint)
        }
        drawGlassEdges(canvas)
    }

    /** Innenglanz, Lichtkante und Randlinie; clipToOutline schneidet die äußere Hälfte des Rands ab (= Kit-Spread 0,5). */
    private fun drawGlassEdges(canvas: android.graphics.Canvas) {
        val glas = glas ?: return
        if (!LiGlas.moeglich() || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || rect.isEmpty) return
        if (!canvas.isHardwareAccelerated) return
        val dunkel = LiMaterial.istDunkel(context)
        val pinsel = pinsel(glas)
        canvas.drawPath(path, pinsel.kante(context, rect, cornerPx, 1f, dunkel))
        canvas.drawPath(path, pinsel.rand(context, 1f, dunkel))
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun pinsel(glas: LiGlas): LiGlas.Pinsel =
        (pinsel as LiGlas.Pinsel?) ?: LiGlas.Pinsel(glas).also { pinsel = it }

    override fun getOutline(outline: android.graphics.Outline) {
        outline.setRoundRect(bounds, cornerPx)
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
}
