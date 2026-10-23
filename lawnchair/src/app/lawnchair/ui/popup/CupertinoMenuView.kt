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

package app.lawnchair.ui.popup

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.drawToBitmap
import app.lawnchair.wallpaper.GlasForm
import app.lawnchair.wallpaper.GlasVariante
import app.lawnchair.wallpaper.LiGlasFlaeche
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.Launcher
import com.android.launcher3.R
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.util.Executors
import com.android.launcher3.views.BaseDragLayer
import com.android.launcher3.views.OptionsPopupView

/**
 * LiLaunch: Langdruck-Menü wie die Home-Bildschirm-Schnellaktionen im Kit 27 (2607:26472, Karte
 * 4f88a970, Maße von Michelle 21.10.; vorher iOS 18, 15101fb6): 250 breit, Glas Regular/Medium mit
 * Ecke 30, oben 10 und unten 8 Innenabstand, Zeilen 42 hoch ohne Trennlinien, Symbol 20 breit ab
 * x 26, Text ab x 60, Regular 17/22 in #1A1A1A, destruktiv #FF383C. Gruppen trennt eine dünne Linie
 * wie im Kontextmenü des Kits (125:58302). Kein Pfeil, der Bildschirm dahinter abgedunkelt.
 * Zerstörende Einträge stehen am Ende und rot. Öffnet das Menü über dem Symbol, dreht sich die
 * Reihenfolge um, damit der häufigste Eintrag dem Finger am nächsten bleibt. Mit [Backdrop] wird
 * der Startbildschirm dahinter unscharf (derselbe günstige Weg wie beim offenen Ordner), das
 * angehobene Symbol bleibt scharf darüber.
 */
class CupertinoMenuView(context: Context) : AbstractFloatingView(context, null) {

    /** Unschärfe hinter dem Menü, z. B. die vorab unscharfe Fassung des Hintergrundbilds. */
    interface Backdrop {
        /** false = keine Unschärfe möglich, dann bleibt es bei der Abdunklung. */
        fun prepare(): Boolean
        fun setProgress(progress: Float)
    }

    /**
     * Ein Eintrag. Einträge mit anderer [group] trennt eine breite Fuge (HIG: höchstens etwa drei
     * Gruppen). [loadIcon] lädt ein Symbol im Hintergrund nach (z. B. Kürzel einer App).
     * [handsOverBackdrop]: Die Unschärfe bleibt beim Schließen stehen, [onClick] übernimmt sie
     * sofort (z. B. ein Ordner, der sich öffnet).
     */
    class Item(
        val label: CharSequence,
        val icon: Drawable?,
        val destructive: Boolean = false,
        val group: Int = 0,
        val loadIcon: (() -> Drawable?)? = null,
        val handsOverBackdrop: Boolean = false,
        val onClick: () -> Unit,
    )

