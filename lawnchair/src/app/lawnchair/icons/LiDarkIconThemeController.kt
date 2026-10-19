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

package app.lawnchair.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import com.android.launcher3.icons.BaseIconFactory
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.FastBitmapDrawable
import com.android.launcher3.icons.IconThemeController
import com.android.launcher3.icons.SourceHint
import com.android.launcher3.icons.ThemedBitmap
import java.io.ByteArrayOutputStream

/**
 * LiLaunch: „Dunkel“ wie iOS 18 – das farbige Zeichen der App (Vordergrundebene des adaptiven
 * Symbols) auf dunklem Grund statt einfarbig. Apps ohne getrennte Ebenen (Vordergrund leer) bleiben
 * unverändert, wie bei iOS Apps ohne eigene dunkle Fassung.
 */
class LiDarkIconThemeController : IconThemeController {

    override val themeID = "lilaunch-dark"

    override fun createThemedBitmap(
        icon: AdaptiveIconDrawable,
        info: BitmapInfo,
        factory: BaseIconFactory,
        sourceHint: SourceHint?,
    ): ThemedBitmap? {
        val dark = darkIcon(icon) ?: return null
        return DarkThemedBitmap(factory.createIconBitmap(dark, 1f, BaseIconFactory.MODE_WITH_SHADOW))
    }

    override fun decode(
        data: ByteArray,
        info: BitmapInfo,
        factory: BaseIconFactory,
        sourceHint: SourceHint,
    ): ThemedBitmap {
        val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size) ?: return ThemedBitmap.NOT_SUPPORTED
        return DarkThemedBitmap(bitmap)
    }

    override fun createThemedAdaptiveIcon(
        context: Context,
        originalIcon: AdaptiveIconDrawable,
        info: BitmapInfo?,
    ): AdaptiveIconDrawable? = darkIcon(originalIcon)

    private fun darkIcon(icon: AdaptiveIconDrawable): AdaptiveIconDrawable? {
        val foreground = icon.foreground?.constantState?.newDrawable()?.mutate() ?: return null
        return AdaptiveIconDrawable(ColorDrawable(DARK_BACKGROUND), foreground)
    }

    private class DarkThemedBitmap(private val bitmap: Bitmap) : ThemedBitmap {
        override fun newDrawable(info: BitmapInfo, context: Context): FastBitmapDrawable =
            FastBitmapDrawable(BitmapInfo.of(bitmap, info.color))

        override fun serialize(): ByteArray = ByteArrayOutputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            it.toByteArray()
        }
    }

    companion object {
        // iOS-Systemfarbe systemGray6 (dunkel)
        private const val DARK_BACKGROUND = 0xFF1C1C1E.toInt()
    }
}
