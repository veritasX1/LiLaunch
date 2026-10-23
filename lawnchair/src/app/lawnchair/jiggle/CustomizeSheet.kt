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
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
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
import androidx.core.graphics.ColorUtils
import app.lawnchair.LawnchairLauncher
import app.lawnchair.icons.LiIconStyle
import app.lawnchair.icons.LiTintMemory
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.wallpaper.LiWallpaper
import app.lawnchair.wallpaper.GlasForm
import app.lawnchair.wallpaper.GlasVariante
import app.lawnchair.wallpaper.LiGlasFlaeche
import app.lawnchair.wallpaper.WallpaperDimView
import com.android.launcher3.R

/**
 * LiLaunch: Bearbeiten › Anpassen wie iOS 18 (Karte 85e17801). Wortlaut nach dem iPhone-Handbuch
 * iOS 18 „Apps und Widgets auf dem Home-Bildschirm des iPhone anpassen“: „Groß“ (Namen der Apps
 * werden nicht mehr angezeigt), „Dunkel“, „Hell“, „Automatisch“, „Eingefärbt“ mit Schiebereglern
 * für Farbe und Sättigung und einer Pipette für eine Farbe aus dem Hintergrund.
 *
 * Aufbau und Maße nach den Bildschirmfotos von iOS 18.0 bei Ars Technica (09/2024): Blatt am
 * unteren Rand, oben rund; Segmente „Klein | Groß“ (169 × 32 pt); vier Vorschau-Symbole (63 pt)
 * mit Ring um das gewählte; Beschriftung hell/gedämpft statt Akzentfarbe. Solange das Blatt offen
 * ist, ruht der Wackelmodus. Nicht belegt: der Vergrößerungsfaktor für „Groß“; der Sonnen-Knopf
 * links (Hintergrund abdunkeln) fehlt noch.
 */
class CustomizeSheet(private val launcher: LawnchairLauncher) {

    private val prefs = PreferenceManager.getInstance(launcher)
    private lateinit var dialog: Dialog
    private val sizeButtons = HashMap<Boolean, TextView>()
    private val styleButtons = HashMap<String, LinearLayout>()
    private lateinit var tintRow: View
    private lateinit var pipette: ImageView
    private lateinit var dimButton: ImageView
    private lateinit var hue: SeekBar
    private lateinit var saturation: SeekBar

    fun show() {
        dialog = Dialog(launcher)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val sheet = LinearLayout(launcher).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            // Am unteren Rand anliegend, nur oben gerundet; LiMaterial THICK wie iOS-Blätter, nimmt
            // die Farbe des Hintergrunds an (4f88a970, Ars-Video)
            background = LiGlasFlaeche(this, GlasVariante.BLATT, GlasForm.nurOben(dp(CORNER_DP)))
        }

