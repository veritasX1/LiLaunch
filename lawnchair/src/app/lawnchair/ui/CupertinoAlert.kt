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
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.InputType
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.android.launcher3.R
import li.material.LiGlas
import li.material.LiMaterial
import li.material.LiMaterialEffekt
import li.material.LiMaterialRegel

/**
 * LiLaunch: Hinweisbox wie iOS 27 (UIAlertController, Stil „alert“) nach dem Kit 27 (Michelle 21.10.,
 * Seite Alerts 507:24668, Werte als Kommentar an b3a754d4): 300 pt breit und mittig, Ecke 34, Titel
 * Semibold 17/22 und Text 17/22 linksbündig, darunter die Aktionen als 48 pt hohe graue Kapseln mit
 * 8 pt Abstand, ohne Trennlinien (vorher iOS 18 mit Trennlinien, 15101fb6). Nach HIG „Alerts“: Eine
 * Aktion steht neben „Abbrechen“ (Abbrechen vorn), mehrere stehen untereinander mit „Abbrechen“
 * unten. Alle Knöpfe Semibold.
 */
class CupertinoAlert(private val context: Context) {

    class Action(val label: CharSequence, val destructive: Boolean = false, val onClick: () -> Unit) {
        /** Bekommt statt [onClick] den Text des Felds ([TextFieldSpec]); nur mit [withText]. */
        var onText: ((String) -> Unit)? = null
            private set

        companion object {
            /** Aktion mit Zugriff auf den Text wie UIAlertAction + alert.textFields (c9d8ee28 A1). */
            @JvmStatic
            @JvmOverloads
            fun withText(label: CharSequence, destructive: Boolean = false, onText: (String) -> Unit) =
                Action(label, destructive) {}.also { it.onText = onText }
        }
    }

    /**
     * Textfeld unter dem Text wie UIAlertController.addTextField (c9d8ee28 A1). [isValid]: solange
     * falsch, sind die Aktionen mit Text ausgegraut (iOS-Muster für Pflichtfelder).
     */
    class TextFieldSpec @JvmOverloads constructor(
        val initial: CharSequence = "",
        val hint: CharSequence? = null,
        val inputType: Int = InputType.TYPE_CLASS_TEXT,
        val isValid: (String) -> Boolean = { true },
    )

    @JvmOverloads
    fun show(
        title: CharSequence,
        message: CharSequence?,
        actions: List<Action>,
        cancelLabel: CharSequence = context.getText(android.R.string.cancel),
        onCancel: () -> Unit = {},
        textField: TextFieldSpec? = null,
        // 5358a2d7: Entfernen-Rückfragen ohne blau gefüllten Knopf – sonst sah „Kamera“ (eine Aktion) anders aus als
        // „Leaks“ (zwei Aktionen, alle grau)
        noPreferred: Boolean = false,
    ): Dialog {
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
        // Kit 27: „Removed extra padding between message, text field, and buttons“
        val textBottom = dp(if (textField != null) FIELD_TOP_DP else TEXT_BOTTOM_DP).toInt()
        // Kit 27: Titel und Text linksbündig (65:57151/57152), Zeilenhöhe 22
        box.addView(
            text(title, TITLE_SP, bold = true, color = context.getColor(R.color.lilaunch_jiggle_text)).apply {
                gravity = Gravity.START
                typeface = semiboldTypeface()
                setLineHeightDp(TEXT_LINE_DP)
                setPadding(side, dp(TITLE_TOP_DP).toInt(), side, if (message == null) textBottom else 0)
            },
        )
        if (message != null) {
            box.addView(
                text(message, MESSAGE_SP, bold = false, color = context.getColor(R.color.lilaunch_jiggle_text)).apply {
                    gravity = Gravity.START
                    setLineHeightDp(TEXT_LINE_DP)
                    setPadding(side, dp(MESSAGE_TOP_DP).toInt(), side, textBottom)
                },
            )
        }
        val field = textField?.let { spec ->
            makeField(spec).also {
                box.addView(
                    it,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        setMargins(dp(BUTTON_INSET_DP).toInt(), 0, dp(BUTTON_INSET_DP).toInt(), dp(FIELD_BOTTOM_DP).toInt())
                    },
                )
            }
        }

