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
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher3.R
import li.material.LiGlas
import li.material.LiMaterial
import li.material.LiMaterialEffekt

/**
 * LiLaunch: Aktionsblatt wie iOS 26/27 (UIAlertController, Stil „actionSheet“, HIG „Action sheets“,
 * Karte b3a754d4): unten eine Karte, darin der optionale Titel 13 pt grau und die Aktionen als graue
 * Kapseln untereinander (wie [CupertinoAlert]); „Abbrechen“ als letzte Kapsel, mit größerem Abstand
 * abgesetzt (HIG: „Place the Cancel button at the bottom“). Belegt (Kit iOS 27): Knöpfe Semibold,
 * keine 10-pt-Lücke mehr zwischen Titel und Aktionen, Glas groß 34 pt Ecke, Glas klein 48 pt hoch.
 * Annahmen bis Michelle am iPhone misst: Abstände, Schrift 17 pt, Seitenrand, „Abbrechen“ in
 * derselben Karte.
 *
 * Mit Auslöser ([show] mit `anchor` oder `anchorOnScreen`) ist es ein Popover wie im Kit 27 (Action
 * Sheets 507:24669, Beispiel 12740:35185): 300 breit, Glas wie die Hinweisbox, Innenabstand 14,
 * Kapseln 272 × 48 mit 8 Abstand, Titel links 17/22, ohne „Abbrechen“ – ein Tipp daneben schließt.
 * Es liegt über dem Auslöser (wächst aus ihm), zum nahen Bildschirmrand 4,25, und öffnet nach oben,
 * wenn unten kein Platz ist.
 */
class CupertinoActionSheet(private val context: Context) {

    @JvmOverloads
    fun show(
        title: CharSequence?,
        actions: List<CupertinoAlert.Action>,
        anchor: View? = null,
        anchorOnScreen: Rect? = null,
    ) {
        val bounds = anchorOnScreen ?: anchor?.let { screenBounds(it) }
        if (bounds != null) showPopover(title, actions, bounds) else showSheet(title, actions)
    }

    private fun showSheet(title: CharSequence?, actions: List<CupertinoAlert.Action>) {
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
            card.addView(button(dialog, action), buttonParams(if (i > 0) GAP_DP else 0f))
        }
        val cancel = CupertinoAlert.Action(context.getText(android.R.string.cancel)) {}
        card.addView(button(dialog, cancel), buttonParams(if (actions.isEmpty()) 0f else CANCEL_GAP_DP))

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

        // Kit-Schatten um die schwebende Karte (Stufe GROSS, y 8 r 48); oben Platz im Fenster, Tippen in
        // den Rand oder neben die Karte bricht ab wie bisher außerhalb (glas-schatten-notiz.md, Schritt 2).
        // Seitlich bleibt nur SIDE_DP Rand – dort ist der Schatten beschnitten (Fensterbreite)
        val frame = GlassShadowFrame(context, li.material.LiGlas.GROSS, dp(CORNER_DP), onlyTop = false) {
            dialog.cancel()
        }
        frame.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        frame.target = card
        dialog.setContentView(frame)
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

