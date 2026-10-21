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

import android.content.Context
import android.graphics.Rect
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.CupertinoActionSheet
import app.lawnchair.ui.CupertinoAlert
import app.lawnchair.ui.rememberScreenAnchor
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.LiCupertino
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import com.android.launcher3.R
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import li.modelle.LiModelle

/**
 * LiLaunch: KI-Modelle, die man selbst lädt (Olaf 20.10.2026). Datei irgendwo ablegen, hier über
 * die Dateiauswahl übernehmen, aus der Liste eines auswählen. Kein Internet, ab Werk leer.
 * Nach HIG wie eine iOS-Auswahlliste: Häkchen, blaue Aktionszeile, Löschen per Wischen nach links,
 * Meldungen als Hinweisbox (Michelle 0.2.93).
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
            // iOS meldet so etwas mit einer Hinweisbox und „OK“, nicht mit einem Toast
            text?.let { meldung(context, it) }
            neuLesen()
        }
    }

    // Popover an der roten Taste „Löschen“ wie iOS 26/27 (b3a754d4)
    fun loeschen(modell: LiModelle.Modell, anker: Rect?) {
        CupertinoActionSheet(context).show(
            context.getString(R.string.lilaunch_models_remove_confirm, modell.name),
            listOf(
                CupertinoAlert.Action(context.getText(R.string.lilaunch_models_remove), destructive = true) {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            LiModelle.entfernen(context, modell)
                            // Wie beim ersten Laden: war es ausgewählt und bleibt eines übrig, ist das ausgewählt
                            if (LiModelle.aktiv(context, aufgabe) == null) {
                                LiModelle.liste(context, aufgabe).firstOrNull()?.let {
                                    LiModelle.setzeAktiv(context, aufgabe, it.id)
                                }
                            }
                        }
                        neuLesen()
                    }
                },
            ),
            anchorOnScreen = anker,
        )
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
                ModellZeile(
                    modell = modell,
                    ausgewaehlt = modell.id == aktivId,
                    onAuswaehlen = {
                        LiModelle.setzeAktiv(context, aufgabe, modell.id)
                        aktivId = modell.id
                    },
                    onLoeschen = { anker -> loeschen(modell, anker) },
                )
            }
            PreferenceTemplate(
                title = {
                    Text(
                        text = stringResource(
                            id = if (laedt) R.string.lilaunch_models_checking else R.string.lilaunch_models_add,
                        ),
                        color = if (laedt) LiCupertino.secondaryLabel() else LiCupertino.tint(),
                    )
                },
                onClick = { if (!laedt) auswahl.launch(arrayOf("*/*")) },
            )
        }
    }
}

/** Hinweisbox mit nur „OK“ (CupertinoAlert ohne weitere Aktion). */
private fun meldung(context: Context, text: CharSequence) {
    CupertinoAlert(context).show(text, null, emptyList(), cancelLabel = context.getText(android.R.string.ok))
}

/** Breite der roten Taste „Löschen“ hinter der Zeile, wie die Wischaktion in iOS-Listen. */
private val LoeschenBreite = 80.dp

/**
 * Eine Modellzeile: Tippen wählt aus (Häkchen), Wischen nach links legt „Löschen“ frei. Für
 * Bedienungshilfen meldet die Zeile selbst „ausgewählt“ und bietet „Löschen“ als Aktion an.
 */
@Composable
private fun ModellZeile(
    modell: LiModelle.Modell,
    ausgewaehlt: Boolean,
    onAuswaehlen: () -> Unit,
    onLoeschen: (Rect?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val maxPx = with(LocalDensity.current) { LoeschenBreite.toPx() }
    val versatz = remember { Animatable(0f) }
    val loeschenText = stringResource(R.string.lilaunch_models_delete)
    val anker = rememberScreenAnchor()

    fun schliessen() = scope.launch { versatz.animateTo(0f) }

    Box(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(LoeschenBreite)
                .then(anker.modifier)
                .background(LiCupertino.destructive())
                .clickable {
                    schliessen()
                    onLoeschen(anker.bounds)
                },
        ) {
            Text(text = loeschenText, color = Color.White)
        }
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
            endWidget = if (ausgewaehlt) {
                {
                    // Der Zustand steht an der Zeile (semantics.selected), das Häkchen ist nur Bild
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = LiCupertino.tint(),
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                null
            },
            onClick = {
                if (versatz.value != 0f) schliessen() else onAuswaehlen()
            },
            modifier = Modifier
                .offset { IntOffset(versatz.value.roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        scope.launch { versatz.snapTo((versatz.value + delta).coerceIn(-maxPx, 0f)) }
                    },
                    onDragStopped = { tempo ->
                        val offen = versatz.value < -maxPx / 2 || tempo < -1000f
                        versatz.animateTo(if (offen) -maxPx else 0f)
                    },
                )
                .semantics {
                    selected = ausgewaehlt
                    customActions = listOf(
                        CustomAccessibilityAction(loeschenText) {
                            onLoeschen(anker.bounds)
                            true
                        },
                    )
                },
        )
    }
}