        // Ohne weitere Aktion wird „Abbrechen“ zum einzigen Knopf, z. B. „OK“ bei einer Meldung
        val cancel = Action(cancelLabel, onClick = onCancel)
        // Kit 27 Rolle „Default“: blau gefüllt mit weißer Schrift. Wann eine Aktion bevorzugt ist, steht
        // nicht im Kit – Annahme: die einzige nicht destruktive Aktion neben „Abbrechen“
        // (UIAlertController.preferredAction), weitere Aktionen grau wie Rolle „None“.
        val preferred = if (noPreferred) null else actions.singleOrNull()?.takeUnless { it.destructive }
        val inset = dp(BUTTON_INSET_DP).toInt()
        val gap = dp(BUTTON_GAP_DP).toInt()
        val buttons = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(inset, 0, inset, inset)
        }
        // Nebeneinander nur, wenn beide Beschriftungen in eine Kapsel passen (Michelle 0.2.27:
        // „Vom Home-Bildschirm entfernen“ brach dreizeilig um), sonst gestapelt
        if (actions.size == 1 && fitsHalf(cancel.label) && fitsHalf(actions[0].label)) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(button(dialog, cancel, field, preferred), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(
                button(dialog, actions[0], field, preferred),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = gap },
            )
            buttons.addView(row)
        } else {
            for ((index, action) in (actions + cancel).withIndex()) {
                buttons.addView(
                    button(dialog, action, field, preferred),
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        if (index > 0) topMargin = gap
                    },
                )
            }
        }
        box.addView(buttons)
        if (field != null && textField != null) bindField(dialog, field, textField, actions, buttons)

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
            glassShadow(this, dp(CORNER_DP))
            // Tastatur gleich beim Öffnen wie iOS
            if (field != null) setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }
        dialog.show()
        field?.requestFocus()
        return dialog
    }

    private fun stufe() = if (LiMaterial.istDunkel(context)) LiMaterial.THICK else LiMaterial.REGULAR

    /** Nebeneinander nur bei voller Schriftgröße (17 sp); verkleinert wird erst in gestapelten Kapseln. */
    private fun fitsHalf(label: CharSequence): Boolean {
        val paint = TextPaint().apply {
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, BUTTON_SP, context.resources.displayMetrics)
            typeface = semiboldTypeface()
        }
        val half = (dp(WIDTH_DP) - 2 * dp(BUTTON_INSET_DP) - dp(BUTTON_GAP_DP)) / 2
        return paint.measureText(label.toString()) <= half - 2 * dp(BUTTON_SIDE_DP) - 1
    }

    /**
     * Kapsel wie Kit 27 (Rollen 5446:*): graue Füllung Fills/Secondary statt Glas – Glas auf Glas meidet
     * die HIG. Normal und „Abbrechen“ in Textfarbe, destruktiv rot auf Grau, bevorzugt weiß auf Blau.
     */
    private fun button(dialog: Dialog, action: Action, field: EditText?, preferred: Action?) = text(
        action.label,
        BUTTON_SP,
        bold = false,
        color = when {
            action === preferred -> Color.WHITE
            action.destructive -> context.getColor(R.color.lilaunch_dialog_destructive)
            else -> context.getColor(R.color.lilaunch_jiggle_text)
        },
    ).apply {
        typeface = semiboldTypeface()
        minHeight = dp(BUTTON_HEIGHT_DP).toInt()
        setPadding(dp(BUTTON_SIDE_DP).toInt(), 0, dp(BUTTON_SIDE_DP).toInt(), 0)
        fitCapsuleLabel(BUTTON_SP)
        background = capsuleButtonBackground(
            context,
            if (action === preferred) R.color.lilaunch_alert_preferred_fill else R.color.lilaunch_alert_button_fill,
        )
        tag = action
        setOnClickListener { perform(dialog, action, field) }
    }

    private fun perform(dialog: Dialog, action: Action, field: EditText?) {
        dialog.dismiss()
        val onText = action.onText
        if (onText != null) onText(field?.text?.toString().orEmpty()) else action.onClick()
    }

    /**
     * Feld wie Kit 27 (12616:942): so breit wie die Knöpfe, Ecke 26 (höchstens halbe Höhe), eigene
     * graue Füllung, 19 pt bis zu den Knöpfen. Höhe, Innenabstand und Abstand nach oben sind nicht
     * belegt.
     */
    private fun makeField(spec: TextFieldSpec) = EditText(context).apply {
        setText(spec.initial)
        setSelection(text.length)
        hint = spec.hint
        inputType = spec.inputType
        setSingleLine(true)
        imeOptions = EditorInfo.IME_ACTION_DONE
        setTextSize(TypedValue.COMPLEX_UNIT_SP, FIELD_SP)
        setTextColor(context.getColor(R.color.lilaunch_jiggle_text))
        setHintTextColor(context.getColor(R.color.lilaunch_alert_secondary_text))
        minHeight = dp(FIELD_HEIGHT_DP).toInt()
        val pad = dp(FIELD_SIDE_DP).toInt()
        setPadding(pad, 0, pad, 0)
        background = object : GradientDrawable() {
            override fun onBoundsChange(r: android.graphics.Rect) {
                super.onBoundsChange(r)
                cornerRadius = minOf(dp(FIELD_CORNER_DP), r.height() / 2f)
            }
        }.apply { setColor(context.getColor(R.color.lilaunch_alert_field_fill)) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            textCursorDrawable = GradientDrawable().apply {
                setColor(context.getColor(R.color.lilaunch_dialog_action))
                setSize(dp(2f).toInt(), 0)
            }
        }
    }

    /**
     * Aktionen mit Text nur bei gültigem Inhalt; Enter löst die bevorzugte Aktion aus – die erste mit
     * Text, sonst die erste Aktion (UIAlertController.preferredAction).
     */
    private fun bindField(dialog: Dialog, field: EditText, spec: TextFieldSpec, actions: List<Action>, buttons: View) {
        val preferred = actions.firstOrNull { it.onText != null } ?: actions.firstOrNull()
        val textButtons = actions.filter { it.onText != null }.mapNotNull { buttons.findViewWithTag<View>(it) }
        fun update() {
            val ok = spec.isValid(field.text.toString())
            textButtons.forEach {
                it.isEnabled = ok
                it.alpha = if (ok) 1f else DISABLED_ALPHA
            }
        }
        update()
        field.doAfterTextChanged { update() }
        field.setOnEditorActionListener { _, actionId, event ->
            // Hardware-Enter kommt als Ab und Auf – nur einmal auslösen, beide verbrauchen
            val enter = actionId == EditorInfo.IME_ACTION_DONE || event?.keyCode == KeyEvent.KEYCODE_ENTER
            val once = event == null || event.action == KeyEvent.ACTION_DOWN
            if (enter && once && preferred != null && spec.isValid(field.text.toString())) perform(dialog, preferred, field)
            enter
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

    /** Zeilenhöhe wie das Kit (17/22); vor Android 9 bleibt die Schrift-eigene. */
    private fun TextView.setLineHeightDp(valueDp: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) lineHeight = dp(valueDp).toInt()
    }

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics)

    // Werte aus dem Kit 27 (Michelle 21.10., Knoten in Klammern), außer wo „Annahme“ steht
    private companion object {
        const val WIDTH_DP = 300f // (12740:24495)
        const val CORNER_DP = 34f // Liquid Glass Regular/Medium (5584:31857)

        // Fenster 14 rundum, Textblock innen 8 oben/seitlich und 24 unten (65:57149)
        const val TEXT_SIDE_DP = 14f + 8f
        const val TITLE_TOP_DP = 14f + 8f
        const val MESSAGE_TOP_DP = 10f
        const val TEXT_BOTTOM_DP = 24f
        const val TEXT_LINE_DP = 22f

        // Kapseln 48 hoch, 0 zum Fensterrand außer dessen 14, Abstand 8 (65:57156, 537:39280)
        const val BUTTON_HEIGHT_DP = 48f
        const val BUTTON_INSET_DP = 14f
        const val BUTTON_GAP_DP = 8f
        const val BUTTON_SIDE_DP = 16f
        const val TITLE_SP = 17f
        const val MESSAGE_SP = 17f

        // Textfeld (12616:942): 52 hoch, Ecke 26 (= Kapsel), 19 bis zu den Knöpfen (Michelle 0.2.136:
        // war 36); Abstand oben und Innenabstand: Annahmen
        const val FIELD_TOP_DP = 12f
        const val FIELD_BOTTOM_DP = 19f
        const val FIELD_CORNER_DP = 26f
        const val FIELD_HEIGHT_DP = 52f
        const val FIELD_SIDE_DP = 12f
        const val FIELD_SP = 17f
        const val DISABLED_ALPHA = 0.35f
        const val BUTTON_SP = 17f

        // „Overlay – Alerts“ #29293A 23 % (12956:27840); hier Schwarz, die Tönung kann FLAG_DIM_BEHIND nicht
        const val DIM = 0.23f
    }
}

