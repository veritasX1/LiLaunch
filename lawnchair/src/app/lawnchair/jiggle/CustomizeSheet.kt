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

import android.annotation.SuppressLint
import android.app.Dialog
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import app.lawnchair.LawnchairLauncher
import app.lawnchair.icons.LiIconStyle
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.wallpaper.LiWallpaper
import com.android.launcher3.R

/**
 * LiLaunch: Bearbeiten › Anpassen wie iOS 18 (Karte 85e17801). Wortlaut nach dem iPhone-Handbuch
 * iOS 18 „Apps und Widgets auf dem Home-Bildschirm des iPhone anpassen“: „Groß“ (Namen der Apps
 * werden nicht mehr angezeigt), „Dunkel“, „Hell“, „Automatisch“, „Eingefärbt“ mit Schiebereglern
 * für Farbe und Sättigung und einer Pipette für eine Farbe aus dem Hintergrund.
 *
 * Nicht belegt: das Gegenstück „Klein“ (nur als Bedienungshilfen-Name), Aufbau und Maße des Blatts,
 * der Vergrößerungsfaktor für „Groß“.
 */
class CustomizeSheet(private val launcher: LawnchairLauncher) {

    private val prefs = PreferenceManager.getInstance(launcher)
    private lateinit var dialog: Dialog
    private val sizeButtons = HashMap<Boolean, View>()
    private val styleButtons = HashMap<String, View>()
    private lateinit var tintRow: View
    private lateinit var hue: SeekBar
    private lateinit var saturation: SeekBar

    fun show() {
        dialog = Dialog(launcher)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val sheet = LinearLayout(launcher).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = GradientDrawable().apply {
                cornerRadius = dp(CORNER_DP)
                setColor(launcher.getColor(R.color.lilaunch_alert_material))
            }
            val pad = dp(PADDING_DP).toInt()
            setPadding(pad, pad, pad, pad)
        }

        // Größe: klein (mit Namen) oder groß (ohne Namen)
        val sizes = LinearLayout(launcher).apply { orientation = LinearLayout.HORIZONTAL }
        for (large in listOf(false, true)) {
            val button = ImageView(launcher).apply {
                setImageDrawable(SizeGlyph(large, launcher.getColor(R.color.lilaunch_jiggle_text)))
                contentDescription = launcher.getString(if (large) R.string.lilaunch_customize_large else R.string.lilaunch_customize_small)
                setOnClickListener { setLarge(large) }
            }
            sizeButtons[large] = button
            sizes.addView(button, LinearLayout.LayoutParams(dp(SIZE_BUTTON_DP).toInt(), dp(SIZE_BUTTON_DP).toInt()).apply {
                leftMargin = dp(GAP_DP).toInt() / 2
                rightMargin = dp(GAP_DP).toInt() / 2
            })
        }
        sheet.addView(sizes)

