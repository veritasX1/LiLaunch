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

import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.graphics.RectF
import android.util.Log
import android.view.View
import androidx.core.content.ContextCompat
import app.lawnchair.LawnchairLauncher
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.BubbleTextView
import com.android.launcher3.DropTarget
import com.android.launcher3.LauncherSettings
import com.android.launcher3.R
import com.android.launcher3.dragndrop.DragOptions
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.WorkspaceItemInfo
import com.android.launcher3.popup.PopupPopulator
import com.android.launcher3.popup.SystemShortcut
import com.android.launcher3.shortcuts.ShortcutRequest

/**
 * LiLaunch: Kontextmenü einer App auf dem Startbildschirm wie iOS 18 (Karte 15101fb6, Teil c):
 * oben die Kürzel der App, darunter Widgets und App-Info, zuletzt „Home-Bildschirm bearbeiten“
 * und „App entfernen“ in Rot. Dieselbe Ansicht wie beim Ordner (CupertinoMenuView), damit beide
 * Menüs gleich aussehen. Weiterziehen schließt es und zieht die App.
 */
object AppOptionsPopup {

    private const val TAG = "LiLaunchAppMenu"
    private const val MAX_SHORTCUTS = 4

    @JvmStatic
    fun show(launcher: LawnchairLauncher, icon: BubbleTextView): DragOptions.PreDragCondition? {
        val info = icon.tag as? ItemInfo ?: return null
        return show(launcher, icon, info, iconRect(launcher, icon))
    }

    /**
     * ffc0c1bf: dasselbe Menü für Symbole, die keine BubbleTextView sind (App-Mediathek: Kacheln, aufgeklappte
     * Kategorie, A–Z-Liste). [anchor] in DragLayer-Koordinaten; [under]: Arten offener Ebenen, die darunter
     * liegen dürfen (die Mediathek ist selbst eine).
     */
    fun show(
        launcher: LawnchairLauncher,
        icon: View,
        info: ItemInfo,
        anchor: RectF,
        under: Int = AbstractFloatingView.TYPE_FOLDER,
    ): DragOptions.PreDragCondition? {
        // Ein offener Ordner darf darunter liegen (Apps im Ordner zeigen das Menü wie bei iOS)
        val others = AbstractFloatingView.TYPE_ALL and under.inv()
        if (AbstractFloatingView.getTopOpenViewWithType(launcher, others) != null) return null
        // 36df8ebd: dasselbe Menü auch in App-Mediathek, Suche und Private Space; dort wie die iOS-
        // App-Mediathek „App löschen“ statt „Home-Bildschirm bearbeiten“/„App entfernen“
        val onHomeGrid = info.container == LauncherSettings.Favorites.CONTAINER_DESKTOP ||
            info.container == LauncherSettings.Favorites.CONTAINER_HOTSEAT
        // Ordner auf dem Home-Bildschirm haben ihre Nummer als Container (> 0)
        val onHome = onHomeGrid || info.container > 0

        val items = ArrayList<CupertinoMenuView.Item>()
        // Gruppe 1: Kürzel der App (Metadaten sind schnell, Symbole kommen nach)
        for (shortcut in queryShortcuts(launcher, info)) {
            val si = WorkspaceItemInfo(shortcut, launcher)
            items += CupertinoMenuView.Item(
                shortcut.shortLabel ?: continue,
                null,
                group = 0,
                loadIcon = { loadShortcutIcon(launcher, shortcut) },
            ) { launcher.startActivitySafely(icon, si.intent, si) }
        }
        // Gruppe 2: Android-Einträge, die es bei iOS so nicht gibt, die hier aber gebraucht werden
        SystemShortcut.WIDGETS.getShortcut(launcher, info, icon)?.let { widgets ->
            items += CupertinoMenuView.Item(
                launcher.getText(R.string.widget_button_text),
                ContextCompat.getDrawable(launcher, R.drawable.ic_widget),
                group = 1,
            ) { widgets.onClick(icon) }
        }
        SystemShortcut.APP_INFO.getShortcut(launcher, info, icon)?.let { appInfo ->
            items += CupertinoMenuView.Item(
                launcher.getText(R.string.app_info_drop_target_label),
                ContextCompat.getDrawable(launcher, R.drawable.ic_info_no_shadow),
                group = 1,
            ) { appInfo.onClick(icon) }
        }
        // iOS 18: „Face ID anfordern“ bzw. „… nicht anfordern“ (Phase 5, b4f918e3)
        val component = info.targetComponent
        if (component != null && app.lawnchair.lock.AppLock.isLockable(component)) {
            val locked = app.lawnchair.lock.AppLock.isLocked(launcher, component)
            items += CupertinoMenuView.Item(
                launcher.getText(if (locked) R.string.lilaunch_lock_off else R.string.lilaunch_lock_on),
                ContextCompat.getDrawable(launcher, R.drawable.ic_lock),
                group = 1,
            ) { app.lawnchair.lock.AppLock.chooseLock(launcher, info) }
        }
        // Im Store öffnen: nur bei Apps aus Play, Aurora, F-Droid, G-Droid, Droid-ify; öffnet die
        // installierte Store-App auf dem Gerät (LiLaunch selbst sendet nichts, TRANSPARENZ.md)
        LawnchairShortcut.OPEN_IN_STORE.getShortcut(launcher, info, icon)?.let { store ->
            items += CupertinoMenuView.Item(
                launcher.getText(R.string.open_in_store_drop_target_label),
                ContextCompat.getDrawable(launcher, R.drawable.ic_open_in_store),
                group = 1,
            ) { store.onClick(icon) }
        }
        if (!onHome) {
            // App-Mediathek wie iOS: „App löschen“ (Deinstallieren, mit Systemrückfrage), rot am Ende
            LawnchairShortcut.UNINSTALL.getShortcut(launcher, info, icon)?.let { uninstall ->
                items += CupertinoMenuView.Item(
                    launcher.getText(R.string.lilaunch_remove_delete_app),
                    ContextCompat.getDrawable(launcher, R.drawable.lilaunch_ic_minus_circle),
                    destructive = true,
                    group = 2,
                ) { uninstall.onClick(icon) }
            }
        }
        // Gruppe 3 wie iOS: Bearbeiten und Entfernen (zerstörend am Ende, rot)
        if (onHome) {
            items += CupertinoMenuView.Item(
                launcher.getText(R.string.lilaunch_edit_home_screen),
                ContextCompat.getDrawable(launcher, R.drawable.ic_apps),
                group = 2,
            ) { launcher.jiggleMode.enter() }
        }
        if (onHomeGrid && info is WorkspaceItemInfo) {
            items += CupertinoMenuView.Item(
                launcher.getText(R.string.lilaunch_remove_app),
                ContextCompat.getDrawable(launcher, R.drawable.lilaunch_ic_minus_circle),
                destructive = true,
                group = 2,
            ) { launcher.jiggleMode.confirmRemove(icon, info) }
        }

        val menu = CupertinoMenuView(launcher)
        val backdrop = object : CupertinoMenuView.Backdrop {
            override fun prepare() = launcher.prepareMenuBackdrop()
            override fun setProgress(progress: Float) = launcher.setFolderBlurProgress(progress)
        }
        menu.show(launcher.dragLayer, anchor, items, lifted = icon, backdrop = backdrop)
        val threshold = launcher.resources.getDimensionPixelSize(R.dimen.deep_shortcuts_start_drag_threshold)
        return object : DragOptions.PreDragCondition {
            override fun shouldStartDrag(distanceDragged: Double) = distanceDragged > threshold

            override fun onPreDragStart(dragObject: DropTarget.DragObject) = Unit

            override fun onPreDragEnd(dragObject: DropTarget.DragObject, dragStarted: Boolean) {
                if (dragStarted) menu.close(true)
            }
        }
    }

