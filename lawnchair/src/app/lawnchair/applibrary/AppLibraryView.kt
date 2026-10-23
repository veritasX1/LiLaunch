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

package app.lawnchair.applibrary

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import app.lawnchair.ui.popup.AppOptionsPopup
import app.lawnchair.LawnchairLauncher
import app.lawnchair.lock.AppLock
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.util.firstBlocking
import app.lawnchair.wallpaper.LiWallpaper
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.util.Executors
import com.android.launcher3.util.Themes
import com.android.launcher3.views.BaseDragLayer
import kotlin.math.abs
import li.material.LiMaterialRegel

/**
 * LiLaunch (Karte 582a1950): App-Mediathek wie iOS 18 – rechts neben der letzten Seite, erreichbar
 * durch Weiterwischen nach links ([AppLibrary] am rechten Rand des Workspace). Maße nach Apples
 * Handbuch-Abbildung und Newsroom-Bild (Richard 20.10., 393 pt): Rand 27,3, Kachel 158 mit Radius 21,
 * Abstand 23,6, Reihe 196; in der Kachel Symbole 60 (Innenabstand 12, Lücke 14), 2×2-Feld mit
 * 23er-Symbolen (Lücke 7); Suchfeld 46,7 hoch, so breit wie die Kachelreihe. pt = dp, die übrige
 * Breite geht im Verhältnis an Rand und Abstand. Die aufgeklappte Kategorie ist noch ohne Apple-Beleg.
 */
class AppLibraryView(private val launcher: LawnchairLauncher) : AbstractFloatingView(launcher, null), app.lawnchair.wallpaper.GlasGrund {

    // Die Mediathek liegt auf der Glas-Fassung Frost 16 – Glas darf nicht schärfer werden als sie (7c528076)
    override val glasGrundUnscharf: Boolean get() = true


    /** Inhalt, der beim Hereinwischen von rechts kommt; der Hintergrund bleibt stehen und blendet ein. */
    private val content = FrameLayout(launcher)
    private val scroll = ScrollView(launcher)
    private val grid = LinearLayout(launcher)
    private var expanded: View? = null

    private var backdrop: Bitmap? = null
    private val backdropPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dimPaint = Paint()
    private val listDimPaint = Paint()
    private val src = Rect()
    private val dst = RectF()

    private var progress = 0f
    private var animator: ValueAnimator? = null

    /** Apples pt als dp (Michelles Regel: Kachel 158 dp fest); die übrige Breite verteilt [build]. */
    private val unit: Float get() = resources.displayMetrics.density
    private var searchWidth = 0
    private var search: View? = null
    private var searchInput: android.widget.EditText? = null
    private var cancel: TextView? = null
    private var list: AppLibraryList? = null
    private var allApps: List<AppInfo> = emptyList()

    // Über der unscharfen Tapete wie am iPhone weiß mit Schatten (Michelle 21.10., iOS 26.5),
    // ohne Unschärfe die Theme-Farbe auf der Ersatzfläche
    private val onWallpaper = LiMaterialRegel.unschaerfeMoeglich(launcher)
    private val textColor = if (onWallpaper) Color.WHITE else Themes.getAttrColor(launcher, android.R.attr.textColorPrimary)

    private fun TextView.wallpaperShadow() {
        if (onWallpaper) setShadowLayer(2 * resources.displayMetrics.density, 0f, 0.5f * resources.displayMetrics.density, 0x66000000)
    }
    private val isDark = Themes.getAttrBoolean(launcher, R.attr.isMainColorDark)

