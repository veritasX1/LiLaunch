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

package app.lawnchair.wallpaper

import android.app.Activity
import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.format.DateFormat
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.IntentCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.lawnchair.ui.CupertinoActionSheet
import app.lawnchair.ui.CupertinoAlert
import com.android.launcher3.R
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * LiLaunch: Nimmt ein Bild aus einer anderen App als Hintergrundbild an – „Zuschneiden und als
 * Hintergrund festlegen“ (Galerie-Apps landen hier, wenn LiLaunch Home ist), „Verwenden als …“
 * und „Teilen“. LiLaunch setzt das Bild dann selbst und rechnet die unscharfe Fassung für Dock
 * und Ordner; das System könnte das Bild nachträglich nicht herausgeben (Android 13/14).
 * Ablauf wie iOS 18 „Als Hintergrund verwenden“ (Apple Support 102638): Vorschau des Sperrbildschirms
 * mit Datum und Uhrzeit, oben „Abbrechen“ und „Hinzufügen“, danach Aktionsblatt „Als Hintergrundpaar
 * festlegen“. Ohne Toast – iOS kehrt einfach zur aufrufenden App zurück. So ändert auch keine App
 * ungefragt den Hintergrund.
 */
class SetWallpaperActivity : Activity() {

    private val worker = Executors.newSingleThreadExecutor()
    private var uri: Uri? = null
    private var preview: Bitmap? = null
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        uri = imageUri(intent)
        if (uri == null) {
            finish()
            return
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Wie iOS: Vorschau ohne Statusleiste, sie stieß an die Knöpfe (Michelle 0.2.49)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        // Mittig auf Bildschirmgröße zugeschnitten – genau so setzt LiWallpaper.set das Bild
        val image = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        root.addView(image, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // Sperrbildschirm-Vorschau: Datum über der großen Uhrzeit, mittig (iOS 18)
        val now = Date()
        val clock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(label(DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), now), DATE_SP, 600))
            addView(label(DateFormat.getTimeFormat(this@SetWallpaperActivity).format(now), TIME_SP, 700).apply {
                includeFontPadding = false
            })
        }
        root.addView(clock, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))

        val cancel = pill(R.string.lilaunch_wallpaper_set_cancel, bold = false) { finish() }
        val add = pill(R.string.lilaunch_wallpaper_set_add, bold = true) { askHowToSet() }
        val side = dp(16f)
        root.addView(cancel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply { leftMargin = side })
        root.addView(add, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply { rightMargin = side })
        root.setOnApplyWindowInsetsListener { _, insets ->
            // Ausgeblendete Statusleiste: oben nur Kamera-Aussparung beachten
            val top = WindowInsetsCompat.toWindowInsetsCompat(insets).getInsets(WindowInsetsCompat.Type.displayCutout()).top + dp(8f)
            listOf(cancel, add).forEach { (it.layoutParams as FrameLayout.LayoutParams).topMargin = top; it.requestLayout() }
            (clock.layoutParams as FrameLayout.LayoutParams).topMargin = top + dp(CLOCK_TOP_DP)
            clock.requestLayout()
            insets
        }
        setContentView(root)

        val target = uri!!
        val metrics = resources.displayMetrics
        worker.execute {
            val bitmap = try {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, target)) { decoder, info, _ ->
                    // Vorschau nur in Bildschirmgröße dekodieren
                    val scale = maxOf(metrics.widthPixels.toFloat() / info.size.width, metrics.heightPixels.toFloat() / info.size.height)
                    if (scale < 1f) decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
                }
            } catch (e: Exception) {
                Log.w(TAG, "Bild nicht lesbar", e)
                null
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (bitmap == null) {
                    showFailure(R.string.lilaunch_wallpaper_open_failed)
                } else {
                    preview = bitmap
                    image.setImageBitmap(bitmap)
                }
            }
        }
    }

    private fun askHowToSet() {
        if (busy || preview == null) return
        CupertinoActionSheet(this).show(
            null,
            listOf(CupertinoAlert.Action(getText(R.string.lilaunch_wallpaper_set_pair)) { apply() }),
        )
    }

    private fun apply() {
        val target = uri ?: return
        if (busy) return
        busy = true
        val appContext = applicationContext
        worker.execute {
            val ok = LiWallpaper.set(appContext, target)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (ok) {
                    setResult(RESULT_OK)
                    finish()
                } else {
                    busy = false
                    showFailure(R.string.lilaunch_wallpaper_pick_failed)
                }
            }
        }
    }

    private fun showFailure(message: Int) {
        CupertinoAlert(this).show(
            getText(message),
            null,
            emptyList(),
            cancelLabel = getText(android.R.string.ok),
            onCancel = { if (preview == null) finish() },
        )
    }

    private fun label(value: CharSequence, sizeSp: Float, weight: Int) = TextView(this).apply {
        text = value
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        typeface = Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), weight, false)
        gravity = Gravity.CENTER
        setShadowLayer(dp(6f).toFloat(), 0f, 0f, ColorUtils.setAlphaComponent(Color.BLACK, 0x40))
    }

    override fun onDestroy() {
        super.onDestroy()
        worker.shutdown()
    }

    private fun pill(label: Int, bold: Boolean, onClick: (View) -> Unit) = TextView(this).apply {
        setText(label)
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        minHeight = dp(44f)
        setPadding(dp(16f), 0, dp(16f), 0)
        background = GradientDrawable().apply {
            cornerRadius = dp(22f).toFloat()
            // Graues Material wie die Knöpfe im iOS-Hintergrund-Editor
            setColor(ColorUtils.setAlphaComponent(Color.rgb(0x3A, 0x3A, 0x3C), 0xB3))
        }
        setOnClickListener(onClick)
    }

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

    private companion object {
        const val TAG = "LiLaunchSetWallpaper"
        const val DATE_SP = 20f
        const val TIME_SP = 92f
        const val CLOCK_TOP_DP = 44f

        fun imageUri(intent: Intent?): Uri? {
            intent ?: return null
            return when (intent.action) {
                Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                Intent.ACTION_ATTACH_DATA, WallpaperManager.ACTION_CROP_AND_SET_WALLPAPER -> intent.data
                else -> null
            } ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        }
    }
}
