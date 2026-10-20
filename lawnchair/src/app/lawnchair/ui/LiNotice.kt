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

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast

/**
 * LiLaunch (c9d8ee28 A1): Meldung wie iOS als Hinweis mit „OK“ statt Toast (Richard 20.10.:
 * Toasts in Launcher3). Ohne Activity (z. B. Taskleiste) bleibt es beim Toast, ein Dialog
 * bräuchte ein Fenster der Activity.
 */
object LiNotice {

    @JvmStatic
    fun show(context: Context, text: CharSequence) {
        val activity = findActivity(context)
        if (activity == null || activity.isFinishing) {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            return
        }
        CupertinoAlert(activity).show(
            title = text,
            message = null,
            actions = emptyList(),
            cancelLabel = activity.getText(android.R.string.ok),
        )
    }

    private fun findActivity(context: Context): Activity? {
        var c: Context? = context
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }
}
