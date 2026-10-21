package app.lawnchair.allapps.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import app.lawnchair.theme.color.tokens.ColorTokens
import app.lawnchair.wallpaper.BackdropPainter
import com.android.launcher3.R
import com.android.systemui.shared.system.BlurUtils
import com.android.systemui.util.dpToPx
import li.material.LiGlas
import li.material.LiMaterial
import li.material.LiMaterialRegel

class SearchItemBackground(
    context: Context,
    showBackground: Boolean,
    roundTop: Boolean,
    roundBottom: Boolean,
) {
    private val resources = context.resources

    private val searchDecorationPadding = resources.getDimensionPixelSize(R.dimen.search_decoration_padding)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tmpPath = Path()
    private val tmpRect = RectF()

    val supportBlur = BlurUtils.supportsBlursOnWindows()
    val focusHighlight = if (supportBlur) {
        ColorTokens.FocusHighlightBlur.resolveColor(context)
    } else {
        ColorTokens.FocusHighlight.resolveColor(context)
    }
    val groupHighlight = if (showBackground) {
        if (supportBlur) {
            ColorTokens.GroupHighlightBlur.resolveColor(context)
        } else {
            ColorTokens.GroupHighlight.resolveColor(context)
        }
    } else {
        0
    }

    val cornerRadii: FloatArray

    init {
        val searchGroupRadius = resources.getDimensionPixelSize(R.dimen.search_group_radius).toFloat()
        val searchResultRadius = resources.getDimensionPixelSize(R.dimen.search_result_radius).toFloat()

        val topRadius = if (roundTop) searchGroupRadius else searchResultRadius
        val bottomRadius = if (roundBottom) searchGroupRadius else searchResultRadius

        cornerRadii = floatArrayOf(
            topRadius,
            topRadius,
            topRadius,
            topRadius,
            bottomRadius,
            bottomRadius,
            bottomRadius,
            bottomRadius,
        )
    }

    fun draw(c: Canvas, child: View, isFocused: Boolean) {
        val color = if (isFocused) focusHighlight else groupHighlight
        if (color == 0) return

        paint.color = color

        var left = child.left.toFloat() + searchDecorationPadding
        var top = child.top.toFloat() + searchDecorationPadding
        var right = child.right.toFloat() - searchDecorationPadding
        var bottom = child.bottom.toFloat() - searchDecorationPadding

        if (child is SearchResultIcon) {
            val iconSize = child.iconSize.toFloat()
            val desiredWidth = iconSize + 48.dpToPx(resources)
            val cellWidth = child.width.toFloat()
            if (desiredWidth < cellWidth) {
                val inset = (cellWidth - desiredWidth) / 2
                left += inset
                right -= inset
            }
            val isTwoLine = child.lineCount > 1
            val insetTop = 6.dpToPx(resources)
            val insetBottom = if (isTwoLine) 6.dpToPx(resources) else 0.dpToPx(resources)
            top += insetTop
            bottom -= insetBottom
        }

        tmpRect.set(left, top, right, bottom)

        tmpPath.reset()
        tmpPath.addRoundRect(tmpRect, cornerRadii, Path.Direction.CW)

        if (groupHighlight != 0 && drawGlass(c, child)) {
            // Glas statt Gruppenfläche; die Fokuszeile liegt als Tönung darüber
            if (isFocused) c.drawPath(tmpPath, paint)
            return
        }
        c.drawPath(tmpPath, paint)
    }

    // LiLaunch (f5290c23): Ergebnisgruppen als Liquid Glass wie die Plattformen der Suche in iOS 27 –
    // Linse über der Fassung des Hintergrundbilds, Füllung, Innenglanz und Rand von LiGlas.REGULAR.
    // Ein Pinsel je Zeile, weil jeder seinen Ausschnitt für seine Fläche hält. Ohne Fassung oder
    // Systemunschärfe false → bisherige Farbe.
    private val glassPainters = java.util.WeakHashMap<View, BackdropPainter>()
    private val glassLayers = Paint(Paint.ANTI_ALIAS_FLAG)
    private var watchedHost: View? = null

    private fun drawGlass(c: Canvas, child: View): Boolean {
        val host = child.parent as? View ?: return false
        val context = host.context
        if (!LiGlas.moeglich() || !c.isHardwareAccelerated || !LiMaterialRegel.unschaerfeMoeglich(context)) return false
        val rezept = LiMaterial.REGULAR.rezept(context)
        val painter = glassPainters.getOrPut(child) { BackdropPainter() }
        val corner = cornerRadii[0].coerceAtLeast(cornerRadii[4])
        val plate = painter.paint(
            host, -host.scrollX.toFloat(), -host.scrollY.toFloat(), child.alpha, rezept.saettigung,
            rezept.helligkeit, LiGlas.REGULAR, tmpRect, corner, c,
        ) ?: return false
        // Liste neu zeichnen, wenn sich das Blatt bewegt (Öffnen-Animation), sonst steht der Ausschnitt still
        if (watchedHost !== host) {
            painter.watch(host)
            watchedHost = host
        }
        c.drawPath(tmpPath, plate)
        LiGlas.REGULAR.schichten(LiMaterial.istDunkel(context))?.zeichnen(c, tmpPath, glassLayers, child.alpha)
        painter.glasKante(c, host, LiGlas.REGULAR, tmpRect, corner, child.alpha)?.let { c.drawPath(tmpPath, it) }
        painter.glasRand(host, LiGlas.REGULAR, child.alpha)?.let { c.drawPath(tmpPath, it) }
        return true
    }
}
