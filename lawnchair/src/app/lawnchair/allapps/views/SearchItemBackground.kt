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
    private val roundBottom: Boolean,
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

        if (groupHighlight != 0 && iosStyle(child.context)) {
            // iOS 26.5 (Michelle 21.10.): Ergebniszeilen ohne Platte direkt auf dem Grund, Trennlinie
            // ab dem Texteinzug; die markierte Zeile behält ihre Tönung
            if (isFocused) c.drawPath(tmpPath, paint)
            if (!roundBottom) {
                val inset = SEPARATOR_INSET_DP * resources.displayMetrics.density
                c.drawRect(tmpRect.left + inset, tmpRect.bottom - separatorPx, tmpRect.right, tmpRect.bottom, separatorPaint)
            }
            return
        }
        c.drawPath(tmpPath, paint)
    }

    private val separatorPx = maxOf(1f, 0.5f * resources.displayMetrics.density)
    private val separatorPaint = Paint().apply { color = SEPARATOR_COLOR }

    private fun iosStyle(context: Context) =
        LiGlas.moeglich() && LiMaterialRegel.unschaerfeMoeglich(context)

    // LiLaunch (f5290c23): Platte unter der Reihe der App-Vorschläge wie „Siri-Vorschläge“ in iOS –
    // Glas (Linse über der Fassung) mit heller Tönung, ohne Lichtrand (Michelle 21.10.: +25, kein Rand).
    // Rechteck in Koordinaten von [host]. false = kein Glas möglich, dann keine Platte wie bisher.
    private val platterPainters = java.util.WeakHashMap<View, BackdropPainter>()
    private val platterPath = Path()
    private val platterTint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PLATTER_TINT }
    private var watchedHost: View? = null

    fun drawIconPlatter(c: Canvas, host: View, rect: RectF): Boolean {
        val context = host.context
        if (!iosStyle(context) || !c.isHardwareAccelerated) return false
        val rezept = LiMaterial.REGULAR.rezept(context)
        val painter = platterPainters.getOrPut(host) { BackdropPainter() }
        val corner = resources.getDimensionPixelSize(R.dimen.search_group_radius).toFloat()
        val plate = painter.paint(
            host, -host.scrollX.toFloat(), -host.scrollY.toFloat(), 1f, rezept.saettigung,
            rezept.helligkeit, LiGlas.REGULAR, rect, corner, c,
        ) ?: return false
        // Liste neu zeichnen, wenn sich das Blatt bewegt (Öffnen-Animation), sonst steht der Ausschnitt still
        if (watchedHost !== host) {
            painter.watch(host)
            watchedHost = host
        }
        platterPath.reset()
        li.material.LiEcke.rechteck(platterPath, rect, corner)
        c.drawPath(platterPath, plate)
        c.drawPath(platterPath, platterTint)
        return true
    }

    private companion object {
        const val SEPARATOR_INSET_DP = 56f
        // Trennlinie (120,116,134) über dem Grund (80,78,98) ≈ Weiß 23 %
        const val SEPARATOR_COLOR = 0x3BFFFFFF
        // Platte +25 je Kanal über dem Grund ≈ Weiß 14 %
        const val PLATTER_TINT = 0x24FFFFFF
    }
}
