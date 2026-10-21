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

package app.lawnchair.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import app.lawnchair.wallpaper.BackdropPainter
import li.material.LiEcke
import li.material.LiGlas

/**
 * LiLaunch (ad026645, glas-schatten-notiz.md Schritt 2): Wurzel eines Blatt-Dialogs unten am Rand mit
 * dem Kit-Schatten (Stufe [glas], y 8, Radius 48 → σ 24) um [target]. Oben hält der Rahmen [TOP_ROOM_DP]
 * durchsichtig frei (3σ − 8: so weit reicht der Schatten nach oben), damit das Fenster ihn nicht
 * beschneidet. Ein Tippen in diesen Rand – oder sonst neben [target] – zählt wie ein Tippen außerhalb
 * des Fensters ([onOutside]), denn der Rand liegt jetzt im Fenster. [onlyTop]: Blatt liegt unten an,
 * nur oben gerundet – der Schattenumriss reicht dann um die Ecke unter den Bildschirmrand.
 */
@SuppressLint("ViewConstructor")
class GlassShadowFrame(
    context: Context,
    private val glas: LiGlas,
    private val cornerPx: Float,
    private val onlyTop: Boolean,
    private val onOutside: () -> Unit,
) : FrameLayout(context) {

    /** Fläche, die den Schatten wirft (Kind oder tieferer Nachfahre). */
    var target: View? = null

    private val painter = BackdropPainter()
    private val path = Path()
    private val rect = RectF()
    private val bounds = Rect()

    init {
        setWillNotDraw(false)
        clipChildren = false
        clipToPadding = false
        setPadding(0, (TOP_ROOM_DP * resources.displayMetrics.density).toInt(), 0, 0)
    }

    private fun targetBounds(): Boolean {
        val t = target ?: return false
        if (t.width == 0 || t.height == 0) return false
        bounds.set(0, 0, t.width, t.height)
        offsetDescendantRectToMyCoords(t, bounds)
        return true
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (targetBounds()) {
            rect.set(bounds)
            // Unten anliegend: Rundung unter den Rand schieben, damit der Schatten unten gerade endet
            if (onlyTop) rect.bottom += cornerPx
            path.reset()
            LiEcke.rechteck(path, rect, cornerPx)
            painter.glasSchattenZeichnen(canvas, this, glas, path, rect, cornerPx, target?.alpha ?: 1f)
        }
        super.dispatchDraw(canvas)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN && targetBounds() &&
            !bounds.contains(ev.x.toInt(), ev.y.toInt())
        ) {
            onOutside()
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    companion object {
        /** Kit-Schatten (σ 24, y 8) reicht 3σ − 8 = 64 dp über die Fläche. */
        const val TOP_ROOM_DP = 64f
    }
}