/**
 * Grund einer Kapsel-Aktion in Hinweisbox und Aktionsblatt wie iOS 27 (b3a754d4): graue Füllung
 * (Fills/Secondary) oder [fill], gedrückt per Welle. 1c1dbf2f: Radius immer halbe Höhe – bei 200 %
 * Schrift wird die Kapsel höher.
 */
@JvmOverloads
internal fun capsuleButtonBackground(
    context: Context,
    fill: Int = R.color.lilaunch_alert_button_fill,
): android.graphics.drawable.Drawable {
    val capsule = object : GradientDrawable() {
        override fun onBoundsChange(r: android.graphics.Rect) {
            super.onBoundsChange(r)
            cornerRadius = r.height() / 2f
        }
    }.apply { setColor(context.getColor(fill)) }
    return RippleDrawable(ColorStateList.valueOf(context.getColor(R.color.lilaunch_alert_button_pressed)), capsule, null)
}

/**
 * Beschriftung einer Kapsel wie UIKit adjustsFontSizeToFitWidth (b3a754d4, Michelle 0.2.133: „Vom
 * Home-Bildschirm entfernen“ brach in der Kapsel um): einzeilig, gleichmäßig verkleinert von [maxSp]
 * bis [CAPSULE_MIN_SP] (Annahme, minimumScaleFactor ist nicht belegt), darunter „…“.
 */