        // Größe: Segmente „Klein | Groß“ – klein mit Namen, groß ohne
        val sizes = LinearLayout(launcher).apply {
            orientation = LinearLayout.HORIZONTAL
            // Beide Segmente gleich breit, auch bei großer Schrift. Die Mindestbreite tragen die Segmente selbst:
            // minimumWidth am Container ließ den Überschuss rechts leer stehen (6d191e64, „Groß“ mit Luft rechts)
            isMeasureWithLargestChildEnabled = true
            val inset = dp(SEGMENT_INSET_DP).toInt()
            setPadding(inset, inset, inset, inset)
            background = GradientDrawable().apply {
                cornerRadius = dp(SEGMENTED_HEIGHT_DP) / 2
                setColor(launcher.getColor(R.color.lilaunch_segmented_track))
            }
        }
        for (large in listOf(false, true)) {
            val segment = TextView(launcher).apply {
                setText(if (large) R.string.lilaunch_customize_large else R.string.lilaunch_customize_small)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, SEGMENT_SP)
                setTextColor(launcher.getColor(R.color.lilaunch_jiggle_text))
                gravity = Gravity.CENTER
                minHeight = dp(SEGMENTED_HEIGHT_DP - 2 * SEGMENT_INSET_DP).toInt()
                minWidth = (dp(SEGMENTED_WIDTH_DP) / 2 - dp(SEGMENT_INSET_DP)).toInt()
                val h = dp(SEGMENT_PADDING_DP).toInt()
                setPadding(h, 0, h, 0)
                setOnClickListener { setLarge(large) }
            }
            sizeButtons[large] = segment
            sizes.addView(segment, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        // Obere Zeile: Segmente mittig, bei „Eingefärbt“ die Pipette rechts (Video Andrew Clare, iOS 18.0),
        // bei Dunkel/Automatisch links der Sonnen-Knopf (Bildschirmfoto iOS 18.0, Karte 33103924)
        val topRow = FrameLayout(launcher)
        dimButton = buildDimButton()
        topRow.addView(dimButton, FrameLayout.LayoutParams(dp(MIN_TOUCH_DP).toInt(), dp(MIN_TOUCH_DP).toInt(), Gravity.START or Gravity.CENTER_VERTICAL))
        topRow.addView(sizes, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        pipette = buildPipette()
        topRow.addView(pipette, FrameLayout.LayoutParams(dp(MIN_TOUCH_DP).toInt(), dp(MIN_TOUCH_DP).toInt(), Gravity.END or Gravity.CENTER_VERTICAL))
        sheet.addView(topRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(TOP_DP).toInt()
        })

        // Erscheinungsbild – bei großer Schrift 2 × 2, damit kein Wort mitten durchbricht (Michelle S3)
        val twoRows = launcher.resources.configuration.fontScale >= LARGE_FONT_SCALE
        val styles = LinearLayout(launcher).apply { orientation = LinearLayout.VERTICAL }
        var styleRow: LinearLayout? = null
        for ((style, label) in listOf(
            // Reihenfolge wie auf dem iOS-18.0-Bildschirmfoto (Michelle)
            LiIconStyle.LIGHT to R.string.lilaunch_customize_light,
            LiIconStyle.DARK to R.string.lilaunch_customize_dark,
            LiIconStyle.AUTO to R.string.lilaunch_customize_auto,
            LiIconStyle.TINTED to R.string.lilaunch_customize_tinted,
        )) {
            val column = LinearLayout(launcher).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                contentDescription = launcher.getString(label)
                setOnClickListener { setStyle(style) }
            }
            val sampleSize = dp(SAMPLE_DP + 2 * RING_GAP_DP).toInt()
            column.addView(
                View(launcher).apply {
                    background = StyleSample(style)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                },
                LinearLayout.LayoutParams(sampleSize, sampleSize),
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
                    topMargin = dp(LABEL_GAP_DP - RING_GAP_DP).toInt()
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
            topMargin = dp(SAMPLE_GAP_DP - RING_GAP_DP).toInt()
        })

