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

import app.lawnchair.wallpaper.LiWallpaper
import android.graphics.Shader
import android.graphics.RectF
import android.graphics.Rect
import android.graphics.PixelFormat
import android.graphics.Paint
import android.graphics.Outline
import android.graphics.Matrix
import android.graphics.ColorFilter
import android.graphics.Canvas
import android.graphics.BitmapShader
import android.graphics.Bitmap
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import app.lawnchair.LawnchairLauncher
import app.lawnchair.wallpaper.MaterialPlateDrawable
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.CellLayout
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.LauncherSettings
import com.android.launcher3.R
import com.android.launcher3.views.BaseDragLayer
import com.android.launcher3.widget.LauncherAppWidgetProviderInfo
import com.android.launcher3.widget.PendingAddWidgetInfo
import java.text.Collator
import li.material.LiMaterial

/**
 * LiLaunch (Karte 82c8a286): Widget-Galerie wie iOS 18 (Bearbeiten › Widget hinzufügen). Blatt von
 * unten mit Suchfeld „In Widgets suchen“ und den Apps mit Widgets (alphabetisch); Tipp auf eine App
 * zeigt ihre Widgets nebeneinander (nur Apples Größen klein/mittel/groß) mit „Widget hinzufügen“.
 * Das Widget landet auf dem ersten freien Platz der aktuellen Seite, sonst einer späteren, sonst
 * einer neuen Seite. „Vorschläge“ fehlt bewusst (bei Apple aus dem Nutzungsverhalten).
 */
