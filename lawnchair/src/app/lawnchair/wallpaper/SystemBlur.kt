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

import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Log
import android.view.View
import android.view.WindowManager
import java.lang.reflect.Method

/**
 * LiLaunch (Versuch 9e35469c, Olaf 22.10. „versuche das umgehen der sperre mal“): Unschärfe des
 * Compositors für einzelne Flächen, wenn es keine eigene Fassung gibt (Bild über das System gesetzt).
 * ViewRootImpl.createBackgroundBlurDrawable liefert eine Blur-Region des Fensters, die SurfaceFlinger
 * unter dem Fensterinhalt zeichnet und die der RenderThread mit der Fläche mitbewegt. Die Schnittstelle
 * ist für Apps gesperrt (Android 16: BLOCKED); nutzbar nur, weil Lawnchairs RestrictionBypass sie beim Start freigibt.
 * Kann mit jedem Android-Update brechen – dann bleibt es still bei der Ersatzplatte.
 */
object SystemBlur {

    private const val TAG = "LiLaunchSystemBlur"

    /**
     * Ab Werk AUS (84c4b547): Blur-Regionen zwingen SurfaceFlinger, Tapete und Launcher in jedem Bild
     * per GPU zusammenzusetzen (forceClientComposition, ~12 ms je Bild) – LiLaunch wartete darauf, bei
     * 120 Hz ~30 ms je Bild statt 5 ms wie Trebuchet. Die Regionen entstanden schon beim Start, solange
     * die eigene Fassung noch lud, und blieben danach registriert. Messschalter DEBUG_FOLDER --ez sfblur true.
     */
    @Volatile
    @JvmStatic
    var enabled = false

    /** Messschalter (DEBUG_FOLDER --ef sfblurscale <f>): Radius = Frost (dp) × Dichte × Faktor. */
    @Volatile
    @JvmStatic
    var radiusScale = 1f

    private var state = 0 // 0 = ungeprüft, 1 = bereit, −1 = nicht verfügbar
    private lateinit var getViewRootImpl: Method
    private lateinit var createDrawable: Method
    private lateinit var setBlurRadius: Method
    private lateinit var setCornerRadius: Method

    private fun ready(): Boolean {
        if (state == 0) {
            state = try {
                check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                // Keine eigene Freigabe: setHiddenApiExemptions ERSETZT die Liste, die Lawnchairs
                // RestrictionBypass beim Start setzt – 0.2.178 sperrte damit alles andere wieder
                // (Widget-Absturz in Schleife, df678bb6). Ohne Freigabe: still die Ersatzplatte
                getViewRootImpl = View::class.java.getDeclaredMethod("getViewRootImpl")
                createDrawable = Class.forName("android.view.ViewRootImpl").getDeclaredMethod("createBackgroundBlurDrawable")
                val blur = Class.forName("com.android.internal.graphics.drawable.BackgroundBlurDrawable")
                setBlurRadius = blur.getDeclaredMethod("setBlurRadius", Int::class.javaPrimitiveType)
                setCornerRadius = blur.getDeclaredMethod("setCornerRadius", Float::class.javaPrimitiveType)
                1
            } catch (t: Throwable) {
                Log.w(TAG, "Compositor-Unschärfe nicht verfügbar", t)
                -1
            }
        }
        return state == 1
    }

    /**
     * Blur-Region für [host] (gehört zu dessen Fenster) oder null, wenn der Versuch aus ist, das
     * System die Unschärfe gerade abschaltet (Energiesparen) oder die Schnittstelle fehlt.
     */
    @JvmStatic
    fun available(host: View): Boolean {
        if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !host.isAttachedToWindow) return false
        val wm = host.context.getSystemService(WindowManager::class.java) ?: return false
        return wm.isCrossWindowBlurEnabled && ready()
    }

    /** Neues Drawable für das Fenster von [host]; null bei Fehler. */
    fun create(host: View): Drawable? = try {
        val root = getViewRootImpl.invoke(host) ?: return null
        createDrawable.invoke(root) as? Drawable
    } catch (t: Throwable) {
        Log.w(TAG, "Blur-Region nicht angelegt", t)
        state = -1
        null
    }

    /** Fensterwurzel von [host] (Kennung, ob ein Drawable noch zum Fenster passt). */
    fun root(host: View): Any? = try {
        getViewRootImpl.invoke(host)
    } catch (t: Throwable) {
        null
    }

    fun configure(drawable: Drawable, radiusPx: Int, corner: Float) {
        try {
            setBlurRadius.invoke(drawable, radiusPx)
            setCornerRadius.invoke(drawable, corner)
        } catch (t: Throwable) {
            Log.w(TAG, "Blur-Region nicht eingestellt", t)
            state = -1
        }
    }
}
