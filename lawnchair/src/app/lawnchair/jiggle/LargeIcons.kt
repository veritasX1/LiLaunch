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

package app.lawnchair.jiggle

import android.view.View
import android.view.ViewGroup
import app.lawnchair.LawnchairLauncher
import app.lawnchair.preferences.PreferenceManager
import com.android.launcher3.BubbleTextView
import com.android.launcher3.folder.FolderIcon

/**
 * LiLaunch: „Groß“ aus Bearbeiten › Anpassen. Symbole und Ordner auf Home-Bildschirm und Dock
 * werden größer und verlieren ihren Namen, das Raster bleibt – kein Neuaufbau, die Belegung rutscht
 * nicht (Michelle 0.2.55). Der Faktor ist bei Apple nicht belegt.
 */
object LargeIcons {
    const val FACTOR = 1.2f

    fun isOn(view: View) = PreferenceManager.getInstance(view.context).lilaunchLargeIcons.get()

    /** Aus ShortcutAndWidgetContainer.layoutChild für Home-Bildschirm und Dock. */
    fun apply(child: View) {
        val large = isOn(child)
        when (child) {
            is BubbleTextView -> child.setLiLaunchLarge(large, FACTOR)
            is FolderIcon -> child.setLiLaunchLarge(large, FACTOR)
        }
    }

    /** Nach dem Umschalten alle sichtbaren Symbole sofort anpassen. */
    fun applyAll(launcher: LawnchairLauncher) {
        val workspace = launcher.workspace
        for (i in 0 until workspace.childCount) {
            (workspace.getChildAt(i) as? com.android.launcher3.CellLayout)?.shortcutsAndWidgets?.let(::applyChildren)
        }
        launcher.hotseat.shortcutsAndWidgets?.let(::applyChildren)
    }

    private fun applyChildren(container: ViewGroup) {
        for (i in 0 until container.childCount) apply(container.getChildAt(i))
    }
}
