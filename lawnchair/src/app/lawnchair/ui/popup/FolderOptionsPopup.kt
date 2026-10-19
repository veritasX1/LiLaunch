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
import androidx.core.content.ContextCompat
import app.lawnchair.LawnchairLauncher
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.DropTarget
import com.android.launcher3.R
import com.android.launcher3.dragndrop.DragOptions
import com.android.launcher3.folder.FolderIcon

/**
 * LiLaunch: Kontextmenü eines Ordners beim langen Drücken wie bei iOS 18 (Apple-Support 108307):
 * Umbenennen, Home-Bildschirm bearbeiten, Ordner entfernen – als iOS-Menü (CupertinoMenuView).
 * Zieht man weiter, schließt es sich und der Ordner wird gezogen – wie bei den Apps.
 */
object FolderOptionsPopup {

    private const val HOLD_TIMEOUT_MS = 1000L

    /** Zeigt das Menü und liefert die Bedingung für das Ziehen, oder null ohne Menü. */
    @JvmStatic
    fun show(launcher: LawnchairLauncher, icon: FolderIcon): DragOptions.PreDragCondition? {
        if (AbstractFloatingView.getTopOpenView(launcher) != null) return null

        // HIG: zerstörende Einträge am Ende und rot
        val items = listOf(
            CupertinoMenuView.Item(
                launcher.getText(R.string.lilaunch_folder_rename),
                ContextCompat.getDrawable(launcher, R.drawable.ic_edit),
                handsOverBackdrop = true,
            ) {
                // Unschärfe bleibt stehen, bis der Ordner offen ist (Michelle 0.2.30: scharfes
                // bzw. schwarzes Zwischenbild); geht er nicht auf, nach 1 s sicher zurück
                launcher.holdFolderBlur(true)
                icon.folder.openForRename()
                icon.postDelayed({
                    launcher.holdFolderBlur(false)
                    if (!icon.folder.isOpen) launcher.setFolderBlurProgress(0f)
                }, HOLD_TIMEOUT_MS)
            },
            CupertinoMenuView.Item(
                launcher.getText(R.string.lilaunch_edit_home_screen),
                ContextCompat.getDrawable(launcher, R.drawable.ic_apps),
            ) { launcher.jiggleMode.enter() },
            CupertinoMenuView.Item(
                launcher.getText(R.string.lilaunch_remove_folder),
                ContextCompat.getDrawable(launcher, R.drawable.lilaunch_ic_minus_circle),
                destructive = true,
            ) { launcher.jiggleMode.confirmRemoveFolder(icon, icon.folder.info) },
        )

        val menu = CupertinoMenuView(launcher)
        // Derselbe Weg wie beim offenen Ordner: vorab unscharfe Fassung, Startseite blendet aus
        val backdrop = object : CupertinoMenuView.Backdrop {
            override fun prepare() = launcher.prepareFolderBackdrop()
            override fun setProgress(progress: Float) = launcher.setFolderBlurProgress(progress)
        }
        menu.show(launcher.dragLayer, targetRect(launcher, icon), items, lifted = icon, backdrop = backdrop)
        val threshold = launcher.resources.getDimensionPixelSize(R.dimen.deep_shortcuts_start_drag_threshold)
        return object : DragOptions.PreDragCondition {
            override fun shouldStartDrag(distanceDragged: Double) = distanceDragged > threshold

            override fun onPreDragStart(dragObject: DropTarget.DragObject) = Unit

            override fun onPreDragEnd(dragObject: DropTarget.DragObject, dragStarted: Boolean) {
                if (dragStarted) menu.close(true)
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
}