internal fun TextView.fitCapsuleLabel(maxSp: Float) {
    maxLines = 1
    ellipsize = TextUtils.TruncateAt.END
    setAutoSizeTextTypeUniformWithConfiguration(CAPSULE_MIN_SP, maxSp.toInt(), 1, TypedValue.COMPLEX_UNIT_SP)
}

private const val CAPSULE_MIN_SP = 12

/**
 * Schatten unter dem Glas nach Kit 27 (Liquid Glass Regular: y 8, Blur 48, #000 25 % hell / 45 %
 * dunkel), für Hinweisbox und Popover (b3a754d4). Weg: Fenster-Elevation. Window.setElevation legt
 * Surface-Insets an, der Schatten fällt also neben die Box, ohne das Fenster zu vergrößern. Ein
 * eigener Schattenrand bräuchte ein größeres Fenster, und die Fensterunschärfe deckt immer das ganze
 * Fenster (LiMaterialEffekt, LiBoard bea5d6cf) – um die Box läge ein unscharfer Saum. FLAG_DIM_BEHIND
 * dunkelt unter dem Fenster samt Schatten ab, das passt. Den Umriss gibt ein eigener Provider vor:
 * der durchsichtige Fenstergrund meldet Deckkraft 0 und würfe keinen Schatten. Android rechnet mit
 * einer Lichtquelle statt Versatz und Blur – Höhe und Farben sind eine Annäherung (Annahme).
 */
internal fun glassShadow(window: Window, cornerPx: Float) {
    if (glassShadowOff) return
    val decor = window.decorView
    decor.outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, cornerPx)
            outline.alpha = 1f
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        // Das System begrenzt ohnehin mit spotShadowAlpha – hell gedämpft wirkte er kaum (Michelle 0.2.135:
        // ≈ 10 % statt 25 %), deshalb in beiden Modi volles Schwarz; Feinabstimmung am Foto mit Olaf
        val color = Color.BLACK
        decor.outlineSpotShadowColor = color
        decor.outlineAmbientShadowColor = color
    }
    window.setElevation(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, SHADOW_ELEVATION_DP, decor.resources.displayMetrics))
}

// Blur 48 ≈ halbe Höhe der Lichtquelle (Annahme)
private const val SHADOW_ELEVATION_DP = 24f

/** Nur zum Prüfen (DebugFolder `--ez schatten false`): Hinweisbox und Popover ohne Fenster-Elevation. */
@Volatile
internal var glassShadowOff = false

/** Semibold (600) wie das Kit iOS 27 für Aktionen; vor Android 9 gibt es kein Gewicht, dann Medium. */
internal fun semiboldTypeface(): Typeface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
    Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), 600, false)
} else {
    Typeface.create("sans-serif-medium", Typeface.NORMAL)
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
        // Figma-Eckenglättung 60 % wie im Kit 27 (5bcd0bf6)
        li.material.LiEcke.rechteck(path, rect, cornerPx)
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