    /**
     * Popover am Auslöser ([anchor] in Bildschirmkoordinaten). Annahmen (nicht im Kit): kein
     * Abdunkeln. Schatten wie die Hinweisbox ([glassShadow]).
     */
    private fun showPopover(title: CharSequence?, actions: List<CupertinoAlert.Action>, anchor: Rect) {
        // Durchscheinendes Theme: nur dann zeigt das System die Fensterunschärfe (wie CupertinoAlert)
        val dialog = Dialog(context, android.R.style.Theme_Translucent_NoTitleBar)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCanceledOnTouchOutside(true)
        val stufe = if (LiMaterial.istDunkel(context)) LiMaterial.THICK else LiMaterial.REGULAR

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = WindowMaterialDrawable(context, stufe, dp(CORNER_DP), LiGlas.GROSS)
            clipToOutline = true
            val inset = dp(POPOVER_INSET_DP).toInt()
            setPadding(inset, inset, inset, inset)
        }
        if (title != null) {
            card.addView(
                // Kit 27: Titel wie in der Hinweisbox, Semibold 17/22 in Textfarbe (Michelle 21.10.)
                text(title, POPOVER_TITLE_SP, color = context.getColor(R.color.lilaunch_jiggle_text)).apply {
                    gravity = Gravity.START
                    typeface = semiboldTypeface()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) lineHeight = dp(POPOVER_LINE_DP).toInt()
                    val side = dp(POPOVER_TITLE_SIDE_DP).toInt()
                    setPadding(side, dp(POPOVER_TITLE_TOP_DP).toInt(), side, dp(POPOVER_TITLE_BOTTOM_DP).toInt())
                },
            )
        }
        actions.forEachIndexed { i, action ->
            card.addView(button(dialog, action), buttonParams(if (i > 0) GAP_DP else 0f))
        }

        // Höhe vorab messen, um zwischen unten und oben zu wählen
        val width = dp(POPOVER_WIDTH_DP).toInt()
        card.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val height = card.measuredHeight
        val area = usableScreen()
        val margin = dp(POPOVER_MARGIN_DP).toInt()
        // Kit 27 (12740:35185): Das Popover wächst aus dem Knopf und liegt über ihm – Oberkante auf der
        // Knopf-Oberkante (y 62 = Knopf unter der Statusleiste), zum nahen Bildschirmrand 4,25 (Michelle
        // 0.2.136: lag 8 unter dem Knopf und 16 vom Rand). Knopf in der linken Hälfte → links bündig,
        // rechte Hälfte → rechts; mittig um den Knopf, falls er mittig liegt (Annahme, Kit zeigt nur rechts)
        val x = when {
            anchor.centerX() > area.left + area.width() * 2 / 3 -> area.right - margin - width
            anchor.centerX() < area.left + area.width() / 3 -> area.left + margin
            else -> anchor.centerX() - width / 2
        }.coerceIn(area.left + margin, maxOf(area.left + margin, area.right - margin - width))
        // Nach unten auf dem Knopf, sonst nach oben mit der Unterkante auf der Knopf-Unterkante
        val y = when {
            anchor.top + height <= area.bottom - margin -> anchor.top
            anchor.bottom - height >= area.top + margin -> anchor.bottom - height
            else -> (area.bottom - margin - height).coerceAtLeast(area.top + margin)
        }.coerceAtLeast(area.top)

        dialog.setContentView(card)
        dialog.window?.apply {
            // Umriss mit Ecken gibt der Unschärfe die Form des Glases
            setBackgroundDrawable(
                GradientDrawable().apply {
                    cornerRadius = dp(CORNER_DP)
                    setColor(Color.TRANSPARENT)
                },
            )
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.TOP or Gravity.START)
            // Bildschirmkoordinaten: das Fenster liegt unabhängig von Status- und Gestenleiste
            addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes = attributes.also {
                it.x = x
                it.y = y
            }
            LiMaterialEffekt.fensterUnschaerfe(this, stufe.aufloesen(context))
            glassShadow(this, dp(CORNER_DP))
        }
        dialog.show()
    }

    /** Bildschirmfläche ohne Status- und Gestenleiste, aus dem aufrufenden Fenster (wie oben). */
    private fun usableScreen(): Rect {
        val decor = (context as? Activity)?.window?.decorView
        if (decor == null || decor.width == 0) {
            val metrics = context.resources.displayMetrics
            return Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
        }
        val at = IntArray(2).also { decor.getLocationOnScreen(it) }
        val insets = decor.rootWindowInsets
        val top = insets?.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())?.top ?: 0
        val bottom = insets?.let(::bottomInset) ?: 0
        return Rect(at[0], at[1] + top, at[0] + decor.width, at[1] + decor.height - bottom)
    }

    private fun screenBounds(view: View): Rect {
        val at = IntArray(2).also { view.getLocationOnScreen(it) }
        return Rect(at[0], at[1], at[0] + view.width, at[1] + view.height)
    }

    private fun bottomInset(insets: WindowInsets) = maxOf(
        insets.getInsets(WindowInsets.Type.navigationBars()).bottom,
        insets.getInsets(WindowInsets.Type.mandatorySystemGestures()).bottom,
    )

    private fun buttonParams(topDp: Float) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(topDp).toInt()
        }

    /** Kapsel wie in [CupertinoAlert]; Kit 27 (5446:10266): Aktionen in Textfarbe (Rolle „None“), destruktive rot. */
    private fun button(dialog: Dialog, action: CupertinoAlert.Action) = text(
        action.label,
        BUTTON_SP,
        color = context.getColor(
            if (action.destructive) R.color.lilaunch_dialog_destructive else R.color.lilaunch_jiggle_text,
        ),
    ).apply {
        typeface = semiboldTypeface()
        minHeight = dp(BUTTON_HEIGHT_DP).toInt()
        val pad = dp(BUTTON_SIDE_DP).toInt()
        setPadding(pad, 0, pad, 0)
        fitCapsuleLabel(BUTTON_SP)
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

        // Popover am Auslöser, Kit 27 (507:24669 / 12740:35185); Annahmen: Rand, Abstand, Titelränder
        const val POPOVER_WIDTH_DP = 300f
        const val POPOVER_INSET_DP = 14f
        const val POPOVER_TITLE_SP = 17f
        const val POPOVER_LINE_DP = 22f
        const val POPOVER_TITLE_SIDE_DP = 8f
        const val POPOVER_TITLE_TOP_DP = 8f

        // Textblock unten 24 wie die Hinweisbox (Michelle 0.2.136: unter dem Titel fehlten ≈ 9)
        const val POPOVER_TITLE_BOTTOM_DP = 24f
        const val POPOVER_MARGIN_DP = 4.25f
    }
}
