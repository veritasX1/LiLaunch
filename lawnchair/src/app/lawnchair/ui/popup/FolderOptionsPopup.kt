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

import android.graphics.Rect
import android.graphics.RectF
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import androidx.core.content.ContextCompat
import app.lawnchair.LawnchairLauncher
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.DropTarget
import com.android.launcher3.R
import com.android.launcher3.dragndrop.DragOptions
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.logging.StatsLogManager.LauncherEvent
import com.android.launcher3.views.OptionsPopupView
import com.android.launcher3.views.OptionsPopupView.OptionItem

/**
 * LiLaunch: Kontextmenü eines Ordners beim langen Drücken wie bei iOS 18 (Apple-Support 108307):
 * Umbenennen, Home-Bildschirm bearbeiten, Ordner entfernen. Zieht man weiter, schließt es sich
 * und der Ordner wird gezogen – wie bei den Apps.
 */
object FolderOptionsPopup {

    private const val DESTRUCTIVE_COLOR = 0xFFFF3B30.toInt()

    /** Zeigt das Menü und liefert die Bedingung für das Ziehen, oder null ohne Menü. */
    @JvmStatic
    fun show(launcher: LawnchairLauncher, icon: FolderIcon): DragOptions.PreDragCondition? {
        if (AbstractFloatingView.getTopOpenView(launcher) != null) return null

        val items = listOf(
            OptionItem(launcher, R.string.lilaunch_folder_rename, R.drawable.ic_edit, LauncherEvent.IGNORE) {
                icon.post { icon.folder.openForRename() }
                true
            },
            OptionItem(launcher, R.string.lilaunch_edit_home_screen, R.drawable.ic_apps, LauncherEvent.IGNORE) {
                icon.post { launcher.jiggleMode.enter() }
                true
            },
            OptionItem(
                destructive(launcher.getText(R.string.lilaunch_remove_folder)),
                ContextCompat.getDrawable(launcher, R.drawable.lilaunch_ic_minus_circle)?.mutate()
                    ?.apply { setTint(DESTRUCTIVE_COLOR) },
                LauncherEvent.IGNORE,
            ) {
                icon.post { launcher.jiggleMode.confirmRemoveFolder(icon, icon.folder.info) }
                true
            },
        )

        val width = launcher.resources.getDimensionPixelSize(R.dimen.lilaunch_folder_menu_width)
        val popup = OptionsPopupView.show<LawnchairLauncher>(launcher, targetRect(launcher, icon), items, false, width)
            ?: return null
        val threshold = launcher.resources.getDimensionPixelSize(R.dimen.deep_shortcuts_start_drag_threshold)
        return object : DragOptions.PreDragCondition {
            override fun shouldStartDrag(distanceDragged: Double) = distanceDragged > threshold

            override fun onPreDragStart(dragObject: DropTarget.DragObject) = Unit

            override fun onPreDragEnd(dragObject: DropTarget.DragObject, dragStarted: Boolean) {
                if (dragStarted) popup.close(true)
            }
        }
    }

    /** Das Menü hängt an der Ordnerplatte, nicht an der Beschriftung darunter. */
    private fun targetRect(launcher: LawnchairLauncher, icon: FolderIcon): RectF {
        val onScreen = Rect()
        val scale = launcher.dragLayer.getDescendantRectRelativeToSelf(icon, onScreen)
        val preview = Rect()
        icon.getPreviewBounds(preview)
        return RectF(
            onScreen.left + preview.left * scale,
            onScreen.top + preview.top * scale,
            onScreen.left + preview.right * scale,
            onScreen.top + preview.bottom * scale,
        )
    }

    private fun destructive(text: CharSequence) = SpannableString(text).apply {
        setSpan(ForegroundColorSpan(DESTRUCTIVE_COLOR), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}