class WidgetGallery(
    private val launcher: LawnchairLauncher,
    /** Statt auf den Home-Bildschirm: gewähltes Widget mit Apple-Größe (Spalten, Zeilen) hierhin. */
    private val onPick: ((LauncherAppWidgetProviderInfo, Pair<Int, Int>) -> Unit)? = null,
) : AbstractFloatingView(launcher, null) {

    private val sheet = LinearLayout(launcher)
    private val body = FrameLayout(launcher)
    private val textColor = launcher.getColor(R.color.lilaunch_jiggle_text)
    private val accent = launcher.getColor(R.color.lilaunch_dialog_action)
    private val density = resources.displayMetrics.density
    private var groups: List<Pair<CharSequence, List<LauncherAppWidgetProviderInfo>>> = emptyList()
    private var appIcons = HashMap<String, Drawable?>()

    private fun dp(v: Float) = v * density

    init {
        setBackgroundColor(0x66000000)
        setOnClickListener { close(true) }
        sheet.orientation = LinearLayout.VERTICAL
        sheet.isClickable = true
        // LiMaterial THICK wie iOS-Blätter (4f88a970)
        sheet.background = MaterialPlateDrawable(sheet, LiMaterial.THICK, dp(SHEET_RADIUS_DP), onlyTop = true)
        // Griff oben
        sheet.addView(View(launcher).apply {
            background = GradientDrawable().apply {
                cornerRadius = dp(2.5f)
                setColor(ColorUtils.setAlphaComponent(textColor, 0x4D))
            }
        }, LinearLayout.LayoutParams(dp(36f).toInt(), dp(5f).toInt()).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(6f).toInt()
            bottomMargin = dp(10f).toInt()
        })
        sheet.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    fun show() {
        loadGroups()
        val lp = BaseDragLayer.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        lp.ignoreInsets = true
        launcher.dragLayer.addView(this, lp)
        mIsOpen = true
        // dragLayer.insets statt rootWindowInsets: Letzteres war hier noch leer, das Blatt lag unter
        // der Statusleiste (Michelle 0.2.84)
        val insets = launcher.dragLayer.insets
        val top = insets.top + dp(SHEET_TOP_DP).toInt()
        addView(sheet, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            topMargin = top
        })
        sheet.setPadding(0, 0, 0, insets.bottom)
        showList("")
        sheet.translationY = resources.displayMetrics.heightPixels.toFloat()
        sheet.animate().translationY(0f).setDuration(ANIM_MS).start()
    }

    private fun loadGroups() {
        val pm = launcher.packageManager
        val idp = InvariantDeviceProfile.INSTANCE.get(launcher)
        val byPackage = LinkedHashMap<String, MutableList<LauncherAppWidgetProviderInfo>>()
        AppWidgetManager.getInstance(launcher).installedProviders.forEach { provider ->
            val info = LauncherAppWidgetProviderInfo.fromProviderInfo(launcher, provider)
            info.initSpans(launcher, idp)
            if (sizeLabel(info) == null) return@forEach
            byPackage.getOrPut(provider.provider.packageName) { mutableListOf() }.add(info)
        }
        val collator = Collator.getInstance()
        groups = byPackage.map { (pkg, list) ->
            val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)) }.getOrDefault(pkg)
            // Symbol wie auf dem Home-Bildschirm (Squircle, Darstellung), nicht Androids rundes
            appIcons[pkg] = launcher.appsView.appsStore.apps.firstOrNull { it.targetPackage == pkg }
                ?.newIcon(launcher, 0)
                ?: runCatching { pm.getApplicationIcon(pkg) }.getOrNull()
            label to list.sortedBy { it.spanX * it.spanY }
        }.sortedWith { a, b -> collator.compare(a.first.toString(), b.first.toString()) }
    }

    /** Apples Größen: klein 2 × 2, mittel 4 × 2, groß 4 × 4 (Richard 20.10.); andere ausblenden. */
    private fun sizeLabel(info: LauncherAppWidgetProviderInfo): Int? = when {
        info.spanX <= 2 && info.spanY <= 2 -> R.string.lilaunch_widget_small
        info.spanX <= 4 && info.spanY <= 2 -> R.string.lilaunch_widget_medium
        info.spanX <= 4 && info.spanY <= 4 -> R.string.lilaunch_widget_large
        else -> null
    }

    private fun targetSpan(info: LauncherAppWidgetProviderInfo) = when {
        info.spanX <= 2 && info.spanY <= 2 -> 2 to 2
        info.spanY <= 2 -> 4 to 2
        else -> 4 to 4
    }

    private fun showList(query: String) {
        body.removeAllViews()
        val column = LinearLayout(launcher)
        column.orientation = LinearLayout.VERTICAL
        val side = dp(SIDE_DP).toInt()
        column.setPadding(side, 0, side, side)

        val search = EditText(launcher)
        search.hint = launcher.getString(R.string.lilaunch_widget_search)
        search.setText(query)
        search.setSelection(query.length)
        search.isSingleLine = true
        search.setTextColor(textColor)
        search.setHintTextColor(ColorUtils.setAlphaComponent(textColor, 0x99))
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        search.setPadding(dp(12f).toInt(), 0, dp(12f).toInt(), 0)
        search.background = GradientDrawable().apply {
            cornerRadius = dp(10f)
            setColor(ColorUtils.setAlphaComponent(textColor, 0x1F))
        }
        val list = LinearLayout(launcher)
        list.orientation = LinearLayout.VERTICAL
        fun fill(q: String) {
            list.removeAllViews()
            val needle = q.trim().lowercase()
            groups.filter { needle.isEmpty() || it.first.toString().lowercase().contains(needle) }.forEach { (label, infos) ->
                list.addView(appRow(label, infos))
            }
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = fill(s?.toString().orEmpty())
        })
        column.addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36f).toInt()).apply {
            bottomMargin = dp(12f).toInt()
        })
        column.addView(list)
        fill(query)
        val scroll = ScrollView(launcher)
        scroll.addView(column)
        body.addView(scroll)
    }

    private fun appRow(label: CharSequence, infos: List<LauncherAppWidgetProviderInfo>): View {
        val row = LinearLayout(launcher)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(8f).toInt(), 0, dp(8f).toInt())
        val icon = ImageView(launcher)
        icon.setImageDrawable(appIcons[infos.first().provider.packageName])
        icon.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        row.addView(icon, LinearLayout.LayoutParams(dp(36f).toInt(), dp(36f).toInt()))
        val name = TextView(launcher)
        name.text = label
        name.setTextColor(textColor)
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        row.addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            leftMargin = dp(12f).toInt()
        })
        row.contentDescription = label
        row.setOnClickListener { showApp(label, infos) }
        return row
    }

    /** Widgets einer App nebeneinander, darunter Name/Größe und „Widget hinzufügen“. */
    private fun showApp(label: CharSequence, infos: List<LauncherAppWidgetProviderInfo>) {
        body.removeAllViews()
        val column = LinearLayout(launcher)
        column.orientation = LinearLayout.VERTICAL
        column.gravity = Gravity.CENTER_HORIZONTAL
        // HIG „Sheets“: „Abbrechen“ oben links in der 44er-Knopfzeile, Text Regular 17 in Akzent (968d1f55 Punkt 2)
        val back = TextView(launcher)
        back.text = launcher.getString(android.R.string.cancel)
        back.setTextColor(accent)
        back.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        back.gravity = Gravity.CENTER_VERTICAL
        back.minHeight = dp(44f).toInt()
        back.setPadding(dp(16f).toInt(), 0, dp(16f).toInt(), 0)
        back.setOnClickListener { showList("") }
        column.addView(back, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.START
        })
        val title = TextView(launcher)
        title.text = label
        title.setTextColor(textColor)
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        title.typeface = Typeface.create(Typeface.DEFAULT, 700, false)
        column.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(16f).toInt()
        })
        var selected = infos.first()
        val caption = TextView(launcher)
        caption.setTextColor(textColor)
        caption.gravity = Gravity.CENTER
        caption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        fun describe(info: LauncherAppWidgetProviderInfo) {
            selected = info
            val size = sizeLabel(info)?.let { launcher.getString(it) }.orEmpty()
            // iOS zeigt je Widget eine Beschreibung (968d1f55 Punkt 1); Android 12+ liefert sie mit
            val description = info.loadDescription(launcher)?.toString()?.takeIf { it.isNotBlank() }
            caption.text = listOfNotNull(info.loadLabel(launcher.packageManager), description, size)
                .joinToString("\n")
        }
        val strip = LinearLayout(launcher)
        strip.orientation = LinearLayout.HORIZONTAL
        strip.gravity = Gravity.CENTER_VERTICAL
        val side = dp(SIDE_DP).toInt()
        strip.setPadding(side, 0, side, 0)
        infos.forEach { info ->
            val (sx, sy) = targetSpan(info)
            val w = dp(if (sx == 2) SMALL_DP else WIDE_DP).toInt()
            val h = dp(if (sy == 2) SMALL_DP else LARGE_H_DP).toInt()
            val preview = previewView(info)
            // iOS zeigt die Vorschau auf einer Fläche wie am Home-Bildschirm (Michelle 0.2.105: weiße
            // Uhrzeit auf hellgrauer Kachel kaum lesbar) – Ausschnitt der unscharfen Fassung, sonst dunkel
            preview.background = WallpaperTileDrawable(LiWallpaper.currentBlurred(), dp(21f))
            preview.clipToOutline = true
            preview.contentDescription = info.loadLabel(launcher.packageManager)
            preview.setOnClickListener { describe(info) }
            strip.addView(preview, LinearLayout.LayoutParams(w, h).apply { rightMargin = dp(16f).toInt() })
        }
        describe(selected)
        val pager = HorizontalScrollView(launcher)
        pager.isHorizontalScrollBarEnabled = false
        pager.addView(strip)
        column.addView(pager, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(LARGE_H_DP).toInt()))
        column.addView(caption, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(16f).toInt()
            bottomMargin = dp(20f).toInt()
        })
        val add = TextView(launcher)
        add.text = launcher.getString(R.string.lilaunch_jiggle_add_widget)
        // iOS: Plus-Symbol vor dem Text (Lokalisierung mit führendem Leerzeichen, 968d1f55 Punkt 3)
        add.setCompoundDrawablesRelativeWithIntrinsicBounds(
            launcher.getDrawable(R.drawable.ic_plus)?.mutate()?.apply {
                setTint(0xFFFFFFFF.toInt())
                setBounds(0, 0, dp(17f).toInt(), dp(17f).toInt())
            },
            null, null, null,
        )
        add.compoundDrawablePadding = dp(6f).toInt()
        add.setPadding(dp(20f).toInt(), 0, dp(20f).toInt(), 0)
        add.setTextColor(0xFFFFFFFF.toInt())
        add.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        add.typeface = Typeface.create(Typeface.DEFAULT, 600, false)
        add.gravity = Gravity.CENTER
        add.background = GradientDrawable().apply {
            cornerRadius = dp(25f)
            setColor(accent)
        }
        add.setOnClickListener { addToHome(selected) }
        column.addView(add, LinearLayout.LayoutParams(dp(260f).toInt(), dp(50f).toInt()).apply {
            bottomMargin = dp(16f).toInt()
        })
        val scroll = ScrollView(launcher)
        scroll.addView(column)
        body.addView(scroll)
    }

    /**
     * Vorschau eines Widgets: Bild, sonst die Vorschau-Ansicht (previewLayout, Android 12+, z. B. die
     * Digitaluhr – Michelle 0.2.103), erst zuletzt das App-Symbol.
     */
    private fun previewView(info: LauncherAppWidgetProviderInfo): View {
        val image = runCatching { info.loadPreviewImage(launcher, resources.displayMetrics.densityDpi) }.getOrNull()
        if (image == null && info.previewLayout != 0) {
            // Ein Bedienelement in der Vorschau darf nichts auslösen: der Rahmen nimmt jede Berührung
            val frame = object : FrameLayout(launcher) {
                override fun onInterceptTouchEvent(ev: MotionEvent) = true
            }
            val applied = runCatching {
                android.widget.RemoteViews(info.provider.packageName, info.previewLayout).apply(launcher, frame)
            }.getOrNull()
            if (applied != null) {
                frame.addView(applied, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER,
                ))
                return frame
            }
        }
        return ImageView(launcher).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageDrawable(image ?: appIcons[info.provider.packageName])
        }
    }

    /** Erster freier Platz: aktuelle Seite, dann folgende, dann neue Seite am Ende. */
    private fun addToHome(info: LauncherAppWidgetProviderInfo) {
        val (spanX, spanY) = targetSpan(info)
        onPick?.let {
            close(false)
            it(info, spanX to spanY)
            return
        }
        val workspace = launcher.workspace
        val order = workspace.screenOrder
        val current = workspace.getScreenIdForPageIndex(workspace.currentPage)
        val ids = (0 until order.size()).map { order.get(it) }
        val start = ids.indexOf(current).coerceAtLeast(0)
        val cell = IntArray(2)
        var screenId = -1
        for (id in ids.drop(start) + ids.take(start)) {
            val layout = workspace.getScreenWithId(id) as? CellLayout ?: continue
            if (layout.findCellForSpan(cell, spanX, spanY)) {
                screenId = id
                break
            }
        }
        if (screenId < 0) {
            screenId = (ids.maxOrNull() ?: 0) + 1
            workspace.insertNewWorkspaceScreen(screenId, workspace.childCount)
            cell[0] = 0
            cell[1] = 0
        }
        close(false)
        val pending = PendingAddWidgetInfo(info, LauncherSettings.Favorites.CONTAINER_DESKTOP)
        launcher.addPendingItem(pending, LauncherSettings.Favorites.CONTAINER_DESKTOP, screenId, cell, spanX, spanY)
        workspace.snapToPage(workspace.getPageIndexForScreenId(screenId))
    }

    override fun handleClose(animate: Boolean) {
        if (!mIsOpen) return
        mIsOpen = false
        if (animate) {
            sheet.animate().translationY(height.toFloat()).setDuration(ANIM_MS)
                .withEndAction { launcher.dragLayer.removeView(this) }.start()
        } else {
            launcher.dragLayer.removeView(this)
        }
    }

    override fun isOfType(type: Int) = type and TYPE_OPTIONS_POPUP_DIALOG != 0

    override fun onControllerInterceptTouchEvent(ev: MotionEvent) = false

    private companion object {
        const val SHEET_RADIUS_DP = 38f
        const val SHEET_TOP_DP = 10f
        const val SIDE_DP = 20f
        const val SMALL_DP = 158f
        const val WIDE_DP = 338f
        const val LARGE_H_DP = 354f
        const val ANIM_MS = 300L
    }
}

/**
 * Kachel hinter einer Widget-Vorschau: Mitte der unscharfen Hintergrundfassung, randlos eingepasst,
 * mit runden Ecken. Ohne Fassung (fremdes Bild) eine dunkle, durchscheinende Fläche (nicht belegt).
 */
private class WallpaperTileDrawable(private val bitmap: Bitmap?, private val radius: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()

    init {
        if (bitmap != null) {
            paint.shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        } else {
            paint.color = 0x99000000.toInt()
        }
    }

    override fun onBoundsChange(bounds: Rect) {
        rect.set(bounds)
        val b = bitmap ?: return
        val scale = maxOf(bounds.width() / b.width.toFloat(), bounds.height() / b.height.toFloat())
        paint.shader.setLocalMatrix(
            Matrix().apply {
                setScale(scale, scale)
                postTranslate(
                    bounds.left + (bounds.width() - b.width * scale) / 2f,
                    bounds.top + (bounds.height() - b.height * scale) / 2f,
                )
            },
        )
    }

    override fun draw(canvas: Canvas) {
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    override fun getOutline(outline: Outline) {
        outline.setRoundRect(bounds, radius)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