    init {
        setWillNotDraw(false)
        contentDescription = launcher.getString(R.string.lilaunch_library)
        scroll.isVerticalScrollBarEnabled = false
        scroll.overScrollMode = OVER_SCROLL_NEVER
        scroll.addView(grid, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        grid.orientation = LinearLayout.VERTICAL
        content.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addView(content, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        dimPaint.color = launcher.getColor(R.color.lilaunch_folder_plate_tint)
    }

    /** Hängt die (noch unsichtbare) Mediathek an und lädt die Kategorien. */
    fun attach() {
        // Ohne Unschärfe (Energiesparen, Kontrast erhöht – ad026645) die deckende Ersatzfläche
        // Mittlere Unschärfe wie am iPhone (Übergang ≈ 30 pt, Streifen erkennbar): Glas-Fassung Frost 16
        // statt σ 50 (Michelle 21.10., iOS 26.5)
        backdrop = (LiWallpaper.glassBitmap(LiWallpaper.GRUND_FROST) ?: LiWallpaper.currentBlurred())
            ?.takeIf { LiMaterialRegel.unschaerfeMoeglich(launcher) }
        val dragLayer = launcher.dragLayer
        val lp = BaseDragLayer.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        lp.ignoreInsets = true
        dragLayer.addView(this, lp)
        mIsOpen = true
        setProgress(0f)
        load()
    }

    private fun load() {
        val apps = launcher.appsView.appsStore.apps.toList()
        val context = launcher.applicationContext
        Executors.UI_HELPER_EXECUTOR.execute {
            // Ausgeblendete Apps erscheinen wie in der App-Liste nicht
            val hidden = runCatching { PreferenceManager2.getInstance(context).hiddenApps.get().firstBlocking() }
                .getOrDefault(emptySet())
            val visible = apps.filter { it.toComponentKey().toString() !in hidden }
            // Phase 5: ausgeblendete und gesperrte Apps nur im Ordner „Ausgeblendet“ ganz unten
            val secret = apps.filter { AppLock.isHidden(context, it) }
            val categories = AppLibraryCategories.categorize(context, visible) +
                listOfNotNull(secret.takeIf { it.isNotEmpty() }?.let { Category.HIDDEN to it })
            Executors.MAIN_EXECUTOR.execute {
                if (isAttachedToWindow) {
                    allApps = visible
                    build(categories)
                }
            }
        }
    }

    private fun build(categories: List<Pair<Category, List<AppInfo>>>) {
        grid.removeAllViews()
        val u = unit
        // Breite über zwei Kacheln hinaus im Apple-Verhältnis Rand : Abstand verteilen (Richard 20.10.,
        // g84: Rand ≈ 40,5 dp, Abstand ≈ 35 dp, Suchfeld ≈ 351 dp)
        val screenW = (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels).toFloat()
        val spare = (screenW - 2 * TILE_PT * u).coerceAtLeast(0f)
        val margin = spare * MARGIN_PT / (2 * MARGIN_PT + GAP_PT)
        val gap = (spare - 2 * margin).toInt()
        searchWidth = (screenW - 2 * margin).toInt()
        val bars = launcher.dragLayer.rootWindowInsets?.getInsets(WindowInsets.Type.systemBars())
        val searchTop = (bars?.top ?: 0) + (SEARCH_TOP_PT * u).toInt()
        // Suchfeld bleibt oben stehen, die Kacheln laufen darunter durch (Apple-Newsroom-Bild)
        search?.let { content.removeView(it) }
        search = searchField(u).also {
            content.addView(it, FrameLayout.LayoutParams(searchWidth, (SEARCH_H_PT * u).toInt(), Gravity.CENTER_HORIZONTAL).apply {
                topMargin = searchTop
            })
        }
        list?.let { content.removeView(it) }
        // 5358a2d7 (iPhone 26.5, Michelle 23.10.): die A–Z-Liste ist in Hell und Dunkel gleich – weiße Schrift auf
        // abgedunkelter Tapete, nicht dem Systemmodus folgend
        list = AppLibraryList(launcher, Color.WHITE, u, ::startDrag).also {
            it.setInsets(searchTop + ((SEARCH_H_PT + SEARCH_GAP_PT / 2) * u).toInt(), bars?.bottom ?: 0)
            // Gefüllt erst in showList: Die A–Z-Liste mit einer Zeile je App kostete beim Wischen zur
            // Mediathek gut ein Drittel der Zeit im UI-Thread, sichtbar ist sie da nie (84c4b547)
            it.visibility = GONE
            content.addView(it, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        grid.setPadding(0, searchTop + ((SEARCH_H_PT + SEARCH_GAP_PT) * u).toInt(), 0, (bars?.bottom ?: 0) + margin.toInt())
        scroll.clipToPadding = false
        categories.chunked(2).forEach { pair ->
            val row = LinearLayout(launcher)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_HORIZONTAL
            pair.forEachIndexed { i, (category, apps) ->
                row.addView(tile(category, apps, u), LinearLayout.LayoutParams((TILE_PT * u).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (i == 1) leftMargin = gap
                })
            }
            if (pair.size == 1) row.addView(View(launcher), LinearLayout.LayoutParams((TILE_PT * u).toInt() + gap, 1))
            grid.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (ROW_PT * u).toInt()))
        }
    }

    private fun searchField(u: Float): View {
        val row = LinearLayout(launcher)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        // Zurück bricht nur die Suche ab und bleibt in der Mediathek wie bei iOS (Michelle 0.2.117:
        // ein Zurück schloss die Mediathek) – abfangen, bevor das System die Tastatur schließt
        val field = object : android.widget.EditText(launcher) {
            override fun onKeyPreIme(keyCode: Int, event: android.view.KeyEvent): Boolean {
                if (keyCode == android.view.KeyEvent.KEYCODE_BACK && list?.visibility == VISIBLE) {
                    if (event.action == android.view.KeyEvent.ACTION_UP) hideList()
                    return true
                }
                return super.onKeyPreIme(keyCode, event)
            }
        }
        field.hint = launcher.getString(R.string.lilaunch_library_search)
        field.setHintTextColor(androidx.core.graphics.ColorUtils.setAlphaComponent(textColor, 0x99))
        field.setTextColor(textColor)
        field.isSingleLine = true
        field.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        field.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        field.setTextSize(TypedValue.COMPLEX_UNIT_PX, SEARCH_TEXT_PT * u)
        field.gravity = Gravity.CENTER_VERTICAL
        field.compoundDrawablePadding = (6 * u).toInt()
        field.setPadding((12 * u).toInt(), 0, (12 * u).toInt(), 0)
        launcher.getDrawable(R.drawable.ic_allapps_search)?.mutate()?.let { icon ->
            val s = (SEARCH_ICON_PT * u).toInt()
            icon.setBounds(0, 0, s, s)
            icon.setTint(textColor)
            field.setCompoundDrawables(icon, null, null, null)
        }
        // Kapsel wie am iPhone (halbrunde Enden), Lupe und Hinweis in Ruhe mittig, beim Tippen links
        field.background = glassPlate(field, SEARCH_RADIUS_PT * u, capsule = true)
        val sidePad = (12 * u).toInt()
        fun centerHint() {
            val icon = field.compoundDrawables[0]
            val leer = field.text.isNullOrEmpty() && !field.hasFocus()
            val left = if (leer && field.width > 0) {
                val inhalt = (icon?.bounds?.width() ?: 0) + field.compoundDrawablePadding +
                    field.paint.measureText(field.hint?.toString().orEmpty())
                ((field.width - inhalt) / 2f).toInt().coerceAtLeast(sidePad)
            } else {
                sidePad
            }
            if (field.paddingLeft != left) field.setPadding(left, 0, sidePad, 0)
        }
        field.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> centerHint() }
        field.setOnFocusChangeListener { _, focused ->
            centerHint()
            if (focused) showList()
        }
        field.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) {
                centerHint()
                list?.filter(s?.toString().orEmpty())
            }
        })
        // Eingabetaste startet den ersten Treffer
        field.setOnEditorActionListener { _, _, _ ->
            allApps.firstOrNull { field.text.isNotBlank() && it.title.toString().startsWith(field.text.toString(), true) }
                ?.let { launcher.startActivitySafely(field, it.intent, it) }
            true
        }
        searchInput = field
        row.addView(field, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        val cancelButton = TextView(launcher)
        cancelButton.text = launcher.getString(R.string.lilaunch_library_cancel)
        cancelButton.setTextColor(Color.WHITE) // iPhone: „Abbrechen“ weiß über der Liste (5358a2d7)
        cancelButton.setTextSize(TypedValue.COMPLEX_UNIT_PX, SEARCH_TEXT_PT * u)
        cancelButton.gravity = Gravity.CENTER_VERTICAL
        cancelButton.setPadding((10 * u).toInt(), 0, 0, 0)
        cancelButton.visibility = GONE
        cancelButton.setOnClickListener { hideList() }
        cancel = cancelButton
        row.addView(cancelButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        return row
    }

    /** Liste statt Kacheln (Tipp ins Suchfeld oder Wischen nach unten). */
    private fun showList() {
        val list = list ?: return
        if (list.visibility == VISIBLE) return
        collapse()
        list.setApps(allApps)
        list.visibility = VISIBLE
        list.alpha = 0f
        list.animate().alpha(1f).setDuration(EXPAND_MS).setUpdateListener { invalidate() }.start()
        scroll.animate().alpha(0f).setDuration(EXPAND_MS).withEndAction { scroll.visibility = INVISIBLE }.start()
        cancel?.visibility = VISIBLE
        searchInput?.let { field ->
            if (!field.hasFocus()) field.requestFocus()
            field.post {
                launcher.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                    ?.showSoftInput(field, 0)
            }
        }
    }

    private fun hideList(): Boolean {
        val list = list ?: return false
        if (list.visibility != VISIBLE) return false
        searchInput?.let { field ->
            field.text?.clear()
            field.clearFocus()
            launcher.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(field.windowToken, 0)
        }
        cancel?.visibility = GONE
        scroll.visibility = VISIBLE
        scroll.animate().alpha(1f).setDuration(EXPAND_MS).start()
        list.animate().alpha(0f).setDuration(EXPAND_MS).setUpdateListener { invalidate() }
            .withEndAction { list.visibility = GONE; invalidate() }.start()
        return true
    }

    private fun plate(radius: Float) = GradientDrawable().apply {
        cornerRadius = radius
        setColor(launcher.getColor(R.color.lilaunch_folder_plate_tint))
    }

    // LiLaunch (f5290c23): Suchfeld, Kategorie-Kacheln und aufgeklappte Kategorie als Liquid Glass
    // (LiGlas.REGULAR wie das Ordnerfenster); ohne Glas oder Unschärfe die bisherige Tönung
    // Werte in GlasVariante.MEDIATHEK; dass der Grund schon unscharf ist, meldet die Mediathek als GlasGrund
    private fun glassPlate(host: View, radius: Float, capsule: Boolean = false, seitlich: Boolean = false) =
        app.lawnchair.wallpaper.LiGlasFlaeche(
            host,
            if (seitlich) app.lawnchair.wallpaper.GlasVariante.MEDIATHEK_KACHEL else app.lawnchair.wallpaper.GlasVariante.MEDIATHEK,
            if (capsule) app.lawnchair.wallpaper.GlasForm.kapsel() else app.lawnchair.wallpaper.GlasForm.ecke(radius),
        )

    private fun tile(category: Category, apps: List<AppInfo>, u: Float): View {
        val column = LinearLayout(launcher)
        column.orientation = LinearLayout.VERTICAL
        column.gravity = Gravity.CENTER_HORIZONTAL
        val tileSize = (TILE_PT * u).toInt()
        val box = FrameLayout(launcher)
        // Glanz an den senkrechten Seiten wie die iPhone-Kacheln (Michelle 22.10., ios265_mediathek)
        box.background = glassPlate(box, TILE_RADIUS_PT * u, seitlich = true)
        val icon = (ICON_PT * u).toInt()
        val pad = TILE_PAD_PT * u
        val step = (ICON_PT + ICON_GAP_PT) * u
        if (category == Category.HIDDEN) {
            // Wie iOS: leere halbtransparente Felder statt der Symbole (Richard 20.10.); Tipp fragt ab
            for (i in 0 until 4) {
                box.addView(View(launcher).apply {
                    background = plate(ICON_PT * u * 0.225f)
                    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                }, FrameLayout.LayoutParams(icon, icon).apply {
                    leftMargin = (pad + (i % 2) * step).toInt()
                    topMargin = (pad + (i / 2) * step).toInt()
                })
            }
            box.contentDescription = launcher.getString(category.title)
            box.setOnClickListener {
                AppLock.unlockHidden(launcher, apps.mapNotNull { it.targetPackage }) {
                    expand(category, apps)
                }
            }
        } else {
        // Bis 4 Apps: alle groß. Mehr: 3 groß, unten rechts 2×2 kleine – Tipp öffnet die Kategorie
        val big = if (apps.size <= 4) apps else apps.take(3)
        big.forEachIndexed { i, app ->
            val view = appIcon(app)
            box.addView(view, FrameLayout.LayoutParams(icon, icon).apply {
                leftMargin = (pad + (i % 2) * step).toInt()
                topMargin = (pad + (i / 2) * step).toInt()
            })
        }
        if (apps.size > 4) {
            val mini = (MINI_PT * u).toInt()
            val miniGap = MINI_GAP_PT * u
            val cluster = FrameLayout(launcher)
            apps.subList(3, minOf(7, apps.size)).forEachIndexed { i, app ->
                val view = ImageView(launcher)
                view.setImageDrawable(app.newIcon(launcher, 0))
                view.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                cluster.addView(view, FrameLayout.LayoutParams(mini, mini).apply {
                    leftMargin = ((i % 2) * (mini + miniGap)).toInt()
                    topMargin = ((i / 2) * (mini + miniGap)).toInt()
                })
            }
            val clusterSize = (2 * MINI_PT * u + miniGap).toInt()
            val inset = (icon - clusterSize) / 2
            cluster.contentDescription = launcher.getString(category.title)
            cluster.setOnClickListener { expand(category, apps) }
            box.addView(cluster, FrameLayout.LayoutParams(icon, icon).apply {
                leftMargin = (pad + step).toInt()
                topMargin = (pad + step).toInt()
            })
            cluster.setPadding(inset, inset, 0, 0)
        }
        }
        column.addView(box, LinearLayout.LayoutParams(tileSize, tileSize))
        val label = TextView(launcher)
        label.text = launcher.getString(category.title)
        label.setTextColor(textColor)
        label.wallpaperShadow()
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, LABEL_PT * u)
        label.gravity = Gravity.CENTER
        label.maxLines = 1
        label.ellipsize = TextUtils.TruncateAt.END
        column.addView(label, LinearLayout.LayoutParams(tileSize, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = (LABEL_GAP_PT * u).toInt()
        })
        return column
    }

    private fun appIcon(app: AppInfo): View {
        val view = ImageView(launcher)
        view.setImageDrawable(app.newIcon(launcher, 0))
        view.contentDescription = app.title
        view.tag = app
        view.setOnClickListener { launcher.startActivitySafely(it, app.intent, app) }
        view.setOnLongClickListener { startDrag(it, app) }
        return view
    }

    /**
     * ffc0c1bf (Olaf: „von überall aus, wo die apps in einer übersicht angezeigt werden … gedrückt halten … auf dem
     * homescreen ablegen“): Gedrückthalten zeigt das Menü der App wie iOS, Weiterziehen schließt Menü und Mediathek
     * und legt die App auf einer Home-Seite ab – derselbe Weg wie aus der Alle-Apps-Ansicht ([launcher].appsView als
     * Quelle). [view] trägt die App als tag und ist das, was mitwandert.
     */
    fun startDrag(view: View, app: AppInfo): Boolean {
        if (!com.android.launcher3.touch.ItemLongClickListener.canStartDrag(launcher) || launcher.workspace.isSwitchingState) return false
        val onScreen = android.graphics.Rect()
        val scale = launcher.dragLayer.getDescendantRectRelativeToSelf(view, onScreen)
        val anchor = RectF(onScreen.left.toFloat(), onScreen.top.toFloat(), onScreen.left + view.width * scale, onScreen.top + view.height * scale)
        val options = com.android.launcher3.dragndrop.DragOptions()
        options.preDragCondition = AppOptionsPopup.show(launcher, view, app, anchor,
            under = TYPE_FOLDER or TYPE_OPTIONS_POPUP_DIALOG)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        val dragController = launcher.dragController
        dragController.addDragListener(object : com.android.launcher3.dragndrop.DragController.DragListener {
            override fun onDragStart(dragObject: com.android.launcher3.DropTarget.DragObject, options: com.android.launcher3.dragndrop.DragOptions) {
                // Erst beim Weiterziehen (nach dem Menü) gibt die Mediathek den Home-Bildschirm frei, wie iOS
                view.visibility = INVISIBLE
                collapse()
                close(true)
            }

            override fun onDragEnd() {
                view.visibility = VISIBLE
                dragController.removeDragListener(this)
            }
        })
        // Die Symbole hier sind ImageViews, keine DraggableView – ohne Angabe stürzte startDrag ab (Michelle 0.2.235, NPE
        // getViewType); als Symbol gezogen wie aus Alle Apps
        launcher.workspace.beginDragShared(view, com.android.launcher3.dragndrop.DraggableView.ofType(com.android.launcher3.dragndrop.DraggableView.DRAGGABLE_ICON),
            launcher.appsView, app, com.android.launcher3.graphics.DragPreviewProvider(view), options)
        return true
    }

    /** Aufgeklappte Kategorie (ohne Apple-Beleg): Name und alle Apps im 4er-Raster auf einer Platte. */
    private fun expand(category: Category, apps: List<AppInfo>) {
        collapse()
        val u = unit
        val layer = FrameLayout(launcher)
        layer.setBackgroundColor(if (isDark) 0x66000000 else 0x33000000)
        layer.setOnClickListener { collapse() }
        val panel = LinearLayout(launcher)
        panel.orientation = LinearLayout.VERTICAL
        panel.background = glassPlate(panel, TILE_RADIUS_PT * u * 1.5f)
        panel.isClickable = true
        val pad = (MARGIN_PT * u * 0.75f).toInt()
        panel.setPadding(pad, pad, pad, pad)
        val title = TextView(launcher)
        title.text = launcher.getString(category.title)
        title.setTextColor(textColor)
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, EXPANDED_TITLE_PT * u)
        title.paint.isFakeBoldText = true
        panel.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = pad
        })
        val icon = (ICON_PT * u).toInt()
        apps.chunked(4).forEach { chunk ->
            val row = LinearLayout(launcher)
            chunk.forEach { app ->
                val cell = LinearLayout(launcher)
                cell.orientation = LinearLayout.VERTICAL
                cell.gravity = Gravity.CENTER_HORIZONTAL
                val iconView = appIcon(app)
                if (category == Category.HIDDEN) {
                    iconView.setOnLongClickListener {
                        collapse()
                        AppLock.unhide(launcher, app)
                        true
                    }
                }
                cell.addView(iconView, LinearLayout.LayoutParams(icon, icon))
                val label = TextView(launcher)
                label.text = app.title
                label.setTextColor(textColor)
                label.wallpaperShadow()
                label.setTextSize(TypedValue.COMPLEX_UNIT_PX, LABEL_PT * u * 0.92f)
                label.gravity = Gravity.CENTER
                label.maxLines = 1
                label.ellipsize = TextUtils.TruncateAt.END
                label.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
                cell.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                row.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            repeat(4 - chunk.size) { row.addView(View(launcher), LinearLayout.LayoutParams(0, 1, 1f)) }
            panel.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = (LABEL_GAP_PT * u * 3).toInt()
            })
        }
        val panelScroll = ScrollView(launcher)
        panelScroll.isVerticalScrollBarEnabled = false
        panelScroll.addView(panel)
        layer.addView(panelScroll, FrameLayout.LayoutParams(searchWidth, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        content.addView(layer, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        layer.alpha = 0f
        layer.animate().alpha(1f).setDuration(EXPAND_MS).start()
        // Wie beim offenen Ordner: Kacheln und Suchfeld treten zurück, sonst überlagern ihre
        // Beschriftungen die App-Namen (Michelle 0.2.80, A4)
        scroll.animate().alpha(0f).setDuration(EXPAND_MS).start()
        search?.animate()?.alpha(0f)?.setDuration(EXPAND_MS)?.start()
        expanded = layer
    }

    private fun collapse(): Boolean {
        val layer = expanded ?: return false
        expanded = null
        layer.animate().alpha(0f).setDuration(EXPAND_MS).withEndAction { content.removeView(layer) }.start()
        scroll.animate().alpha(1f).setDuration(EXPAND_MS).start()
        search?.animate()?.alpha(1f)?.setDuration(EXPAND_MS)?.start()
        return true
    }

    /** 0 = Home-Bildschirm, 1 = Mediathek ganz da. Verschiebt die Startseite mit, Dock blendet aus. */
    fun setProgress(value: Float) {
        progress = value.coerceIn(0f, 1f)
        val w = (width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels).toFloat()
        content.translationX = (1f - progress) * w
        launcher.workspace.setOverlayVerschub(-progress * w)
        launcher.hotseat.alpha = 1f - progress
        launcher.workspace.pageIndicator?.let { (it as View).alpha = 1f - progress }
        invalidate()
    }

    /** Läuft zur offenen oder geschlossenen Lage; geschlossen wird die Mediathek entfernt. */
    fun settle(open: Boolean, velocity: Float = 0f) {
        animator?.cancel()
        val target = if (open) 1f else 0f
        val distance = abs(target - progress)
        val anim = ValueAnimator.ofFloat(progress, target)
        anim.duration = (SETTLE_MS * distance.coerceAtLeast(0.3f)).toLong()
        anim.interpolator = PathInterpolator(0.25f, 0.1f, 0.25f, 1f)
        anim.addUpdateListener { setProgress(it.animatedValue as Float) }
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                animator = null
                if (!open) detach()
                else announceForAccessibility(launcher.getString(R.string.lilaunch_library))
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
    }

    override fun handleClose(animate: Boolean) {
        if (!mIsOpen) return
        if (animate && isAttachedToWindow) settle(false) else detach()
    }

    override fun onBackInvoked() {
        if (!collapse() && !hideList()) super.onBackInvoked()
    }

    override fun isOfType(type: Int) = type and TYPE_OPTIONS_POPUP_DIALOG != 0

    // Wischen nach rechts schließt die Mediathek wieder (wie Blättern zurück zur letzten Seite)
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private val touchSlop = ViewConfiguration.get(launcher).scaledTouchSlop
    private var velocityTracker: android.view.VelocityTracker? = null

    override fun onControllerInterceptTouchEvent(ev: MotionEvent): Boolean = false

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (expanded != null) return false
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
                val dx = ev.x - downX
                val dy = ev.y - downY
                if (list?.visibility != VISIBLE && dy > touchSlop * 2 && dy > abs(dx) * 1.5f &&
                    !scroll.canScrollVertically(-1)
                ) {
                    showList()
                    return false
                }
                if (dx > touchSlop && dx > abs(ev.y - downY) * 1.5f) {
                    dragging = true
                    downX = ev.x - (1f - progress) * width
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
            MotionEvent.ACTION_MOVE -> setProgress(1f - (ev.x - downX) / width)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val vt = velocityTracker
                vt?.computeCurrentVelocity(1000)
                val vx = vt?.xVelocity ?: 0f
                dragging = false
                val flingPx = FLING_DP * resources.displayMetrics.density
                settle(if (abs(vx) > flingPx) vx < 0 else progress > 0.5f)
                velocityTracker?.recycle()
                velocityTracker = null
            }
        }
        return true
    }

    override fun dispatchDraw(canvas: Canvas) {
        // Hintergrund: unscharfe Fassung (wie Ordner/Dock) mit Tönung, sonst abgedunkelt
        val alpha = (progress * 255).toInt()
        val bitmap = backdrop
        if (bitmap != null) {
            val scale = LiWallpaper.wallpaperScale()
            val w = width.toFloat()
            val h = height.toFloat()
            src.set(0, 0, bitmap.width, bitmap.height)
            dst.set((w - w * scale) / 2f, (h - h * scale) / 2f, (w + w * scale) / 2f, (h + h * scale) / 2f)
            backdropPaint.alpha = alpha
            canvas.drawBitmap(bitmap, src, dst, backdropPaint)
            // Am iPhone keine Blattfläche und keine Abdunklung über der Tapete (Michelle 21.10.)
            dimPaint.color = Color.TRANSPARENT
        } else {
            dimPaint.color = if (isDark) FALLBACK_DARK else FALLBACK_LIGHT
            dimPaint.alpha = (Color.alpha(dimPaint.color) * progress).toInt()
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)
        // A–Z-Liste: Tapete abgedunkelt wie am iPhone (Hell ≈ 135/97/101, Dunkel ≈ 80/62/62 im Mittel, 5358a2d7)
        list?.takeIf { it.visibility == VISIBLE && it.alpha > 0f }?.let { l ->
            listDimPaint.color = if (isDark) LIST_DIM_DARK else LIST_DIM_LIGHT
            listDimPaint.alpha = (Color.alpha(listDimPaint.color) * l.alpha * progress).toInt()
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), listDimPaint)
        }
        super.dispatchDraw(canvas)
    }

    private companion object {
        const val MARGIN_PT = 27.3f
        const val TILE_PT = 158f
        const val TILE_RADIUS_PT = 21f
        const val GAP_PT = 23.6f
        const val ROW_PT = 196f
        const val ICON_PT = 60f
        const val TILE_PAD_PT = 12f
        const val ICON_GAP_PT = 14f
        const val MINI_PT = 23f
        const val MINI_GAP_PT = 7f
        const val SEARCH_H_PT = 46.7f
        const val SEARCH_RADIUS_PT = 12f
        const val SEARCH_TEXT_PT = 17f
        const val SEARCH_ICON_PT = 22f
        const val SEARCH_TOP_PT = 23f // Richard ≈ 23 (unsicher), Michelle 0.2.80: 8 zu knapp
        const val SEARCH_GAP_PT = 32f // Handbuch-Abbildung ≈ 32 (Richard/Michelle 582a1950, vorher 23)
        const val LABEL_PT = 12f
        const val LABEL_GAP_PT = 6f
        const val EXPANDED_TITLE_PT = 22f
        const val EXPAND_MS = 200L
        const val SETTLE_MS = 350L
        const val FLING_DP = 500f
        const val FALLBACK_LIGHT = 0x73000000
        const val LIST_DIM_LIGHT = 0x40000000
        const val LIST_DIM_DARK = 0x80000000.toInt()
        const val FALLBACK_DARK = -0x67000000 // 0x99000000
    }
}