    // LiMaterial REGULAR wie iOS-Kontextmenüs: durchscheinend über der Unschärfe (4f88a970)
    private val card = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        // iPhone (iOS 26.5, Michelle 21.10.; Olaf: „mach wie am iphone“): fast deckend hell, die Streifen
        // darunter nur als weicher Verlauf – σ-50-Fassung (ohne Glas: Frost 16 ließ die 38-pt-Streifen als
        // Bänder durch, Michelle 0.2.170) mit ≈ 85 % Tönung statt der schwachen Füllung
        background = LiGlasFlaeche(this, GlasVariante.MENUE, GlasForm.ecke(dp(CORNER_DP)))
        clipToOutline = true
        setPadding(0, dp(CARD_TOP_DP).toInt(), 0, dp(CARD_BOTTOM_DP).toInt())
        // Kit-Schatten (y 8, Blur 48, #000 25 % / 45 %) zeichnet seit glas-schatten die Menü-View selbst
        // (dispatchDraw) statt Materials elevation – die Menü-View ist bildschirmgroß, Platz ist genug
    }

    // Kit-Schatten der Stufe GROSS um die Karte (glas-schatten-notiz.md, Schritt 1)
    private val shadowPainter = app.lawnchair.wallpaper.BackdropPainter()
    private val shadowPath = android.graphics.Path()
    private val shadowRect = RectF()

    init {
        orientation = LinearLayout.VERTICAL
        setWillNotDraw(false)
    }

    private var backdrop: Backdrop? = null
    private var backdropAnimator: ValueAnimator? = null
    private var backdropProgress = 0f
    private var keepBackdrop = false
    private var lifted: Bitmap? = null
    private var liftedView: View? = null
    private val liftedRect = RectF()
    private val liftedClip = RectF()
    private var liftedScale = 1f
    /** Inhalt eines angehobenen Widgets ohne Hintergrund (5358a2d7): Der Hintergrund kommt live mit Glas dazu. */
    private var liftedContent: Bitmap? = null

    /**
     * Legt das Menü unter (oder, ohne Platz, über) [anchor] in DragLayer-Koordinaten. [lifted] wird
     * – auf [anchor] beschnitten – scharf über Unschärfe und Abdunklung gezeichnet.
     */
    fun show(
        dragLayer: BaseDragLayer<*>,
        anchor: RectF,
        items: List<Item>,
        lifted: View? = null,
        backdrop: Backdrop? = null,
        dim: Boolean = true,
    ) {
        liftedView = lifted
        if (lifted != null && lifted.width > 0 && lifted.height > 0) {
            this.lifted = lifted.drawToBitmap()
            val onScreen = Rect()
            val scale = dragLayer.getDescendantRectRelativeToSelf(lifted, onScreen)
            liftedScale = scale
            if (lifted is android.appwidget.AppWidgetHostView) {
                // Die Kinder eines (für das Ziehen) versteckten Widgets zeichnen live nichts – Ring und Zeiger der Uhr
                // fehlten (Michelle 0.2.240). In Software gezeichnet sind sie da, nur das Glas nicht: also beides getrennt
                liftedContent = Bitmap.createBitmap(lifted.width, lifted.height, Bitmap.Config.ARGB_8888).also { bmp ->
                    val c = Canvas(bmp)
                    for (i in 0 until lifted.childCount) {
                        val child = lifted.getChildAt(i)
                        if (child.visibility != View.VISIBLE) continue
                        c.save()
                        c.translate(child.left.toFloat(), child.top.toFloat())
                        child.draw(c)
                        c.restore()
                    }
                }
            }
            liftedRect.set(
                onScreen.left.toFloat(),
                onScreen.top.toFloat(),
                onScreen.left + lifted.width * scale,
                onScreen.top + lifted.height * scale,
            )
            liftedClip.set(anchor)
        }
        // iPhone: Hintergrund beim Langdruck NICHT verwischt, scharf und nur ≈ 22 % dunkler (Michelle
        // 21.10., iOS 26.5) – keine Fassung, nur die Abdunklung unten. [backdrop] bleibt für Aufrufer,
        // die ohne Abdunklung ([dim] false) eine Fassung wollen
        if (!dim && backdrop?.prepare() == true) this.backdrop = backdrop
        // Mit Fassung dunkeln deren Schichten ab (Schnellaktionen der Vorlage). Ohne Fassung wie
        // bisher 20 % Schwarz. Das Bearbeiten-Menü ([dim] false) lässt den Hintergrund wie iOS 18
        // unverändert (Michelle 0.2.96, Ars-Bilder)
        if (this.backdrop == null && dim) setBackgroundColor(ColorUtils.setAlphaComponent(Color.BLACK, SCRIM_ALPHA))
        val gap = dp(GAP_DP)
        val margin = dp(SCREEN_MARGIN_DP)
        // Navigationsleiste und Statusleiste gehören nicht zur nutzbaren Fläche (Michelle 0.2.27:
        // unterste Reihe öffnete nach unten und „Ordner entfernen“ lag unter dem Rand)
        val bars = dragLayer.rootWindowInsets?.getInsets(WindowInsets.Type.systemBars())
        val minTop = (bars?.top ?: 0) + margin
        val maxBottom = dragLayer.height - (bars?.bottom ?: 0) - margin
        // Kit 27: fest 250 breit, lange Texte brechen um (Michelle 0.2.135: mit dem Inhalt mitgewachsen
        // auf 299). Die Höhe wird deshalb gemessen statt aus der Zeilenzahl geschätzt
        val width = dp(WIDTH_DP).coerceAtMost(dragLayer.width - 2 * margin)
        for ((index, item) in items.withIndex()) {
            // iPhone (iOS 26.5): auch zwischen Gruppen keine Fuge, gleichmäßiger Zeilenabstand
            card.addView(row(item))
        }
        card.measure(
            MeasureSpec.makeMeasureSpec(width.toInt(), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        val cardHeight = card.measuredHeight.toFloat()
        val roomBelow = maxBottom - anchor.bottom - gap
        val roomAbove = anchor.top - gap - minTop
        val below = roomBelow >= cardHeight || (roomAbove < cardHeight && roomBelow >= roomAbove)
        if (!below) {
            // Nach oben geöffnet: Reihenfolge umdrehen, damit der erste Eintrag am Symbol liegt
            val children = (0 until card.childCount).map { card.getChildAt(it) }
            card.removeAllViews()
            children.asReversed().forEach { card.addView(it) }
        }
        addView(card, LinearLayout.LayoutParams(width.toInt(), ViewGroup.LayoutParams.WRAP_CONTENT))
        val left = (anchor.centerX() - width / 2).coerceIn(margin, dragLayer.width - margin - width)
        val top = (if (below) anchor.bottom + gap else anchor.top - gap - cardHeight)
            .coerceIn(minTop, (maxBottom - cardHeight).coerceAtLeast(minTop))
        (card.layoutParams as LinearLayout.LayoutParams).apply {
            leftMargin = left.toInt()
            topMargin = top.toInt()
        }

        // Ganze DragLayer ohne Ränder für die Systemleisten – sonst läge alles um die Statusleiste
        // tiefer als in DragLayer-Koordinaten gerechnet (Michelle 0.2.28, unterste Reihe)
        val lp = BaseDragLayer.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        lp.ignoreInsets = true
        dragLayer.addView(this, lp)
        mIsOpen = true

        // Wächst aus dem Symbol heraus
        card.pivotX = (anchor.centerX() - left).coerceIn(0f, width)
        card.pivotY = if (below) 0f else cardHeight
        card.scaleX = START_SCALE
        card.scaleY = START_SCALE
        alpha = 0f
        animate().alpha(1f).setDuration(OPEN_MS).start()
        // Der Schatten (dispatchDraw dieser View) folgt der Skalierung der Karte
        card.animate().scaleX(1f).scaleY(1f).setDuration(OPEN_MS).setUpdateListener { invalidate() }.start()
        animateBackdrop(1f, OPEN_MS)
    }

    private fun animateBackdrop(to: Float, duration: Long) {
        val target = backdrop ?: return
        backdropAnimator?.cancel()
        backdropAnimator = ValueAnimator.ofFloat(backdropProgress, to).apply {
            this.duration = duration
            addUpdateListener {
                backdropProgress = it.animatedValue as Float
                target.setProgress(backdropProgress)
            }
            start()
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        // Über der Abdunklung (Hintergrund dieser Ansicht), unter dem Menü
        lifted?.let {
            canvas.save()
            canvas.clipRect(liftedClip)
            val view = liftedView
            if (view != null && canvas.isHardwareAccelerated && view.isAttachedToWindow) {
                // 5358a2d7: das Element selbst zeichnen statt der Kopie – drawToBitmap zeichnet in Software, dort fehlt
                // das Glas (RuntimeShader), angehobene Ordner und Widgets wurden flach grau
                canvas.translate(liftedRect.left, liftedRect.top)
                canvas.scale(liftedScale, liftedScale)
                val content = liftedContent
                if (content != null) {
                    view.background?.draw(canvas)
                    canvas.drawBitmap(content, 0f, 0f, null)
                } else {
                    view.draw(canvas)
                }
            } else {
                canvas.drawBitmap(it, null, liftedRect, null)
            }
            canvas.restore()
        }
        drawCardShadow(canvas)
        super.dispatchDraw(canvas)
    }

    /** Schatten unter der Karte, mit ihrer Skalierung beim Öffnen (wächst aus dem Symbol). */
    private fun drawCardShadow(canvas: Canvas) {
        if (card.width == 0 || card.height == 0 || card.alpha <= 0f) return
        val sx = card.scaleX
        val sy = card.scaleY
        val l = card.left + card.pivotX * (1 - sx)
        val t = card.top + card.pivotY * (1 - sy)
        shadowRect.set(l, t, l + card.width * sx, t + card.height * sy)
        val corner = dp(CORNER_DP) * minOf(sx, sy)
        shadowPath.reset()
        li.material.LiEcke.rechteck(shadowPath, shadowRect, corner)
        shadowPainter.glasSchattenZeichnen(
            // iPhone: Schatten schwach (≈ 2 % unter der Kante, Michelle 21.10.) – ein Fünftel des Kits
            canvas, this, li.material.LiGlas.GROSS, shadowPath, shadowRect, corner, card.alpha * SHADOW_SCALE,
        )
    }

    private fun row(item: Item): View {
        // Rot auf der durchscheinenden Platte im Dunkeln als „accessible“ systemRed (Michelle 0.2.98: 1,17:1)
        val color = context.getColor(if (item.destructive) R.color.lilaunch_menu_destructive else R.color.lilaunch_menu_text)
        val side = dp(ROW_SIDE_DP).toInt()
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(ROW_HEIGHT_DP).toInt()
            // Rand 10 + Zeile 22 = 42; bei großer Schrift wächst die Zeile mit (Michelle 0.2.109)
            setPadding(side, dp(ROW_PADDING_V_DP).toInt(), side, dp(ROW_PADDING_V_DP).toInt())
            val ripple = TypedValue()
            context.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
            setBackgroundResource(ripple.resourceId)
            contentDescription = item.label
            // Kit 27: Symbol links (20 breit ab x 26), Text ab x 60 – die Spalte bleibt auch ohne Symbol frei
            if (item.icon != null || item.loadIcon != null) {
                addView(
                    ImageView(context).apply {
                        // Eigene Symbole in Textfarbe; nachgeladene (App-Kürzel) bleiben farbig
                        item.icon?.let { setImageDrawable(it.mutate().apply { setTint(color) }) }
                        item.loadIcon?.let { load ->
                            Executors.UI_HELPER_EXECUTOR.execute {
                                val drawable = runCatching(load).getOrNull()
                                if (drawable != null) post { setLoadedIcon(this, drawable) }
                            }
                        }
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    },
                    LinearLayout.LayoutParams(dp(ICON_DP).toInt(), dp(ICON_DP).toInt()).apply {
                        marginEnd = dp(TEXT_START_DP - ROW_SIDE_DP - ICON_DP).toInt()
                    },
                )
            } else {
                addView(View(context), LinearLayout.LayoutParams(dp(TEXT_START_DP - ROW_SIDE_DP).toInt(), 0))
            }
            addView(
                TextView(context).apply {
                    text = item.label
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
                    setTextColor(color)
                    typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                    includeFontPadding = false
                    lineHeight = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, LINE_SP, resources.displayMetrics).toInt()
                    // Wie iOS umbrechen statt abschneiden (Michelle 0.2.57, Schrift 200 %)
                    isSingleLine = false
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            setOnClickListener {
                if (item.handsOverBackdrop) {
                    keepBackdrop = true
                    close(true)
                    item.onClick()
                } else {
                    close(true)
                    // Erst nach dem Ausblenden, damit die Unschärfe nicht gegen etwas Neues läuft
                    postDelayedOnRoot(CLOSE_MS) { item.onClick() }
                }
            }
        }
    }

    /**
     * Kürzel kommen als adaptive Symbole: Der sichtbare Kern liegt mitten in viel Rand und wäre im
     * 20-dp-Feld winzig (Michelle 0.2.31). Darum nur die Vordergrund-Ebene, so vergrößert, dass der
     * Kern das Feld füllt – nicht eingefärbt, manche Vordergründe sind farbige Bilder.
     */
    private fun setLoadedIcon(view: ImageView, drawable: Drawable) {
        if (drawable is AdaptiveIconDrawable && drawable.foreground != null) {
            view.setImageDrawable(drawable.foreground)
            view.scaleX = ADAPTIVE_SCALE
            view.scaleY = ADAPTIVE_SCALE
        } else {
            view.setImageDrawable(drawable)
        }
    }

    /**
     * Linie zwischen Gruppen wie im Kontextmenü des Kits 27 (125:58302): 1 px, je 10 darüber und
     * darunter, 24 eingerückt. Für die Schnellaktionen nennt das Kit keine – Annahme.
     */
    override fun handleClose(animate: Boolean) {
        animate().cancel()
        card.animate().cancel()
        if (keepBackdrop) {
            backdropAnimator?.cancel()
        } else if (!animate) {
            backdropAnimator?.cancel()
            backdrop?.setProgress(0f)
        } else {
            animateBackdrop(0f, CLOSE_MS)
        }
        if (!animate) {
            removeFromParent()
            return
        }
        animate().alpha(0f).setDuration(CLOSE_MS).setListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) = removeFromParent()
        }).start()
    }

    private fun postDelayedOnRoot(delay: Long, action: () -> Unit) {
        val root = (parent as? View) ?: return action()
        root.postDelayed(action, delay)
    }

    /** Bedienungshilfe-Fokus auf den ersten Eintrag (Menü aus einer Bedienungshilfe-Aktion). */
    fun focusFirstItem() {
        card.getChildAt(0)?.performAccessibilityAction(
            android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS,
            null,
        )
    }

    /** Läuft einmal, wenn das Menü geschlossen ist (z. B. Fokus der Bedienungshilfe zurückgeben). */
    private var onClose: Runnable? = null

    private fun removeFromParent() {
        (parent as? ViewGroup)?.removeView(this)
        restoreLiftedView()
        onClose?.run()
        onClose = null
    }

    /**
     * Das Symbol unter dem Menü ist während des Vor-Ziehens ausgeblendet. Endet das Ziehen nicht
     * regulär (z. B. Zurück bei offenem Menü), blieb ein Ordner unsichtbar, bis LiLaunch neu
     * startete (Michelle 0.2.61). Ohne laufendes Ziehen also wieder zeigen.
     */
    private fun restoreLiftedView() {
        val view = liftedView ?: return
        liftedView = null
        if (view.visibility == View.VISIBLE || !view.isAttachedToWindow) return
        if (view is FolderIcon && view.folder?.isOpen == true) return
        if (Launcher.getLauncher(context).dragController.isDragging) return
        view.visibility = View.VISIBLE
    }

    override fun isOfType(type: Int) = type and TYPE_ACTION_POPUP != 0

    override fun onControllerInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action != MotionEvent.ACTION_DOWN) return false
        val dragLayer = parent as? BaseDragLayer<*> ?: return false
        if (dragLayer.isEventOverView(card, ev)) return false
        close(true)
        return true
    }

    private fun dp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    companion object {
        /**
         * LiLaunch (36df8ebd): Launcher3-Optionen (OptionsPopupView.OptionItem) als iOS-Menü statt
         * der alten Material-Liste mit Pfeil – für Aufrufer, die ihre Optionen schon so bauen
         * (Größe ändern per Bedienungshilfe, Ordner bearbeiten, Anpassen von Suchleiste/Smartspace).
         * [anchor] in DragLayer-Koordinaten; [onClose] läuft nach dem Schließen.
         */
        @JvmStatic
        @JvmOverloads
        fun showOptions(
            launcher: Launcher,
            anchor: RectF,
            options: List<OptionsPopupView.OptionItem>,
            onClose: Runnable? = null,
        ): CupertinoMenuView {
            val menu = CupertinoMenuView(launcher)
            menu.onClose = onClose
            menu.show(
                launcher.dragLayer,
                anchor,
                options.map { option ->
                    Item(option.label, option.icon) { option.clickListener?.onLongClick(menu) }
                },
            )
            return menu
        }

        // Kit 27, Schnellaktionen (2607:26472)
        private const val WIDTH_DP = 250f
        private const val ROW_HEIGHT_DP = 42f
        private const val ROW_PADDING_V_DP = 10f
        private const val LINE_SP = 22f
        private const val CARD_TOP_DP = 10f
        private const val CARD_BOTTOM_DP = 8f
        private const val TEXT_START_DP = 60f

        // Kontextmenü des Kits (125:58302), für die Schnellaktionen Annahme

        // Kern eines adaptiven Symbols ≈ 48 von 108 Einheiten → ≈ 2,25 auf die volle Fläche
        private const val ADAPTIVE_SCALE = 2.25f
        private const val ROW_SIDE_DP = 26f
        private const val ICON_DP = 20f
        private const val TEXT_SP = 17f
        private const val CORNER_DP = 30f
        private const val GAP_DP = 8f
        private const val SCREEN_MARGIN_DP = 16f
        // iPhone: ≈ 22 % dunkler (Gold 221 → 171)
        private const val SCRIM_ALPHA = 0x38
        // Michelle 0.2.172: 85 % #F2F2F7 ergab (225,224,233), iPhone 230–240
        private const val SHADOW_SCALE = 0.2f
        private const val START_SCALE = 0.85f
        private const val OPEN_MS = 200L
        private const val CLOSE_MS = 150L
    }
}
