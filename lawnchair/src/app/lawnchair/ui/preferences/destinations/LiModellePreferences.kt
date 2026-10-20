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

package app.lawnchair.ui.preferences.destinations

import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.LiCupertino
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import com.android.launcher3.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import li.modelle.LiModelle

/**
 * LiLaunch: KI-Modelle, die man selbst lädt (Olaf 20.10.2026). Datei irgendwo ablegen, hier über
 * die Dateiauswahl übernehmen, aus der Liste eines auswählen. Kein Internet, ab Werk leer.
 */
@Composable
fun LiModellePreferences(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val aufgabe = LiModelle.Aufgabe.FREISTELLEN
    var modelle by remember { mutableStateOf(emptyList<LiModelle.Modell>()) }
    var aktivId by remember { mutableStateOf<String?>(null) }
    var laedt by remember { mutableStateOf(false) }

    suspend fun neuLesen() = withContext(Dispatchers.IO) {
        val liste = LiModelle.liste(context, aufgabe)
        val aktiv = LiModelle.aktiv(context, aufgabe)?.id
        withContext(Dispatchers.Main) {
            modelle = liste
            aktivId = aktiv
        }
    }
    LaunchedEffect(Unit) { neuLesen() }

    val auswahl = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        laedt = true
        scope.launch {
            val ergebnis = withContext(Dispatchers.IO) { LiModelle.importieren(context, uri, aufgabe) }
            laedt = false
            val text = when (ergebnis) {
                is LiModelle.Ergebnis.Geladen -> if (ergebnis.schonVorhanden) {
                    context.getString(R.string.lilaunch_models_already, ergebnis.modell.name)
                } else {
                    null
                }
                LiModelle.Ergebnis.KeinModell -> context.getString(R.string.lilaunch_models_no_model)
                LiModelle.Ergebnis.PasstNicht -> context.getString(R.string.lilaunch_models_wrong_task)
                LiModelle.Ergebnis.NichtVerfuegbar -> context.getString(R.string.lilaunch_models_unavailable)
                is LiModelle.Ergebnis.Fehler -> context.getString(R.string.lilaunch_models_failed)
            }
            text?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
            neuLesen()
        }
    }

    PreferenceLayout(
        label = stringResource(id = R.string.lilaunch_models_label),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(
            heading = stringResource(id = R.string.lilaunch_models_cutout),
            description = stringResource(id = R.string.lilaunch_models_cutout_footer),
        ) {
            modelle.forEach { modell ->
                PreferenceTemplate(
                    title = { Text(text = modell.name) },
                    description = {
                        Text(
                            text = stringResource(
                                R.string.lilaunch_models_details,
                                Formatter.formatShortFileSize(context, modell.groesse),
                                modell.breite,
                                modell.hoehe,
                            ),
                        )
                    },
                    endWidget = if (modell.id == aktivId) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = stringResource(R.string.lilaunch_models_selected),
                                tint = LiCupertino.tint(),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        LiModelle.setzeAktiv(context, aufgabe, modell.id)
                        aktivId = modell.id
                    },
                )
            }
            ClickablePreference(
                label = stringResource(
                    id = if (laedt) R.string.lilaunch_models_checking else R.string.lilaunch_models_add,
                ),
                onClick = { if (!laedt) auswahl.launch(arrayOf("*/*")) },
            )
        }

        val aktiv = modelle.firstOrNull { it.id == aktivId }
        if (aktiv != null) {
            PreferenceGroup {
                ClickablePreference(
                    label = stringResource(id = R.string.lilaunch_models_remove),
                    confirmationText = stringResource(R.string.lilaunch_models_remove_confirm, aktiv.name),
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                LiModelle.entfernen(context, aktiv)
                                // Wie beim ersten Laden: bleibt eines übrig, ist es ausgewählt
                                LiModelle.liste(context, aufgabe).firstOrNull()?.let {
                                    LiModelle.setzeAktiv(context, aufgabe, it.id)
                                }
                            }
                            neuLesen()
                        }
                    },
                )
            }
        }
    }
}
