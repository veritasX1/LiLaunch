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
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.text.format.DateFormat
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.IntentCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withTranslation
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.palette.graphics.Palette
import app.lawnchair.LawnchairLauncher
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

    // „Home-Bildschirm anpassen“ (iPhone-Handbuch iOS 18): Farbe, eigenes Foto, „Weichzeichnen“
    private lateinit var image: ImageView
    private lateinit var homeIcons: ImageView
    private lateinit var stage: FrameLayout
    private lateinit var clock: View
    private lateinit var cancel: TextView
    private lateinit var add: TextView
    private lateinit var editor: View
    private lateinit var soften: TextView
    private val choices = HashMap<LiWallpaper.HomeStyle, View>()
    private var editing = false

    // Glas-Quelle der Knöpfe (867bf1a7): die Bühne so, wie sie auf dem Bildschirm liegt, in halber
    // Auflösung mit σ 1 dp wie die Glas-Fassung der Tapete; neu nur, wenn sich Bild, Ausschnitt oder Bühne ändern
    private var glasQuelle: Bitmap? = null
    private var glasQuelleSchluessel: List<Any?>? = null
    private val crop = Ausschnitt()

    // Fotostile (e80967a6): nach links/rechts wischen wie iOS; Farbe für Duoton/Farbwaschung aus dem Bild
    private var fotoStil = FotoStil.NATUERLICH
    private var stilFarbe = Color.GRAY
    private val stilVorschau = HashMap<FotoStil, Bitmap>()
    private lateinit var stilName: TextView

    /** Zoom und Verschiebung des Bilds; [anpassbar] nur, solange das Sperrbild (bzw. das Paar) zu sehen ist. */
    private inner class Ausschnitt {
        var userScale = 1f
        var panX = 0f
        var panY = 0f
        val anpassbar get() = !editing || style == LiWallpaper.HomeStyle.PAIR

        /** Matrix für ein Bild [dw]×[dh] in einer Fläche [vw]×[vh]; verschiebt nie über den Rand hinaus. */
        fun matrix(dw: Float, dh: Float, vw: Float, vh: Float, out: android.graphics.Matrix) {
            val s = maxOf(vw / dw, vh / dh) * (if (anpassbar) userScale else 1f)
            val maxX = (dw * s - vw) / 2f
            val maxY = (dh * s - vh) / 2f
            if (anpassbar) {
                panX = panX.coerceIn(-maxX, maxX)
                panY = panY.coerceIn(-maxY, maxY)
            }
            out.setScale(s, s)
            out.postTranslate((vw - dw * s) / 2f + (if (anpassbar) panX else 0f), (vh - dh * s) / 2f + (if (anpassbar) panY else 0f))
        }

        /** Sichtbarer Ausschnitt als Anteile des Bilds (für LiWallpaper), null = mittig wie bisher. */
        fun anteile(dw: Float, dh: Float, vw: Float, vh: Float): android.graphics.RectF? {
            if (userScale == 1f && panX == 0f && panY == 0f) return null
            val m = android.graphics.Matrix()
            matrix(dw, dh, vw, vh, m)
            val inv = android.graphics.Matrix()
            if (!m.invert(inv)) return null
            val r = android.graphics.RectF(0f, 0f, vw, vh)
            inv.mapRect(r)
            return android.graphics.RectF(r.left / dw, r.top / dh, r.right / dw, r.bottom / dh)
        }
    }

    /** ImageView, die ihr Bild nach [crop] zeichnet (Farbflächen füllen einfach die Fläche). */
    private inner class CropImageView(context: android.content.Context) : ImageView(context) {
        private val m = android.graphics.Matrix()

        init {
            scaleType = ScaleType.MATRIX
        }

        override fun onDraw(canvas: Canvas) {
            val d = drawable
            if (d != null && d.intrinsicWidth > 0 && d.intrinsicHeight > 0 && width > 0 && height > 0) {
                crop.matrix(d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat(), width.toFloat(), height.toFloat(), m)
                imageMatrix = m
            } else if (d != null) {
                d.setBounds(0, 0, width, height)
            }
            super.onDraw(canvas)
        }
    }
    private var style = LiWallpaper.HomeStyle.PAIR
    private var softened = false
    private var homeColor = Color.DKGRAY
    private var homeUri: Uri? = null
    private var homePreview: Bitmap? = null
    private val softPreviews = HashMap<Bitmap, Bitmap>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        uri = imageUri(intent)
        if (uri == null && intent?.action == ACTION_PICK) {
            // „Hintergründe“ im Menü und Hinweis bei fremdem Bild (9e35469c): erst der Fotoauswähler
            // des Systems (keine Berechtigung), dann diese Vorschau – nicht die Auswahl des Systems,
            // die das Bild an LiLaunch vorbei setzt (dann kein Glas)
            if (savedInstanceState == null) {
                @Suppress("DEPRECATION")
                startActivityForResult(Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"), REQUEST_PICK)
            }
            return
        }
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

        // Die Bühne ist der Grund der Glasknöpfe (867bf1a7, 7c528076)
        val root = object : FrameLayout(this), GlasGrund {
            override fun glasQuelle(): Bitmap? = this@SetWallpaperActivity.glasQuelle
        }.apply { setBackgroundColor(Color.BLACK) }
        // Mittig auf Bildschirmgröße zugeschnitten – genau so setzt LiWallpaper.set das Bild
        // „Bewegen und skalieren“ wie iOS (6b77851c): zwei Finger zoomen und verschieben – ein Finger wechselt
        // den Fotostil (e80967a6, iPhone-Handbuch iOS 27: „mit zwei Fingern ziehen“, „nach links oder rechts streichen“)
        image = CropImageView(this)
        // Bühne mit Bild und Symbolen: im Editor verkleinert, damit die Wahl darunter frei liegt
        stage = FrameLayout(this).apply {
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(STAGE_CORNER_DP).toFloat())
                }
            }
        }
        root.addView(stage, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val zoom = android.view.ScaleGestureDetector(this, object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
                crop.userScale = (crop.userScale * detector.scaleFactor).coerceIn(1f, MAX_ZOOM)
                image.invalidate()
                return true
            }
        })
        val pan = android.view.GestureDetector(this, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onScroll(e1: android.view.MotionEvent?, e2: android.view.MotionEvent, dx: Float, dy: Float): Boolean {
                if (e2.pointerCount < 2) return false
                crop.panX -= dx
                crop.panY -= dy
                image.invalidate()
                return true
            }
        })
        var wischX = 0f
        var wischY = 0f
        var mehrfinger = false
        stage.setOnTouchListener { _, event ->
            if (!crop.anpassbar) return@setOnTouchListener false
            zoom.onTouchEvent(event)
            pan.onTouchEvent(event)
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> { wischX = event.x; wischY = event.y; mehrfinger = false }
                android.view.MotionEvent.ACTION_POINTER_DOWN -> mehrfinger = true
                android.view.MotionEvent.ACTION_UP -> {
                    val dx = event.x - wischX
                    if (!editing && !mehrfinger && kotlin.math.abs(dx) > dp(STYLE_SWIPE_DP) && kotlin.math.abs(dx) > 1.5f * kotlin.math.abs(event.y - wischY)) {
                        stilWechseln(if (dx < 0) 1 else -1)
                    }
                }
            }
            true
        }
        stage.addView(image, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // Home-Bildschirm-Vorschau mit den echten Symbolen und dem Dock (Michelle 0.2.53)
        homeIcons = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_XY
            visibility = View.GONE
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        stage.addView(homeIcons, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // Sperrbildschirm-Vorschau: Datum über der großen Uhrzeit, mittig (iOS 18)
        val now = Date()
        clock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(label(DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), now), DATE_SP, 600))
            addView(label(DateFormat.getTimeFormat(this@SetWallpaperActivity).format(now), TIME_SP, 700).apply {
                includeFontPadding = false
            })
        }
        root.addView(clock, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))

        cancel = pill(R.string.lilaunch_wallpaper_set_cancel, bold = false) { if (editing) showEditor(false) else finish() }
        add = pill(R.string.lilaunch_wallpaper_set_add, bold = true) { if (editing) apply() else askHowToSet() }
        val side = dp(16f)
        root.addView(cancel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply { leftMargin = side })
        root.addView(add, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply { rightMargin = side })
        root.viewTreeObserver.addOnPreDrawListener {
            glasQuelleAktualisieren(root)
            true
        }
        stilName = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, STYLE_SP)
            typeface = Typeface.create(Typeface.DEFAULT, 600, false)
            gravity = Gravity.CENTER
            setShadowLayer(dp(4f).toFloat(), 0f, 0f, 0x66000000)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        root.addView(stilName, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        stilAnzeigen()
        editor = buildEditor()
        root.addView(editor, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        root.setOnApplyWindowInsetsListener { _, insets ->
            // Ausgeblendete Statusleiste: oben nur Kamera-Aussparung beachten
            val top = WindowInsetsCompat.toWindowInsetsCompat(insets).getInsets(WindowInsetsCompat.Type.displayCutout()).top + dp(8f)
            listOf(cancel, add).forEach { (it.layoutParams as FrameLayout.LayoutParams).topMargin = top; it.requestLayout() }
            // Uhr unter den Kapseln, auch bei großer Schrift (Michelle 0.2.57, S4)
            add.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            (clock.layoutParams as FrameLayout.LayoutParams).topMargin =
                top + maxOf(add.measuredHeight, cancel.measuredHeight) + dp(CLOCK_GAP_DP)
            clock.requestLayout()
            // Bei Gestensteuerung ist navigationBars 0, die Zone steckt in mandatorySystemGestures
            val compat = WindowInsetsCompat.toWindowInsetsCompat(insets)
            val bottom = maxOf(
                compat.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom,
                compat.getInsets(WindowInsetsCompat.Type.mandatorySystemGestures()).bottom,
            )
            (editor.layoutParams as FrameLayout.LayoutParams).bottomMargin = bottom + dp(EDITOR_BOTTOM_DP)
            editor.requestLayout()
            (stilName.layoutParams as FrameLayout.LayoutParams).bottomMargin = bottom + dp(EDITOR_BOTTOM_DP)
            stilName.requestLayout()
            insets
        }
        setContentView(root)

        val target = uri!!
        val metrics = resources.displayMetrics
        worker.execute {
            val bitmap = decodePreview(target, metrics.widthPixels, metrics.heightPixels)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (bitmap == null) {
                    showFailure(R.string.lilaunch_wallpaper_open_failed)
                } else {
                    preview = bitmap
                    image.setImageBitmap(bitmap)
                    // Farbe aus dem Bild, wie iOS sie für „Farbe“ vorschlägt
                    val palette = Palette.from(bitmap).generate()
                    homeColor = palette.getMutedColor(palette.getDominantColor(Color.DKGRAY))
                    stilFarbe = palette.getVibrantColor(palette.getDominantColor(Color.GRAY))
                    (choices[LiWallpaper.HomeStyle.COLOR]?.background as? GradientDrawable)?.setColor(homeColor)
                    (choices[LiWallpaper.HomeStyle.PAIR] as? ImageView)?.setImageBitmap(bitmap)
                }
            }
        }
    }

    private fun askHowToSet() {
        if (busy || preview == null) return
        // Popover am Knopf „Hinzufügen“ wie iOS 26/27 (b3a754d4)
        CupertinoActionSheet(this).show(
            null,
            listOf(
                CupertinoAlert.Action(getText(R.string.lilaunch_wallpaper_set_pair)) {
                    style = LiWallpaper.HomeStyle.PAIR
                    softened = false
                    apply()
                },
                CupertinoAlert.Action(getText(R.string.lilaunch_wallpaper_set_customize)) { showEditor(true) },
            ),
            anchor = add,
        )
    }

    /** Wechselt zwischen Sperrbildschirm-Vorschau und „Home-Bildschirm anpassen“. */
    private fun showEditor(show: Boolean) {
        editing = show
        if (show && homeIcons.drawable == null) captureHome()?.let(homeIcons::setImageBitmap)
        homeIcons.visibility = if (show) View.VISIBLE else View.GONE
        // Verkleinerte Vorschau oben, Wahl darunter auf freier Fläche (Michelle 0.2.54)
        stage.pivotX = stage.width / 2f
        stage.pivotY = 0f
        stage.clipToOutline = show
        stage.animate().scaleX(if (show) STAGE_SCALE else 1f).scaleY(if (show) STAGE_SCALE else 1f)
            .translationY(if (show) (add.bottom + dp(STAGE_GAP_DP)).toFloat() else 0f)
            .setDuration(STAGE_MS).start()
        clock.visibility = if (show) View.GONE else View.VISIBLE
        stilName.visibility = if (show) View.GONE else View.VISIBLE
        editor.visibility = if (show) View.VISIBLE else View.GONE
        add.setText(if (show) R.string.lilaunch_jiggle_done else R.string.lilaunch_wallpaper_set_add)
        updateHomePreview()
    }

    /**
     * Bild der ersten sichtbaren Seite und des Docks, so wie sie gerade auf dem Bildschirm liegen
     * (gleicher Prozess wie der Launcher). Das Dock bekommt die helle Ersatzplatte, weil die
     * unscharfe Fassung noch zum alten Hintergrund gehört.
     */
    private fun captureHome(): Bitmap? {
        val launcher = LawnchairLauncher.instance ?: return null
        val dragLayer = launcher.dragLayer
        if (dragLayer.width == 0 || dragLayer.height == 0) return null
        val bitmap = Bitmap.createBitmap(dragLayer.width, dragLayer.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val root = IntArray(2).also(dragLayer::getLocationInWindow)
        val at = IntArray(2)
        val workspace = launcher.workspace
        val page = workspace.getScreenWithId(workspace.getScreenIdForPageIndex(workspace.defaultPage))
        if (page != null) {
            workspace.getLocationInWindow(at)
            canvas.withTranslation(
                (at[0] - root[0] + workspace.paddingLeft).toFloat(),
                (at[1] - root[1] + page.top).toFloat(),
            ) { page.shortcutsAndWidgets?.draw(this) }
        }
        // Dock: jedes Symbol mit seiner echten Bildschirmlage (das Dock ist mehrseitig und
        // verschoben – die Lage des Containers allein stimmte nicht, Michelle 0.2.55)
        val icons = launcher.hotseat.shortcutsAndWidgets
        if (icons != null && icons.childCount > 0) {
            val placed = ArrayList<Pair<View, android.graphics.Rect>>()
            for (i in 0 until icons.childCount) {
                val child = icons.getChildAt(i)
                val rect = android.graphics.Rect(0, 0, child.width, child.height)
                dragLayer.getDescendantRectRelativeToSelf(child, rect)
                placed += child to rect
            }
            // Dieselbe Fläche wie das echte Dock: volle Breite, egal welche Stellen belegt sind
            val hotseat = launcher.hotseat
            val dock = android.graphics.Rect()
            val corner = hotseat.getLiLaunchDockBounds(dock)
            if (!dock.isEmpty) {
                // getDescendantRectRelativeToSelf nimmt immer die ganze View – die Dockfläche liegt
                // aber mit Abstand darin (Michelle 0.2.57: Platte bündig am Rand). Ecken einzeln umrechnen.
                val points = floatArrayOf(dock.left.toFloat(), dock.top.toFloat(), dock.right.toFloat(), dock.bottom.toFloat())
                dragLayer.getDescendantCoordRelativeToSelf(hotseat, points)
                dock.set(points[0].toInt(), points[1].toInt(), points[2].toInt(), points[3].toInt())
                val plate = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ColorUtils.setAlphaComponent(getColor(R.color.lilaunch_dock_material), DOCK_ALPHA)
                }
                canvas.drawRoundRect(RectF(dock), corner, corner, plate)
            }
            for ((child, rect) in placed) {
                canvas.withTranslation(rect.left.toFloat(), rect.top.toFloat()) { child.draw(this) }
            }
        }
        return bitmap
    }

    private fun buildEditor(): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            visibility = View.GONE
        }
        soften = pill(R.string.lilaunch_wallpaper_home_soften, bold = false) {
            softened = !softened
            updateHomePreview()
        }
        column.addView(soften, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val size = dp(CHOICE_DP)
        fun circle(target: LiWallpaper.HomeStyle, description: Int, view: View) {
            view.contentDescription = getText(description)
            view.clipToOutline = true
            view.setOnClickListener {
                if (target == LiWallpaper.HomeStyle.PHOTO) pickHomePhoto() else {
                    style = target
                    updateHomePreview()
                }
            }
            choices[target] = view
            row.addView(view, LinearLayout.LayoutParams(size, size).apply {
                leftMargin = dp(CHOICE_GAP_DP) / 2
                rightMargin = dp(CHOICE_GAP_DP) / 2
            })
        }
        circle(LiWallpaper.HomeStyle.PAIR, R.string.lilaunch_wallpaper_home_pair, ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.DKGRAY) }
        })
        circle(LiWallpaper.HomeStyle.COLOR, R.string.lilaunch_wallpaper_home_color, View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(homeColor) }
        })
        circle(LiWallpaper.HomeStyle.PHOTO, R.string.lilaunch_wallpaper_home_photo, ImageView(this).apply {
            setImageResource(R.drawable.lilaunch_ic_photo)
            scaleType = ImageView.ScaleType.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(MATERIAL) }
        })
        column.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(EDITOR_GAP_DP)
        })
        return column
    }

    @Deprecated("Activity-API für die Fotoauswahl")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_PICK) {
            // Die Leseberechtigung gilt für die App, also auch für die Vorschau als neue Activity
            data?.data?.let {
                startActivity(Intent(Intent.ACTION_ATTACH_DATA, it, this, SetWallpaperActivity::class.java)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
            return
        }
        if (requestCode != REQUEST_HOME_PHOTO || resultCode != RESULT_OK) return
        val picked = data?.data ?: return
        val metrics = resources.displayMetrics
        worker.execute {
            val bitmap = decodePreview(picked, metrics.widthPixels, metrics.heightPixels)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (bitmap == null) {
                    showFailure(R.string.lilaunch_wallpaper_open_failed)
                } else {
                    homeUri = picked
                    homePreview = bitmap
                    (choices[LiWallpaper.HomeStyle.PHOTO] as? ImageView)?.apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageBitmap(bitmap)
                    }
                    style = LiWallpaper.HomeStyle.PHOTO
                    updateHomePreview()
                }
            }
        }
    }

    private fun pickHomePhoto() {
        if (homePreview != null && style != LiWallpaper.HomeStyle.PHOTO) {
            style = LiWallpaper.HomeStyle.PHOTO
            updateHomePreview()
            return
        }
        @Suppress("DEPRECATION")
        startActivityForResult(Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"), REQUEST_HOME_PHOTO)
    }

    /** Zeigt das Bild, das der Home-Bildschirm bekäme; im Sperrbildschirm-Modus das Original. */
    private fun updateHomePreview() {
        val base = gestaltet() ?: return
        choices.forEach { (key, view) ->
            view.isSelected = editing && key == style
            view.foreground = if (editing && key == style) {
                GradientDrawable().apply { shape = GradientDrawable.OVAL; setStroke(dp(RING_DP), Color.WHITE) }
            } else {
                null
            }
        }
        val color = style == LiWallpaper.HomeStyle.COLOR
        soften.alpha = if (color) DISABLED_ALPHA else 1f
        soften.isEnabled = !color
        soften.isSelected = softened
        soften.setTypeface(Typeface.create("sans-serif", if (softened && !color) Typeface.BOLD else Typeface.NORMAL))
        soften.contentDescription = getString(R.string.lilaunch_wallpaper_home_soften)
        soften.stateDescription = getString(if (softened) R.string.lilaunch_state_on else R.string.lilaunch_state_off)
        if (!editing) {
            image.setImageBitmap(base)
            return
        }
        val photo = when (style) {
            LiWallpaper.HomeStyle.PAIR -> base
            LiWallpaper.HomeStyle.PHOTO -> homePreview ?: base
            LiWallpaper.HomeStyle.COLOR -> {
                image.setImageDrawable(ColorDrawable(homeColor))
                return
            }
        }
        if (!softened) {
            image.setImageBitmap(photo)
            return
        }
        softPreviews[photo]?.let { image.setImageBitmap(it); return }
        val density = resources.displayMetrics.density
        worker.execute {
            val soft = LiWallpaper.softenedPreview(photo, density)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                softPreviews[photo] = soft
                updateHomePreview()
            }
        }
    }

    /** Das gewählte Bild im aktuellen Fotostil (Vorschaugröße, je Stil einmal berechnet). */
    private fun gestaltet(): Bitmap? {
        val base = preview ?: return null
        return stilVorschau.getOrPut(fotoStil) { fotoStil.anwenden(base, stilFarbe) }
    }

    /** Nächster bzw. vorheriger Fotostil, ringsum wie bei iOS nicht – am Ende bleibt es stehen. */
    private fun stilWechseln(schritt: Int) {
        if (preview == null) return
        val neu = FotoStil.entries.getOrNull(fotoStil.ordinal + schritt) ?: return
        fotoStil = neu
        image.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        (choices[LiWallpaper.HomeStyle.PAIR] as? ImageView)?.setImageBitmap(gestaltet())
        stilAnzeigen()
        updateHomePreview()
    }

    /** Name des Stils und Punkte darunter (● für den gewählten), wie die Stil-Leiste am iPhone. */
    private fun stilAnzeigen() {
        val punkte = FotoStil.entries.joinToString(" ") { if (it == fotoStil) "●" else "○" }
        stilName.text = "${getString(fotoStil.titel)}\n$punkte"
        stilName.contentDescription = getString(R.string.lilaunch_wallpaper_style_a11y, getString(fotoStil.titel))
    }

    private fun apply() {
        val target = uri ?: return
        if (busy) return
        busy = true
        val appContext = applicationContext
        // Ausschnitt in Anteilen des Vorschaubilds (gleiches Seitenverhältnis wie das Original)
        val base = preview
        val anteile = if (base != null && image.width > 0) {
            crop.anteile(base.width.toFloat(), base.height.toFloat(), image.width.toFloat(), image.height.toFloat())
        } else {
            null
        }
        val stil = fotoStil
        val farbe = stilFarbe
        val gestalten: (Bitmap) -> Bitmap = { stil.anwenden(it, farbe) }
        worker.execute {
            val ok = if (editing) {
                LiWallpaper.setCustom(appContext, target, style, homeColor, homeUri, softened, anteile, gestalten)
            } else {
                LiWallpaper.set(appContext, target, anteile, gestalten)
            }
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

    /** Vorschau nur in Bildschirmgröße dekodieren; Software-Bitmap, damit Palette sie lesen kann. */
    private fun decodePreview(target: Uri, width: Int, height: Int): Bitmap? = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, target)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = maxOf(width.toFloat() / info.size.width, height.toFloat() / info.size.height)
            if (scale < 1f) decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
        }
    } catch (e: Exception) {
        Log.w(TAG, "Bild nicht lesbar", e)
        null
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

    /** Zeichnet die Bühne neu in [glasQuelle], wenn sich etwas geändert hat, und lässt die Knöpfe neu zeichnen. */
    private fun glasQuelleAktualisieren(root: View) {
        val w = root.width
        val h = root.height
        if (w <= 0 || h <= 0 || !::stage.isInitialized) return
        val schluessel = listOf(
            w, h, image.drawable, homeIcons.drawable, homeIcons.visibility, crop.userScale, crop.panX, crop.panY,
            editing, stage.scaleX, stage.scaleY, stage.translationX, stage.translationY,
        )
        if (schluessel == glasQuelleSchluessel) return
        glasQuelleSchluessel = schluessel
        val klein = Bitmap.createBitmap(maxOf(1, w / GLAS_QUELLE_SCALE), maxOf(1, h / GLAS_QUELLE_SCALE), Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(klein)
            canvas.drawColor(Color.BLACK)
            canvas.scale(1f / GLAS_QUELLE_SCALE, 1f / GLAS_QUELLE_SCALE)
            canvas.translate(stage.left.toFloat(), stage.top.toFloat())
            canvas.concat(stage.matrix)
            stage.draw(canvas)
        } catch (e: IllegalArgumentException) {
            // Hardware-Bitmap in der Bühne: dann ohne eigene Quelle (wie bisher die Tapete)
            Log.w(TAG, "Glas-Quelle der Vorschau nicht zeichenbar", e)
            klein.recycle()
            glasQuelle = null
            return
        }
        glasQuelle = LiWallpaper.blurSmall(klein, resources.displayMetrics.density, GLAS_QUELLE_SIGMA_DP, GLAS_QUELLE_SCALE)
        cancel.background?.invalidateSelf()
        add.background?.invalidateSelf()
    }

    private fun pill(label: Int, bold: Boolean, onClick: (View) -> Unit) = TextView(this).apply {
        setText(label)
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        minHeight = dp(44f)
        setPadding(dp(16f), 0, dp(16f), 0)
        // Glas-Kapsel wie die Knöpfe im iOS-27-Hintergrund-Editor (6b77851c), dieselbe Variante wie im
        // Wackelmodus; Grund ist die Bühne (GlasGrund der Wurzel)
        background = LiGlasFlaeche(this, GlasVariante.KNOPF, GlasForm.kapsel())
        setOnClickListener(onClick)
    }

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

    companion object {
        /** Erst ein Foto wählen, dann die Vorschau ([pickIntent]). */
        const val ACTION_PICK = "io.github.veritasx1.lilaunch.action.PICK_WALLPAPER"

        @JvmStatic
        fun pickIntent(context: android.content.Context): Intent =
            Intent(ACTION_PICK).setClass(context, SetWallpaperActivity::class.java)

        private const val TAG = "LiLaunchSetWallpaper"
        // Wie die Glas-Fassungen der Tapete (LiWallpaper.glassFrom): halbe Auflösung, σ 1 dp
        private const val GLAS_QUELLE_SCALE = 2
        private const val GLAS_QUELLE_SIGMA_DP = 1f
        private const val DATE_SP = 20f
        private const val TIME_SP = 92f
        private const val CLOCK_GAP_DP = 16f
        private const val CHOICE_DP = 52f
        private const val CHOICE_GAP_DP = 20f
        private const val RING_DP = 3f
        private const val EDITOR_GAP_DP = 20f
        private const val EDITOR_BOTTOM_DP = 28f
        private const val DISABLED_ALPHA = 0.4f
        private const val REQUEST_HOME_PHOTO = 41
        private const val REQUEST_PICK = 42
        private const val STAGE_SCALE = 0.62f
        private const val MAX_ZOOM = 5f
        private const val STYLE_SWIPE_DP = 60f
        private const val STYLE_SP = 15f
        private const val STAGE_CORNER_DP = 40f
        private const val STAGE_GAP_DP = 12f
        private const val STAGE_MS = 250L
        private const val DOCK_ALPHA = 0x8C
        private val MATERIAL = ColorUtils.setAlphaComponent(Color.rgb(0x3A, 0x3A, 0x3C), 0xB3)

        private fun imageUri(intent: Intent?): Uri? {
            intent ?: return null
            return when (intent.action) {
                Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                Intent.ACTION_ATTACH_DATA, WallpaperManager.ACTION_CROP_AND_SET_WALLPAPER -> intent.data
                else -> null
            } ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        }
    }
}