        // Eingefärbt: Farbe und Sättigung über die ganze Breite
        tintRow = buildTintRow()
        sheet.addView(tintRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(SECTION_GAP_DP).toInt()
        })

        // Kit-Schatten des Blatts (GROSS, y 8 r 48) – der Rahmen hält oben Platz frei, ein Tippen dort
        // schließt wie ein Tippen daneben (glas-schatten-notiz.md, Schritt 2)
        val frame = app.lawnchair.ui.GlassShadowFrame(launcher, li.material.LiGlas.GROSS, dp(CORNER_DP), onlyTop = true) {
            dialog.cancel()
        }
        frame.addView(sheet, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        frame.target = sheet
        // Über die Gestenleiste heben (bei Gestensteuerung ist navigationBars 0)
        val navBottom = launcher.window?.decorView?.rootWindowInsets?.let {
            maxOf(
                it.getInsets(WindowInsets.Type.navigationBars()).bottom,
                it.getInsets(WindowInsets.Type.mandatorySystemGestures()).bottom,
            )
        } ?: 0
        val side = dp(SIDE_DP).toInt()
        sheet.setPadding(side, 0, side, dp(BOTTOM_DP).toInt() + navBottom)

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
        // Wie iOS: Solange das Blatt offen ist, stehen die Symbole still, ohne „–“ und Kapseln
        dialog.setOnDismissListener { launcher.jiggleMode.pauseForCustomize(false) }
        // iOS 18 (MacRumors „customization panel“): Tipp daneben schließt das Feld und beendet auch
        // den Bearbeitungsmodus
        dialog.setOnCancelListener { launcher.jiggleMode.exit() }
        launcher.jiggleMode.pauseForCustomize(true)
        refresh()
        dialog.show()
    }

    private fun buildPipette() = ImageView(launcher).apply {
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

    /** Sonnen-Knopf: Hintergrundbild bei dunklen Symbolen abdunkeln (iOS 18). */
    private fun buildDimButton() = ImageView(launcher).apply {
        setColorFilter(launcher.getColor(R.color.lilaunch_jiggle_text))
        scaleType = ImageView.ScaleType.CENTER
        contentDescription = launcher.getString(R.string.lilaunch_customize_dim_wallpaper)
        // Für die Bedienungshilfe ein Schalter („Ein/Aus“), nicht „ausgewählt“ (Michelle 0.2.73)
        accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = android.widget.Switch::class.java.name
                info.isCheckable = true
                info.isChecked = prefs.lilaunchDimWallpaper.get()
                info.isSelected = false
            }
        }
        setOnClickListener {
            prefs.lilaunchDimWallpaper.set(!prefs.lilaunchDimWallpaper.get())
            refresh()
        }
    }

    private fun buildTintRow(): View {
        val sliders = LinearLayout(launcher).apply { orientation = LinearLayout.VERTICAL }
        hue = slider(R.string.lilaunch_customize_color, HUE_STEPS)
        saturation = slider(R.string.lilaunch_customize_saturation, SATURATION_STEPS)
        sliders.addView(hue)
        sliders.addView(saturation)
        return sliders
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
                prefs.lilaunchIconTintChosen.set(true)
                LiTintMemory.remember(launcher)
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
        // iOS 18: Beim ersten Wechsel auf „Eingefärbt“ schlägt es eine Farbe aus dem Hintergrund vor
        if (style == LiIconStyle.TINTED && !prefs.lilaunchIconTintChosen.get()) {
            LiWallpaper.currentBlurred()?.let(LiTintMemory::suggestTint)?.let { (hue, saturation) ->
                prefs.lilaunchIconTintHue.set(hue)
                prefs.lilaunchIconTintSaturation.set(saturation)
            }
            prefs.lilaunchIconTintChosen.set(true)
        }
        prefs.lilaunchIconStyle.set(style)
        LiTintMemory.remember(launcher)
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
        // iOS 18: Beim Halten und Ziehen zeigt eine Lupe die Farbe unter dem Finger (8bfd5d7b)
        val catcher = EyedropperLoupe(launcher)
        val dragLayer = launcher.dragLayer
        // Wie iOS 18 (Standbild): während der Pipette nur der Hintergrund, ohne Symbole und Widgets
        launcher.jiggleMode.fadeHomeForOverview(true, PIPETTE_FADE_MS)
        fun colorAt(event: MotionEvent): Int {
            val x = (event.rawX / dragLayer.width * blurred.width).toInt().coerceIn(0, blurred.width - 1)
            val y = (event.rawY / dragLayer.height * blurred.height).toInt().coerceIn(0, blurred.height - 1)
            return blurred.getPixel(x, y)
        }
        catcher.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                    catcher.show(event.x, event.y, colorAt(event))
                MotionEvent.ACTION_UP -> {
                    val hsv = FloatArray(3)
                    Color.colorToHSV(colorAt(event), hsv)
                    prefs.lilaunchIconTintHue.set(hsv[0])
                    prefs.lilaunchIconTintSaturation.set(hsv[1].coerceAtLeast(MIN_PICKED_SATURATION))
                    prefs.lilaunchIconTintChosen.set(true)
                    prefs.lilaunchIconStyle.set(LiIconStyle.TINTED)
                    LiTintMemory.remember(launcher)
                    dragLayer.removeView(catcher)
                    launcher.jiggleMode.fadeHomeForOverview(false, PIPETTE_FADE_MS)
                    refresh()
                    dialog.show()
                }
            }
            true
        }
        dragLayer.addView(catcher, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun refresh() {
        val large = prefs.lilaunchLargeIcons.get()
        sizeButtons.forEach { (key, view) -> markSize(view, key == large) }
        val style = prefs.lilaunchIconStyle.get()
        styleButtons.forEach { (key, view) -> markStyle(view, key == style) }
        tintRow.visibility = if (style == LiIconStyle.TINTED) View.VISIBLE else View.GONE
        pipette.visibility = if (style == LiIconStyle.TINTED) View.VISIBLE else View.GONE
        val dimmed = prefs.lilaunchDimWallpaper.get()
        dimButton.visibility = if (WallpaperDimView.isOffered(launcher)) View.VISIBLE else View.GONE
        dimButton.setImageResource(if (dimmed) R.drawable.lilaunch_ic_sun_dimmed else R.drawable.lilaunch_ic_sun)
        dimButton.isSelected = dimmed
        launcher.findViewById<WallpaperDimView>(R.id.wallpaper_dim)?.update()
        hue.progress = (prefs.lilaunchIconTintHue.get() / 360f * HUE_STEPS).toInt()
        saturation.progress = (prefs.lilaunchIconTintSaturation.get() * SATURATION_STEPS).toInt()
        updateTracks()
    }

    /** Gewähltes Segment auf heller Kapsel, halbfett (UISegmentedControl). */
    private fun markSize(view: TextView, selected: Boolean) {
        view.isSelected = selected
        view.background = if (selected) {
            GradientDrawable().apply {
                cornerRadius = dp(SEGMENTED_HEIGHT_DP - 2 * SEGMENT_INSET_DP) / 2
                setColor(launcher.getColor(R.color.lilaunch_segmented_thumb))
            }
        } else {
            null
        }
        view.typeface = Typeface.create(if (selected) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
    }

    /** Wie iOS 18.0: Ring ums gewählte Symbol, Beschriftung hell statt gedämpft – keine Akzentfarbe. */
    private fun markStyle(view: LinearLayout, selected: Boolean) {
        view.isSelected = selected
        (view.getChildAt(0).background as StyleSample).selected = selected
        (view.getChildAt(1) as TextView).setTextColor(
            launcher.getColor(if (selected) R.color.lilaunch_jiggle_text else R.color.lilaunch_alert_secondary_text),
        )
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

    /**
     * Vorschau je Erscheinungsbild wie iOS 18.0: ein Wetter-Symbol (Sonne hinter Wolke) im jeweiligen
     * Stil, bei „Automatisch“ diagonal geteilt (oben links hell). Gewählt: Ring mit Abstand ums Symbol.
     */
    private inner class StyleSample(private val style: String) : Drawable() {
        var selected = false
            set(value) {
                field = value
                invalidateSelf()
            }
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val clip = Path()
        private val cloud = Path()

        override fun draw(canvas: Canvas) {
            rect.set(bounds)
            rect.inset(dp(RING_GAP_DP), dp(RING_GAP_DP))
            val r = rect.width() * ICON_CORNER
            if (style == LiIconStyle.AUTO) {
                clip.reset()
                clip.moveTo(rect.left, rect.top)
                clip.lineTo(rect.right, rect.top)
                clip.lineTo(rect.left, rect.bottom)
                clip.close()
                canvas.save()
                canvas.clipPath(clip)
                drawIcon(canvas, LiIconStyle.LIGHT, r)
                canvas.restore()
                canvas.save()
                canvas.clipOutPath(clip)
                drawIcon(canvas, LiIconStyle.DARK, r)
                canvas.restore()
            } else {
                drawIcon(canvas, style, r)
            }
            paint.shader = null
            paint.style = Paint.Style.STROKE
            if (selected) {
                paint.strokeWidth = dp(RING_DP)
                paint.color = launcher.getColor(R.color.lilaunch_customize_ring)
                val half = dp(RING_GAP_DP) - dp(RING_DP) / 2
                val outer = RectF(rect).apply { inset(-half, -half) }
                canvas.drawRoundRect(outer, r + half, r + half, paint)
            } else if (style != LiIconStyle.LIGHT && com.android.launcher3.Utilities.isDarkTheme(launcher)) {
                // Im Dunkeln feiner heller Rand, sonst verschwinden Dunkel/Eingefärbt im Blatt (Michelle D2)
                paint.strokeWidth = dp(1f)
                paint.color = Color.argb(0x33, 0xFF, 0xFF, 0xFF)
                canvas.drawRoundRect(rect, r, r, paint)
            }
            paint.style = Paint.Style.FILL
        }

        private fun drawIcon(canvas: Canvas, look: String, r: Float) {
            val w = rect.width()
            val tint = LiIconStyle.tintColors(prefs.lilaunchIconTintHue.get(), prefs.lilaunchIconTintSaturation.get())
            val (bgTop, bgBottom) = when (look) {
                LiIconStyle.LIGHT -> Color.rgb(0x1E, 0x5B, 0xC6) to Color.rgb(0x4F, 0xA3, 0xEC)
                LiIconStyle.TINTED -> tint[0] to darker(tint[0])
                else -> Color.rgb(0x2C, 0x2C, 0x2E) to Color.rgb(0x0E, 0x0E, 0x0F)
            }
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, bgTop, bgBottom, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(rect, r, r, paint)

            // Sonne hinter der Wolke
            paint.shader = null
            paint.color = if (look == LiIconStyle.TINTED) ColorUtils.setAlphaComponent(tint[1], 0xB0) else Color.rgb(0xF8, 0xD6, 0x4E)
            canvas.drawCircle(rect.left + w * 0.62f, rect.top + w * 0.37f, w * 0.16f, paint)

            cloud.reset()
            cloud.addCircle(rect.left + w * 0.45f, rect.top + w * 0.52f, w * 0.15f, Path.Direction.CW)
            cloud.addCircle(rect.left + w * 0.31f, rect.top + w * 0.60f, w * 0.10f, Path.Direction.CW)
            cloud.addCircle(rect.left + w * 0.60f, rect.top + w * 0.59f, w * 0.11f, Path.Direction.CW)
            cloud.addRoundRect(
                rect.left + w * 0.21f, rect.top + w * 0.56f, rect.left + w * 0.71f, rect.top + w * 0.70f,
                w * 0.07f, w * 0.07f, Path.Direction.CW,
            )
            val (cloudTop, cloudBottom) = when (look) {
                LiIconStyle.LIGHT -> Color.WHITE to Color.rgb(0xC9, 0xDB, 0xF0)
                LiIconStyle.TINTED -> tint[1] to darker(tint[1])
                else -> Color.rgb(0xF2, 0xF2, 0xF7) to Color.rgb(0x8E, 0x8E, 0x93)
            }
            paint.shader = LinearGradient(0f, rect.top + w * 0.37f, 0f, rect.top + w * 0.70f, cloudTop, cloudBottom, Shader.TileMode.CLAMP)
            canvas.drawPath(cloud, paint)
            paint.shader = null
        }

        private fun darker(color: Int) = ColorUtils.blendARGB(color, Color.BLACK, 0.35f)

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    private companion object {
        // Maße aus dem iOS-18.0-Bildschirmfoto (1290 px breit, 3×)
        const val SIDE_DP = 16f
        const val CORNER_DP = 33f
        const val TOP_DP = 12f
        const val BOTTOM_DP = 16f
        const val SECTION_GAP_DP = 16f
        const val SEGMENTED_WIDTH_DP = 169f
        const val SEGMENTED_HEIGHT_DP = 32f
        const val SEGMENT_INSET_DP = 2f
        const val SEGMENT_PADDING_DP = 12f
        const val SEGMENT_SP = 15f
        const val SAMPLE_DP = 60f
        const val SAMPLE_GAP_DP = 20f
        const val ICON_CORNER = 0.225f
        const val RING_GAP_DP = 5f
        const val RING_DP = 1.5f
        const val LABEL_SP = 15f
        const val LABEL_GAP_DP = 8f
        const val MIN_TOUCH_DP = 44f
        // Dicke Regler wie iOS 18.0, der Griff so hoch wie die Spur
        const val THUMB_DP = 26f
        const val TRACK_DP = 26f
        const val HUE_STEPS = 360
        const val SATURATION_STEPS = 100
        const val DISABLED_ALPHA = 0.4f
        const val PIPETTE_FADE_MS = 150L
        const val LARGE_FONT_SCALE = 1.3f
        const val MIN_PICKED_SATURATION = 0.25f
    }
}
