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
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.IntentCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.android.launcher3.R
import java.util.concurrent.Executors

/**
 * LiLaunch: Nimmt ein Bild aus einer anderen App als Hintergrundbild an – „Zuschneiden und als
 * Hintergrund festlegen“ (Galerie-Apps landen hier, wenn LiLaunch Home ist), „Verwenden als …“
 * und „Teilen“. LiLaunch setzt das Bild dann selbst und rechnet die unscharfe Fassung für Dock
 * und Ordner; das System könnte das Bild nachträglich nicht herausgeben (Android 13/14).
 * Vorschau mit „Abbrechen“/„Festlegen“, damit keine App ungefragt den Hintergrund ändert.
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
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        // Mittig auf Bildschirmgröße zugeschnitten – genau so setzt LiWallpaper.set das Bild
        val image = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        root.addView(image, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val cancel = pill(R.string.lilaunch_wallpaper_set_cancel, bold = false) { finish() }
        val apply = pill(R.string.lilaunch_wallpaper_set_apply, bold = true) { apply(it) }
        val side = dp(16f)
        root.addView(cancel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply { leftMargin = side })
        root.addView(apply, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply { rightMargin = side })
        root.setOnApplyWindowInsetsListener { _, insets ->
            val top = WindowInsetsCompat.toWindowInsetsCompat(insets).getInsets(WindowInsetsCompat.Type.systemBars()).top + dp(8f)
            listOf(cancel, apply).forEach { (it.layoutParams as FrameLayout.LayoutParams).topMargin = top; it.requestLayout() }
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
                    Toast.makeText(this, R.string.lilaunch_wallpaper_pick_failed, Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    preview = bitmap
                    image.setImageBitmap(bitmap)
                }
            }
        }
    }

    private fun apply(button: View) {
        val target = uri ?: return
        if (busy || preview == null) return
        busy = true
        button.alpha = 0.5f
        val appContext = applicationContext
        worker.execute {
            val ok = LiWallpaper.set(appContext, target)
            runOnUiThread {
                Toast.makeText(
                    appContext,
                    if (ok) R.string.lilaunch_wallpaper_pick_done else R.string.lilaunch_wallpaper_pick_failed,
                    Toast.LENGTH_SHORT,
                ).show()
                setResult(if (ok) RESULT_OK else RESULT_CANCELED)
                finish()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        worker.shutdown()
    }

    private fun pill(label: Int, bold: Boolean, onClick: (View) -> Unit) = TextView(this).apply {
        setText(label)
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        gravity = Gravity.CENTER
        minHeight = dp(44f)
        setPadding(dp(16f), 0, dp(16f), 0)
        background = GradientDrawable().apply {
            cornerRadius = dp(22f).toFloat()
            setColor(ColorUtils.setAlphaComponent(Color.BLACK, 0x66))
        }
        setOnClickListener(onClick)
    }

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

    private companion object {
        const val TAG = "LiLaunchSetWallpaper"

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
