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

import android.graphics.Rect
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource

/**
 * LiLaunch: [CupertinoAlert] für Compose statt des Material-AlertDialog (c9d8ee28 A1). Die Box steht,
 * solange dies in der Komposition ist; nach jeder Aktion und bei „Abbrechen“ kommt [onDismiss].
 * Ändern sich Titel, Text oder Beschriftungen, öffnet sie neu – die Aktionen selbst gelten so, wie
 * sie beim Öffnen waren. [textField] wie in [CupertinoAlert.show]; das Feld behält seinen Text, bis
 * die Box zugeht.
 */
@Composable
fun CupertinoAlertDialog(
    title: String,
    message: String?,
    actions: List<CupertinoAlert.Action>,
    onDismiss: () -> Unit,
    cancelLabel: String = stringResource(android.R.string.cancel),
    textField: CupertinoAlert.TextFieldSpec? = null,
) {
    val context = LocalContext.current
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    DisposableEffect(title, message, cancelLabel, actions.map { it.label.toString() }) {
        val dialog = CupertinoAlert(context).show(
            title,
            message,
            actions.map { action ->
                val onText = action.onText
                if (onText != null) {
                    CupertinoAlert.Action.withText(action.label, action.destructive) {
                        onText(it)
                        latestOnDismiss()
                    }
                } else {
                    CupertinoAlert.Action(action.label, action.destructive) {
                        action.onClick()
                        latestOnDismiss()
                    }
                }
            },
            cancelLabel,
            onCancel = { latestOnDismiss() },
            textField = textField,
        )
        onDispose { dialog.dismiss() }
    }
}

/**
 * Lage eines Compose-Elements auf dem Bildschirm, als Auslöser für das Popover von
 * [CupertinoActionSheet] (b3a754d4): [modifier] an das Element hängen, beim Tippen [bounds] mitgeben.
 */
class ScreenAnchor internal constructor(private val view: View) {
    var bounds: Rect? = null
        private set

    val modifier: Modifier = Modifier.onGloballyPositioned { coordinates ->
        // boundsInWindow ist fensterbezogen – Lage des Fensters auf dem Bildschirm dazurechnen
        val window = IntArray(2).also { view.rootView.getLocationOnScreen(it) }
        val r = coordinates.boundsInWindow()
        bounds = Rect(
            window[0] + r.left.toInt(),
            window[1] + r.top.toInt(),
            window[0] + r.right.toInt(),
            window[1] + r.bottom.toInt(),
        )
    }
}

@Composable
fun rememberScreenAnchor(): ScreenAnchor {
    val view = LocalView.current
    return remember(view) { ScreenAnchor(view) }
}
