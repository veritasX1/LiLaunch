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

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import app.lawnchair.icons.LiIconStyle
import app.lawnchair.preferences.PreferenceManager

/**
 * LiLaunch: Abdunklung des Hintergrundbilds wie iOS 18 (Bearbeiten › Anpassen, Sonnen-Knopf,
 * Karte 33103924). Liegt über dem Hintergrund und unter Startseite und Dock, wirkt nur bei dunklen
 * Symbolen (Dunkel bzw. Automatisch bei dunkler Darstellung).
 */
class WallpaperDimView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    init {
        setBackgroundColor(ColorUtils.setAlphaComponent(Color.BLACK, DIM_ALPHA))
        isClickable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        update()
    }

    /** Nach Änderung von Stil, Schalter oder Hell/Dunkel aufrufen. */
    fun update() {
        visibility = if (isDimmed(context)) VISIBLE else GONE
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        update()
    }

    companion object {
        /** Stärke der Abdunklung (≈ 35 % Schwarz), am iOS-18-Bildschirmfoto abgeschätzt. */
        private const val DIM_ALPHA = 0x59

        /** Faktor, mit dem die Abdunklung die Farben multipliziert. */
        const val DIM_FACTOR = (255 - DIM_ALPHA) / 255f

        /** Dieselbe Abdunklung als Filter für Ausschnitte der unscharfen Fassung (Dock, Ordner). */
        @JvmField
        val DIM_FILTER = LightingColorFilter(
            Color.rgb(255 - DIM_ALPHA, 255 - DIM_ALPHA, 255 - DIM_ALPHA), 0,
        )

        /** Ob der Knopf im Anpassen-Blatt erscheint: bei Dunkel und Automatisch wie iOS 18. */
        @JvmStatic
        fun isOffered(context: Context) =
            PreferenceManager.getInstance(context).lilaunchIconStyle.get() in
                setOf(LiIconStyle.DARK, LiIconStyle.AUTO)

        @JvmStatic
        fun isDimmed(context: Context) =
            PreferenceManager.getInstance(context).lilaunchDimWallpaper.get() &&
                LiIconStyle.effective(context) == LiIconStyle.DARK &&
                isOffered(context)
    }
}
