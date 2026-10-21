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

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

/**
 * LiLaunch (Prüfliste 15, Richard d): Berührungs-Rückmeldung von Liquid Glass – beim Drücken wird die
 * Kapsel etwas größer (Feder) und unter dem Finger leuchtet das Glas auf, beim Loslassen federt sie
 * zurück und das Licht verblasst. Apple nennt keine Zahlen; Skalierung 1,06, Feder (Steifigkeit 800,
 * Dämpfung 0,6), Aufleuchten 120 ms / Verblassen 300 ms sind **Annahmen**. Mit „Bewegung reduzieren“
 * (Animationen aus) nur das Aufhellen, ohne Größenänderung und ohne Übergänge. Der Klick der View
 * bleibt unberührt (der Listener verbraucht keine Ereignisse).
 */
class GlassPress private constructor(
    private val view: View,
    private val listener: Listener,
) : View.OnTouchListener {

    /** Lage (View-Koordinaten) und Stärke 0–1 des Lichtflecks, z. B. an MaterialPlateDrawable.setFinger. */
    fun interface Listener {
        fun onFinger(x: Float, y: Float, staerke: Float)
    }

    /** Ob ein Druck bei (x, y) die Glasfläche trifft (Views, die größer sind als ihre Kapsel). */
    fun interface HitTest {
        fun hit(x: Float, y: Float): Boolean
    }

    /** null = die ganze View ist die Fläche. */
    var hitTest: HitTest? = null
    private var gedrueckt = false

    private val scaleX = SpringAnimation(view, DynamicAnimation.SCALE_X).setSpring(spring())
    private val scaleY = SpringAnimation(view, DynamicAnimation.SCALE_Y).setSpring(spring())
    private var x = 0f
    private var y = 0f
    private var staerke = 0f
    private var licht: ValueAnimator? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(v: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (hitTest?.hit(event.x, event.y) == false) return false
                x = event.x
                y = event.y
                gedrueckt = true
                press(true)
            }
            MotionEvent.ACTION_MOVE -> if (gedrueckt) {
                x = event.x
                y = event.y
                listener.onFinger(x, y, staerke)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (gedrueckt) {
                gedrueckt = false
                press(false)
            }
        }
        return false
    }

    private fun press(down: Boolean) {
        val bewegung = ValueAnimator.areAnimatorsEnabled()
        if (bewegung) {
            val ziel = if (down) PRESS_SCALE else 1f
            scaleX.animateToFinalPosition(ziel)
            scaleY.animateToFinalPosition(ziel)
        } else {
            scaleX.cancel()
            scaleY.cancel()
            view.scaleX = 1f
            view.scaleY = 1f
        }
        licht?.cancel()
        val ziel = if (down) 1f else 0f
        if (!bewegung) {
            setStaerke(ziel)
            return
        }
        licht = ValueAnimator.ofFloat(staerke, ziel).apply {
            duration = if (down) GLOW_IN_MS else GLOW_OUT_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener { setStaerke(it.animatedValue as Float) }
            start()
        }
    }

    private fun setStaerke(s: Float) {
        staerke = s
        listener.onFinger(x, y, s)
    }

    companion object {
        private const val PRESS_SCALE = 1.06f
        private const val GLOW_IN_MS = 120L
        private const val GLOW_OUT_MS = 300L

        private fun spring() = SpringForce(1f).setStiffness(800f).setDampingRatio(0.6f)

        /** Hängt die Rückmeldung an [view] (ersetzt deren OnTouchListener). */
        @JvmStatic
        fun install(view: View, listener: Listener): GlassPress =
            GlassPress(view, listener).also { view.setOnTouchListener(it) }
    }
}
