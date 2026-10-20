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
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.widget.LauncherAppWidgetHostView
import com.android.launcher3.widget.LauncherAppWidgetProviderInfo

/**
 * LiLaunch (Karte 82c8a286): Langes Drücken auf ein Widget zeigt wie iOS 18 ein Menü statt
 * Androids Größenrahmen – „Widget bearbeiten“ (nur wenn die App es anbietet), „Home-Bildschirm
 * bearbeiten“ und „Widget entfernen“ in Rot (Apples Texte, Richard). Die Größe ändert man im
 * Wackelmodus am Bogen. Weiterziehen schließt das Menü und zieht das Widget.
 */
object WidgetOptionsPopup {

    @JvmStatic
    fun show(launcher: LawnchairLauncher, widget: LauncherAppWidgetHostView): DragOptions.PreDragCondition? {
        if (AbstractFloatingView.getTopOpenView(launcher) != null) return null
        val info = widget.tag as? ItemInfo ?: return null
        val provider = widget.appWidgetInfo as? LauncherAppWidgetProviderInfo

        val items = ArrayList<CupertinoMenuView.Item>()
        if (provider != null && provider.isReconfigurable) {
            items += CupertinoMenuView.Item(
                launcher.getText(R.string.lilaunch_widget_edit),
                ContextCompat.getDrawable(launcher, R.drawable.ic_setting),
                group = 0,
            ) { launcher.dropTargetHandler.reconfigureWidget(widget.appWidgetId, info) }
        }
        items += CupertinoMenuView.Item(
            launcher.getText(R.string.lilaunch_edit_home_screen),
            ContextCompat.getDrawable(launcher, R.drawable.ic_apps),
            group = 1,
        ) { launcher.jiggleMode.enter() }
        items += CupertinoMenuView.Item(
            launcher.getText(R.string.lilaunch_widget_remove),
            ContextCompat.getDrawable(launcher, R.drawable.lilaunch_ic_minus_circle),
            destructive = true,
            group = 1,
        ) { launcher.jiggleMode.confirmRemoveWidget(widget, info) }

        val menu = CupertinoMenuView(launcher)
        val backdrop = object : CupertinoMenuView.Backdrop {
            override fun prepare() = launcher.prepareFolderBackdrop()
            override fun setProgress(progress: Float) = launcher.setFolderBlurProgress(progress)
        }
        val onScreen = Rect()
        val scale = launcher.dragLayer.getDescendantRectRelativeToSelf(widget, onScreen)
        val anchor = RectF(
            onScreen.left.toFloat(),
            onScreen.top.toFloat(),
            onScreen.left + widget.width * scale,
            onScreen.top + widget.height * scale,
        )
        menu.show(launcher.dragLayer, anchor, items, lifted = widget, backdrop = backdrop)
        val threshold = launcher.resources.getDimensionPixelSize(R.dimen.deep_shortcuts_start_drag_threshold)
        return object : DragOptions.PreDragCondition {
            override fun shouldStartDrag(distanceDragged: Double) = distanceDragged > threshold

            override fun onPreDragStart(dragObject: DropTarget.DragObject) = Unit

            override fun onPreDragEnd(dragObject: DropTarget.DragObject, dragStarted: Boolean) {
                if (dragStarted) menu.close(true)
            }
        }
    }
}