    private fun queryShortcuts(launcher: LawnchairLauncher, info: ItemInfo): List<ShortcutInfo> {
        val activity = info.targetComponent ?: return emptyList()
        if (launcher.popupDataProvider.getShortcutCountForItem(info) == 0) return emptyList()
        return try {
            PopupPopulator.sortAndFilterShortcuts(
                ShortcutRequest(launcher, info.user).withContainer(activity).query(ShortcutRequest.PUBLISHED),
            ).take(MAX_SHORTCUTS)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Kürzel nicht lesbar", e)
            emptyList()
        }
    }

    private fun loadShortcutIcon(launcher: LawnchairLauncher, shortcut: ShortcutInfo) =
        launcher.getSystemService(LauncherApps::class.java)
            .getShortcutIconDrawable(shortcut, launcher.resources.displayMetrics.densityDpi)
            ?.let { ShortcutGlyph.extract(it, launcher.resources) }

    /** Das Menü hängt am Symbol, nicht an der Beschriftung darunter. */
    private fun iconRect(launcher: LawnchairLauncher, icon: BubbleTextView): RectF {
        val onScreen = Rect()
        val scale = launcher.dragLayer.getDescendantRectRelativeToSelf(icon, onScreen)
        val bounds = Rect()
        icon.getIconBounds(bounds)
        return RectF(
            onScreen.left + bounds.left * scale,
            onScreen.top + bounds.top * scale,
            onScreen.left + bounds.right * scale,
            onScreen.top + bounds.bottom * scale,
        )
    }
}