        // Erscheinungsbild – bei großer Schrift 2 × 2, damit kein Wort mitten durchbricht (Michelle S3)
        val twoRows = launcher.resources.configuration.fontScale >= LARGE_FONT_SCALE
        val styles = LinearLayout(launcher).apply { orientation = LinearLayout.VERTICAL }
        var styleRow: LinearLayout? = null
        for ((style, label) in listOf(
            LiIconStyle.AUTO to R.string.lilaunch_customize_auto,
            LiIconStyle.DARK to R.string.lilaunch_customize_dark,
            LiIconStyle.LIGHT to R.string.lilaunch_customize_light,
            LiIconStyle.TINTED to R.string.lilaunch_customize_tinted,
        )) {
            val column = LinearLayout(launcher).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                contentDescription = launcher.getString(label)
                setOnClickListener { setStyle(style) }
            }
            column.addView(
                View(launcher).apply {
                    background = StyleSwatch(style)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                },
                LinearLayout.LayoutParams(dp(SWATCH_DP).toInt(), dp(SWATCH_DP).toInt()),
            )
            column.addView(
                TextView(launcher).apply {
                    setText(label)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, LABEL_SP)
                    setTextColor(launcher.getColor(R.color.lilaunch_jiggle_text))
                    gravity = Gravity.CENTER
                    breakStrategy = android.text.Layout.BREAK_STRATEGY_SIMPLE
                    hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(LABEL_GAP_DP).toInt()
                },
            )
            styleButtons[style] = column
            if (styleRow == null || styleRow.childCount == (if (twoRows) 2 else 4)) {
                styleRow = LinearLayout(launcher).apply { orientation = LinearLayout.HORIZONTAL }
                styles.addView(styleRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (styles.childCount > 0) topMargin = dp(SECTION_GAP_DP).toInt()
                })
            }
            styleRow!!.addView(column, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        sheet.addView(styles, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(SECTION_GAP_DP).toInt()
        })

        // Eingefärbt: Pipette, Farbe, Sättigung
        tintRow = buildTintRow()
        sheet.addView(tintRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(SECTION_GAP_DP).toInt()
        })

        val side = dp(SIDE_DP).toInt()
        val frame = FrameLayout(launcher)
        frame.addView(sheet, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // Über die Gestenleiste heben (bei Gestensteuerung ist navigationBars 0)
        val navBottom = launcher.window?.decorView?.rootWindowInsets?.let {
            maxOf(
                it.getInsets(WindowInsets.Type.navigationBars()).bottom,
                it.getInsets(WindowInsets.Type.mandatorySystemGestures()).bottom,
            )
        } ?: 0
        frame.setPadding(side, 0, side, side + navBottom)

        dialog.setContentView(frame)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            // Die Symbole sollen beim Anpassen sichtbar bleiben
            setDimAmount(0f)
            setDecorFitsSystemWindows(false)
        }
        dialog.setCanceledOnTouchOutside(true)
        refresh()
        dialog.show()
    }

    private fun buildTintRow(): View {
        val row = LinearLayout(launcher).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val pipette = ImageView(launcher).apply {
            setImageResource(R.drawable.lilaunch_ic_eyedropper)
            setColorFilter(launcher.getColor(R.color.lilaunch_dialog_action))
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = launcher.getString(R.string.lilaunch_customize_eyedropper)
            // Ohne LiLaunch-Fassung gibt es kein lesbares Hintergrundbild für die Pipette
            val available = LiWallpaper.currentBlurred() != null
            isEnabled = available
            alpha = if (available) 1f else DISABLED_ALPHA
            setOnClickListener { pickFromWallpaper() }
        }
        row.addView(pipette, LinearLayout.LayoutParams(dp(MIN_TOUCH_DP).toInt(), dp(MIN_TOUCH_DP).toInt()))
        val sliders = LinearLayout(launcher).apply { orientation = LinearLayout.VERTICAL }
        hue = slider(R.string.lilaunch_customize_color, HUE_STEPS)
        saturation = slider(R.string.lilaunch_customize_saturation, SATURATION_STEPS)
        sliders.addView(hue)
        sliders.addView(saturation)
        row.addView(sliders, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }

    private fun slider(description: Int, steps: Int) = SeekBar(launcher).apply {
        max = steps
        contentDescription = launcher.getString(description)
        minimumHeight = dp(MIN_TOUCH_DP).toInt()
        splitTrack = false
        thumb = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
            setStroke(1, Color.argb(0x33, 0, 0, 0))
            setSize(dp(THUMB_DP).toInt(), dp(THUMB_DP).toInt())
        }
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) updateTracks()
            }

            override fun onStartTrackingTouch(bar: SeekBar) = Unit

            // Erst beim Loslassen übernehmen – jede Änderung lädt alle Symbole neu
            override fun onStopTrackingTouch(bar: SeekBar) {
                prefs.lilaunchIconTintHue.set(hue.progress.toFloat() * 360f / HUE_STEPS)
                prefs.lilaunchIconTintSaturation.set(saturation.progress.toFloat() / SATURATION_STEPS)
            }
        })
    }

    private fun setLarge(large: Boolean) {
        // „In der großen Ansicht werden die Namen der Apps nicht mehr angezeigt.“ Ohne Neuaufbau
        // des Rasters: das Blatt bleibt offen, die Belegung rutscht nicht (Michelle 0.2.55)
        prefs.lilaunchLargeIcons.set(large)
        LargeIcons.applyAll(launcher)
        refresh()
    }

    private fun setStyle(style: String) {
        prefs.lilaunchIconStyle.set(style)
        refresh()
    }

    /**
     * Pipette: Das Blatt geht kurz weg, ein Tipp auf den Hintergrund übernimmt dessen Farbe aus der
     * unscharfen Fassung (das eigentliche Hintergrundbild darf LiLaunch nicht lesen).
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun pickFromWallpaper() {
        val blurred = LiWallpaper.currentBlurred() ?: return
        dialog.hide()
        val catcher = View(launcher)
        val dragLayer = launcher.dragLayer
        catcher.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP) {
                val x = (event.rawX / dragLayer.width * blurred.width).toInt().coerceIn(0, blurred.width - 1)
                val y = (event.rawY / dragLayer.height * blurred.height).toInt().coerceIn(0, blurred.height - 1)
                val hsv = FloatArray(3)
                Color.colorToHSV(blurred.getPixel(x, y), hsv)
                prefs.lilaunchIconTintHue.set(hsv[0])
                prefs.lilaunchIconTintSaturation.set(hsv[1].coerceAtLeast(MIN_PICKED_SATURATION))
                prefs.lilaunchIconStyle.set(LiIconStyle.TINTED)
                dragLayer.removeView(catcher)
                refresh()
                dialog.show()
            }
            true
        }
        dragLayer.addView(catcher, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun refresh() {
        val large = prefs.lilaunchLargeIcons.get()
        sizeButtons.forEach { (key, view) -> mark(view, key == large, ring = true) }
        val style = prefs.lilaunchIconStyle.get()
        styleButtons.forEach { (key, view) -> mark(view, key == style, ring = false) }
        tintRow.visibility = if (style == LiIconStyle.TINTED) View.VISIBLE else View.GONE
        hue.progress = (prefs.lilaunchIconTintHue.get() / 360f * HUE_STEPS).toInt()
        saturation.progress = (prefs.lilaunchIconTintSaturation.get() * SATURATION_STEPS).toInt()
        updateTracks()
    }

    private fun mark(view: View, selected: Boolean, ring: Boolean) {
        view.isSelected = selected
        val accent = launcher.getColor(R.color.lilaunch_dialog_action)
        if (ring) {
            view.background = GradientDrawable().apply {
                cornerRadius = dp(SIZE_CORNER_DP)
                setColor(Color.TRANSPARENT)
                if (selected) setStroke(dp(RING_DP).toInt(), accent)
            }
        } else {
            val label = (view as LinearLayout).getChildAt(1) as TextView
            label.setTextColor(if (selected) accent else launcher.getColor(R.color.lilaunch_jiggle_text))
            label.typeface = Typeface.create("sans-serif", if (selected) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    /** Farbverlauf der Regler: Farbkreis bzw. grau → gewählte Farbe. */
    private fun updateTracks() {
        val h = hue.progress.toFloat() * 360f / HUE_STEPS
        val hues = IntArray(7) { Color.HSVToColor(floatArrayOf(it * 60f, 0.9f, 1f)) }
        hue.progressDrawable = track(hues)
        saturation.progressDrawable = track(intArrayOf(Color.HSVToColor(floatArrayOf(h, 0f, 0.9f)), Color.HSVToColor(floatArrayOf(h, 1f, 1f))))
    }

    private fun track(colors: IntArray) = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors).apply {
        cornerRadius = dp(TRACK_DP) / 2
        setSize(0, dp(TRACK_DP).toInt())
    }

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, launcher.resources.displayMetrics)

    /** Kleines Symbolbild für die Größenwahl: 3×3 kleine oder 2×2 große Felder. */
    private class SizeGlyph(private val large: Boolean, color: Int) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; alpha = 0x99 }
        private val rect = RectF()

        override fun draw(canvas: Canvas) {
            val b = bounds
            val n = if (large) 2 else 3
            val inset = b.width() * 0.22f
            val cell = (b.width() - 2 * inset) / n
            val gap = cell * if (large) 0.18f else 0.28f
            for (row in 0 until n) for (col in 0 until n) {
                rect.set(
                    b.left + inset + col * cell + gap / 2, b.top + inset + row * cell + gap / 2,
                    b.left + inset + (col + 1) * cell - gap / 2, b.top + inset + (row + 1) * cell - gap / 2,
                )
                val r = rect.width() * 0.25f
                canvas.drawRoundRect(rect, r, r, paint)
            }
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    /** Vorschaufeld je Erscheinungsbild: hell, dunkel, halb/halb (Automatisch), eingefärbt. */
    private inner class StyleSwatch(private val style: String) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()

        override fun draw(canvas: Canvas) {
            rect.set(bounds)
            val r = rect.width() * 0.225f
            val colors = when (style) {
                LiIconStyle.DARK -> intArrayOf(Color.rgb(0x1C, 0x1C, 0x1E), Color.rgb(0x1C, 0x1C, 0x1E))
                LiIconStyle.TINTED -> LiIconStyle.tintColors(prefs.lilaunchIconTintHue.get(), prefs.lilaunchIconTintSaturation.get())
                LiIconStyle.AUTO -> intArrayOf(Color.WHITE, Color.rgb(0x1C, 0x1C, 0x1E))
                else -> intArrayOf(Color.WHITE, Color.WHITE)
            }
            paint.style = Paint.Style.FILL
            if (style == LiIconStyle.AUTO) {
                canvas.save()
                canvas.clipRect(rect.left, rect.top, rect.centerX(), rect.bottom)
                paint.color = colors[0]
                canvas.drawRoundRect(rect, r, r, paint)
                canvas.restore()
                canvas.save()
                canvas.clipRect(rect.centerX(), rect.top, rect.right, rect.bottom)
                paint.color = colors[1]
                canvas.drawRoundRect(rect, r, r, paint)
                canvas.restore()
            } else {
                paint.color = colors[0]
                canvas.drawRoundRect(rect, r, r, paint)
            }
            paint.style = Paint.Style.STROKE
            // Im Dunkeln heller Rand, sonst verschwinden Dunkel/Eingefärbt im Blatt (Michelle D2)
            val dark = com.android.launcher3.Utilities.isDarkTheme(launcher)
            paint.strokeWidth = dp(if (dark) 1.5f else 1f)
            paint.color = if (dark) Color.argb(0x66, 0xFF, 0xFF, 0xFF) else Color.argb(0x33, 0, 0, 0)
            canvas.drawRoundRect(rect, r, r, paint)
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    private companion object {
        const val SIDE_DP = 8f
        const val CORNER_DP = 14f
        const val PADDING_DP = 16f
        const val GAP_DP = 24f
        const val SECTION_GAP_DP = 16f
        const val SIZE_BUTTON_DP = 64f
        const val SIZE_CORNER_DP = 14f
        const val RING_DP = 2.5f
        const val SWATCH_DP = 44f
        const val LABEL_SP = 13f
        const val LABEL_GAP_DP = 6f
        const val MIN_TOUCH_DP = 44f
        const val THUMB_DP = 26f
        const val TRACK_DP = 8f
        const val HUE_STEPS = 360
        const val SATURATION_STEPS = 100
        const val DISABLED_ALPHA = 0.4f
        const val LARGE_FONT_SCALE = 1.3f
        const val MIN_PICKED_SATURATION = 0.25f
    }
}
