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

package app.lawnchair.today

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import app.lawnchair.LawnchairLauncher
import app.lawnchair.ui.CupertinoAlert
import app.lawnchair.wallpaper.LiWallpaper
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.R
import com.android.launcher3.util.Themes
import com.android.launcher3.views.BaseDragLayer
import com.android.launcher3.widget.LauncherAppWidgetProviderInfo
import kotlin.math.abs
import li.material.LiMaterialRegel

/**
 * LiLaunch (Karte 582a1950): Ansicht „Heute“ wie iOS 18 – links neben der ersten Seite, erreichbar
 * durch Wischen nach rechts ([TodayPage] als linke Overlay-Seite, solange kein Feed-Dienst
 * angebunden ist). Oben das Suchfeld „Suchen“ (lokale Suche), darunter Widgets ohne Namen in den
 * Apple-Größen (Richard 20.10.: 158 × 158, 338 × 158, 338 × 354, Radius 21, Abstand 23), unten
 * „Bearbeiten“. Kein Feed, keine Vorschläge (Wertekompass).
 */
class TodayView(private val launcher: LawnchairLauncher, private val page: TodayPage) :
    AbstractFloatingView(launcher, null) {

    private val content = FrameLayout(launcher)
    private val scroll = ScrollView(launcher)
    private val column = LinearLayout(launcher)
    private var picker: View? = null
    private var editing = false

    private var backdrop: Bitmap? = null
    private val backdropPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dimPaint = Paint()
    private val src = Rect()
    private val dst = RectF()

    private var progress = 0f
    private var animator: ValueAnimator? = null

    private val unit: Float get() = resources.displayMetrics.density
    private val textColor = Themes.getAttrColor(launcher, android.R.attr.textColorPrimary)
    private val isDark = Themes.getAttrBoolean(launcher, R.attr.isMainColorDark)

    init {
        setWillNotDraw(false)
        contentDescription = launcher.getString(R.string.lilaunch_today)
        column.orientation = LinearLayout.VERTICAL
        column.gravity = Gravity.CENTER_HORIZONTAL
        scroll.isVerticalScrollBarEnabled = false
        scroll.overScrollMode = OVER_SCROLL_NEVER
        scroll.addView(column, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        content.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addView(content, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    fun attach() {
        // Ohne Unschärfe (Energiesparen, Kontrast erhöht – ad026645) die deckende Ersatzfläche
        backdrop = LiWallpaper.flaechenBitmap()?.takeIf { LiMaterialRegel.unschaerfeMoeglich(launcher) }
        val lp = BaseDragLayer.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        lp.ignoreInsets = true
        launcher.dragLayer.addView(this, lp)
        mIsOpen = true
        setProgress(0f)
        rebuild()
    }

    /** Baut Suchfeld, Widgets und „Bearbeiten“ neu (auch nach Hinzufügen/Entfernen). */
    fun rebuild() {
        column.removeAllViews()
        val u = unit
        val screenW = (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels).toFloat()
        // Wie die App-Mediathek: kleines Widget 158 dp fest, Rest im Apple-Verhältnis verteilt
        val spare = (screenW - 2 * SMALL_PT * u).coerceAtLeast(0f)
        val margin = spare * MARGIN_PT / (2 * MARGIN_PT + GAP_PT)
        val gap = (spare - 2 * margin).toInt()
        val wide = (screenW - 2 * margin).toInt()
        val bars = launcher.dragLayer.rootWindowInsets?.getInsets(WindowInsets.Type.systemBars())
        column.setPadding(0, (bars?.top ?: 0) + (TOP_PT * u).toInt(), 0, (bars?.bottom ?: 0) + (GAP_PT * u).toInt())

        column.addView(searchField(u), LinearLayout.LayoutParams(wide, (SEARCH_H_PT * u).toInt()).apply {
            bottomMargin = (GAP_PT * u).toInt()
        })

        var pendingSmall: View? = null
        fun flushSmall() {
            val first = pendingSmall ?: return
            pendingSmall = null
            column.addView(row(first, null, gap), LinearLayout.LayoutParams(wide, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = (GAP_PT * u).toInt()
            })
        }
        TodayWidgets.load(launcher).forEach { entry ->
            val view = widgetView(entry, u, wide) ?: return@forEach
            if (entry.size == TodayWidgets.Size.SMALL) {
                val first = pendingSmall
                if (first == null) {
                    pendingSmall = view
                } else {
                    pendingSmall = null
                    column.addView(row(first, view, gap), LinearLayout.LayoutParams(wide, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = (GAP_PT * u).toInt()
                    })
                }
            } else {
                flushSmall()
                column.addView(view, LinearLayout.LayoutParams(wide, view.layoutParams.height).apply {
                    bottomMargin = (GAP_PT * u).toInt()
                })
            }
        }
        flushSmall()

        if (editing) {
            column.addView(pill(launcher.getString(R.string.lilaunch_today_add_widget)) { showPicker() }, pillParams(u))
        }
        column.addView(
            pill(launcher.getString(if (editing) R.string.lilaunch_jiggle_done else R.string.lilaunch_jiggle_edit)) {
                editing = !editing
                rebuild()
            },
            pillParams(u),
        )
    }

    private fun pillParams(u: Float) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (PILL_H_PT * u).toInt()).apply {
        bottomMargin = (GAP_PT * u / 2).toInt()
    }

    private fun row(first: View, second: View?, gap: Int): View {
        val row = LinearLayout(launcher)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(first, LinearLayout.LayoutParams(first.layoutParams.width, first.layoutParams.height))
        if (second != null) {
            row.addView(second, LinearLayout.LayoutParams(second.layoutParams.width, second.layoutParams.height).apply {
                leftMargin = gap
            })
        }
        return row
    }

    private fun plate(radius: Float) = GradientDrawable().apply {
        cornerRadius = radius
        setColor(launcher.getColor(R.color.lilaunch_folder_plate_tint))
    }

    private fun searchField(u: Float): View {
        val field = TextView(launcher)
        field.text = launcher.getString(R.string.lilaunch_today_search)
        field.setTextColor(textColor)
        field.alpha = 0.6f
        field.setTextSize(TypedValue.COMPLEX_UNIT_PX, SEARCH_TEXT_PT * u)
        field.gravity = Gravity.CENTER_VERTICAL
        field.compoundDrawablePadding = (6 * u).toInt()
        field.setPadding((12 * u).toInt(), 0, (12 * u).toInt(), 0)
        launcher.getDrawable(R.drawable.ic_allapps_search)?.mutate()?.let { icon ->
            val s = (22 * u).toInt()
            icon.setBounds(0, 0, s, s)
            icon.setTint(textColor)
            field.setCompoundDrawables(icon, null, null, null)
        }
        field.background = plate(SEARCH_RADIUS_PT * u)
        field.setOnClickListener {
            close(false)
            val searchUiManager = launcher.appsView.searchUiManager
            searchUiManager.setDirectFocus(true)
            searchUiManager.editText?.showKeyboard()
            launcher.stateManager.goToState(com.android.launcher3.LauncherState.ALL_APPS)
        }
        return field
    }

    private fun pill(label: CharSequence, onClick: () -> Unit) = TextView(launcher).apply {
        text = label
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, PILL_TEXT_PT * unit)
        gravity = Gravity.CENTER
        val side = (16 * unit).toInt()
        setPadding(side, 0, side, 0)
        background = plate(PILL_H_PT * unit / 2)
        setOnClickListener { onClick() }
    }

    private fun widgetView(entry: TodayWidgets.Entry, u: Float, wide: Int): View? {
        val manager = AppWidgetManager.getInstance(launcher)
        val providerInfo = manager.getAppWidgetInfo(entry.id) ?: run {
            TodayWidgets.remove(launcher, entry.id)
            return null
        }
        val info = LauncherAppWidgetProviderInfo.fromProviderInfo(launcher, providerInfo)
        val host = launcher.appWidgetHolder.createView(entry.id, info)
        val (w, h) = when (entry.size) {
            TodayWidgets.Size.SMALL -> (SMALL_PT * u).toInt() to (SMALL_PT * u).toInt()
            TodayWidgets.Size.MEDIUM -> wide to (SMALL_PT * u).toInt()
            TodayWidgets.Size.LARGE -> wide to (LARGE_H_PT * u).toInt()
        }
        val density = resources.displayMetrics.density
        runCatching { host.updateAppWidgetSize(Bundle(), listOf(SizeF(w / density, h / density))) }
        val frame = FrameLayout(launcher)
        frame.background = plate(WIDGET_RADIUS_PT * u)
        frame.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, WIDGET_RADIUS_PT * u)
            }
        }
        frame.clipToOutline = true
        frame.addView(host, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        frame.layoutParams = ViewGroup.LayoutParams(w, h)
        if (editing) {
            val wrapper = FrameLayout(launcher)
            wrapper.clipChildren = false
            wrapper.addView(frame, FrameLayout.LayoutParams(w, h))
            wrapper.addView(minus(u) { confirmRemove(entry, providerInfo) }, FrameLayout.LayoutParams((MINUS_PT * u).toInt(), (MINUS_PT * u).toInt()).apply {
                leftMargin = -(MINUS_PT * u / 3).toInt()
                topMargin = -(MINUS_PT * u / 3).toInt()
            })
            wrapper.layoutParams = ViewGroup.LayoutParams(w, h)
            return wrapper
        }
        return frame
    }

    private fun minus(u: Float, onClick: () -> Unit) = TextView(launcher).apply {
        text = "–"
        gravity = Gravity.CENTER
        setTextColor(launcher.getColor(R.color.lilaunch_jiggle_text))
        setTextSize(TypedValue.COMPLEX_UNIT_PX, MINUS_PT * u * 0.8f)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(launcher.getColor(R.color.lilaunch_jiggle_badge))
        }
        contentDescription = launcher.getString(R.string.lilaunch_a11y_remove)
        setOnClickListener { onClick() }
    }

    /** Wie auf dem Home-Bildschirm (15101fb6): Rückfrage nach Apples Wortlaut. */
    private fun confirmRemove(entry: TodayWidgets.Entry, providerInfo: AppWidgetProviderInfo) {
        CupertinoAlert(launcher).show(
            launcher.getString(R.string.lilaunch_widget_remove_title, providerInfo.loadLabel(launcher.packageManager)),
            launcher.getString(R.string.lilaunch_widget_remove_message),
            listOf(
                CupertinoAlert.Action(launcher.getString(R.string.lilaunch_page_remove_action), destructive = true) {
                    TodayWidgets.remove(launcher, entry.id)
                    launcher.appWidgetHolder.deleteAppWidgetId(entry.id)
                    rebuild()
                },
            ),
        )
    }

    /** iOS-Galerie wie auf dem Home-Bildschirm; das Widget landet hier in „Heute“. */
    private fun showPicker() {
        app.lawnchair.jiggle.WidgetGallery(launcher) { info, span ->
            val size = when (span) {
                2 to 2 -> TodayWidgets.Size.SMALL
                4 to 2 -> TodayWidgets.Size.MEDIUM
                else -> TodayWidgets.Size.LARGE
            }
            page.addWidget(info, size)
        }.show()
    }

    /** Frühere einfache Liste (nicht mehr benutzt, bleibt bis zur Abnahme der Galerie). */
    @Suppress("unused")
    private fun showSimplePicker() {
        hidePicker()
        val u = unit
        val layer = FrameLayout(launcher)
        layer.setBackgroundColor(if (isDark) 0x99000000.toInt() else 0x66000000)
        layer.setOnClickListener { hidePicker() }
        val list = LinearLayout(launcher)
        list.orientation = LinearLayout.VERTICAL
        val pad = (16 * u).toInt()
        list.setPadding(pad, pad, pad, pad)
        list.background = plate(WIDGET_RADIUS_PT * u).apply { setColor(launcher.getColor(R.color.lilaunch_menu_material)) }
        list.isClickable = true
        val pm = launcher.packageManager
        val providers = AppWidgetManager.getInstance(launcher).installedProviders
            .sortedWith(compareBy({ it.loadLabel(pm).toString().lowercase() }))
        providers.forEach { provider ->
            val row = LinearLayout(launcher)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            val icon = ImageView(launcher)
            icon.setImageDrawable(runCatching { provider.loadIcon(launcher, resources.displayMetrics.densityDpi) }.getOrNull())
            row.addView(icon, LinearLayout.LayoutParams((36 * u).toInt(), (36 * u).toInt()))
            val label = TextView(launcher)
            val size = TodayWidgets.sizeOf(launcher, provider)
            label.text = provider.loadLabel(pm)
            label.setTextColor(launcher.getColor(R.color.lilaunch_jiggle_text))
            label.setTextSize(TypedValue.COMPLEX_UNIT_PX, 17 * u)
            row.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = (12 * u).toInt() })
            row.setPadding(0, (8 * u).toInt(), 0, (8 * u).toInt())
            row.contentDescription = provider.loadLabel(pm)
            row.setOnClickListener {
                hidePicker()
                page.addWidget(provider, size)
            }
            list.addView(row)
        }
        val listScroll = ScrollView(launcher)
        listScroll.addView(list)
        val bars = launcher.dragLayer.rootWindowInsets?.getInsets(WindowInsets.Type.systemBars())
        layer.addView(listScroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            setMargins(pad, (bars?.top ?: 0) + pad * 2, pad, (bars?.bottom ?: 0) + pad)
        })
        content.addView(layer, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        picker = layer
    }

    private fun hidePicker(): Boolean {
        val layer = picker ?: return false
        picker = null
        content.removeView(layer)
        return true
    }

    fun setProgress(value: Float) {
        progress = value.coerceIn(0f, 1f)
        val w = (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels).toFloat()
        content.translationX = -(1f - progress) * w
        launcher.workspace.setOverlayVerschub(progress * w)
        launcher.hotseat.alpha = 1f - progress
        launcher.workspace.pageIndicator?.let { (it as View).alpha = 1f - progress }
        invalidate()
    }

    fun settle(open: Boolean) {
        animator?.cancel()
        val target = if (open) 1f else 0f
        val anim = ValueAnimator.ofFloat(progress, target)
        anim.duration = (SETTLE_MS * abs(target - progress).coerceAtLeast(0.3f)).toLong()
        anim.interpolator = PathInterpolator(0.25f, 0.1f, 0.25f, 1f)
        anim.addUpdateListener { setProgress(it.animatedValue as Float) }
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                animator = null
                if (!open) detach()
            }
        })
        animator = anim
        anim.start()
    }

    private fun detach() {
        mIsOpen = false
        animator?.cancel()
        setProgress(0f)
        launcher.dragLayer.removeView(this)
        page.onClosed(this)
    }

    override fun handleClose(animate: Boolean) {
        if (!mIsOpen) return
        if (animate && isAttachedToWindow) settle(false) else detach()
    }

    override fun onBackInvoked() {
        when {
            hidePicker() -> Unit
            editing -> {
                editing = false
                rebuild()
            }
            else -> super.onBackInvoked()
        }
    }

    override fun isOfType(type: Int) = type and TYPE_OPTIONS_POPUP_DIALOG != 0

    override fun onControllerInterceptTouchEvent(ev: MotionEvent): Boolean = false

    // Wischen nach links schließt „Heute“ (zurück zur ersten Seite)
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private val touchSlop = ViewConfiguration.get(launcher).scaledTouchSlop
    private var velocityTracker: android.view.VelocityTracker? = null

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (picker != null) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                dragging = false
                velocityTracker?.recycle()
                velocityTracker = android.view.VelocityTracker.obtain().apply { addMovement(ev) }
            }
            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(ev)
                val dx = downX - ev.x
                if (dx > touchSlop && dx > abs(ev.y - downY) * 1.5f) {
                    dragging = true
                    downX = ev.x + (1f - progress) * width
                    return true
                }
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!dragging) return ev.actionMasked == MotionEvent.ACTION_DOWN
        velocityTracker?.addMovement(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> setProgress(1f - (downX - ev.x) / width)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val vt = velocityTracker
                vt?.computeCurrentVelocity(1000)
                val vx = vt?.xVelocity ?: 0f
                dragging = false
                val flingPx = FLING_DP * resources.displayMetrics.density
                settle(if (abs(vx) > flingPx) vx > 0 else progress > 0.5f)
                velocityTracker?.recycle()
                velocityTracker = null
            }
        }
        return true
    }

    override fun dispatchDraw(canvas: Canvas) {
        val bitmap = backdrop
        if (bitmap != null) {
            val scale = LiWallpaper.wallpaperScale()
            val w = width.toFloat()
            val h = height.toFloat()
            src.set(0, 0, bitmap.width, bitmap.height)
            dst.set((w - w * scale) / 2f, (h - h * scale) / 2f, (w + w * scale) / 2f, (h + h * scale) / 2f)
            backdropPaint.alpha = (progress * 255).toInt()
            canvas.drawBitmap(bitmap, src, dst, backdropPaint)
            dimPaint.color = launcher.getColor(R.color.lilaunch_folder_plate_tint)
        } else {
            dimPaint.color = if (isDark) FALLBACK_DARK else FALLBACK_LIGHT
        }
        dimPaint.alpha = (Color.alpha(dimPaint.color) * progress).toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)
        super.dispatchDraw(canvas)
    }

    private companion object {
        const val MARGIN_PT = 27.3f
        const val GAP_PT = 23.6f
        const val SMALL_PT = 158f
        const val LARGE_H_PT = 354f
        const val WIDGET_RADIUS_PT = 28f // Kit 27 Widgets r28 (0:8901 ff., c9d8ee28 Punkt 9)
        const val TOP_PT = 23f // wie die Mediathek (Michelle 0.2.82: 8 zu knapp)
        const val SEARCH_H_PT = 46.7f
        const val SEARCH_RADIUS_PT = 12f
        const val SEARCH_TEXT_PT = 17f
        const val PILL_H_PT = 34f
        const val PILL_TEXT_PT = 15f
        const val MINUS_PT = 24f
        const val SETTLE_MS = 350L
        const val FLING_DP = 500f
        const val FALLBACK_LIGHT = 0x73000000
        const val FALLBACK_DARK = -0x67000000 // 0x99000000
    }
}
