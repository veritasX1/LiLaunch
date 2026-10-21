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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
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
