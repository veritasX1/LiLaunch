/*
 * Copyright 2021, Lawnchair
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package app.lawnchair.ui.preferences.components.layout

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavBackStackEntry
import app.lawnchair.ui.preferences.LocalNavController
import app.lawnchair.ui.preferences.components.LiCupertino
import com.android.launcher3.R
import li.ui.LiNavigationLayout as LiUiNavigationLayout
import li.ui.LiNavigationState

/**
 * LiLaunch (c9d8ee28 A3, HIG Toolbars Regel 9): Kopfzeile wie iOS 26/27 statt Materials deckender
 * LargeTopAppBar. Die Kopfzeile selbst (Scroll-Kante, großer Titel, Glasknöpfe) liegt seit 63a7665a
 * in LiUI ([li.ui.LiNavigationLayout]) für alle Li-Apps; hier kommt nur dazu, was LiLaunch eigen
 * ist: Zurück über den OnBackPressedDispatcher, der Titel der vorigen Seite aus dem Navigationsstapel
 * für die Bedienungshilfe, Hell/Dunkel und Schrift aus dem Material-Thema, Symbolfarbe der Aktionen.
 * Auf großen Bildschirmen (zwei Spalten) kein großer Titel.
 */
@Composable
fun LiNavigationLayout(
    backArrowVisible: Boolean,
    label: String,
    isExpandedScreen: Boolean,
    state: LiNavigationState,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    header: (@Composable () -> Unit)? = null,
    content: @Composable (top: Dp) -> Unit,
) {
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    // iOS: Die Zurück-Taste nennt der Bedienungshilfe die vorige Seite (9af8e6e9, Kopfzeile)
    val entry = LocalLifecycleOwner.current as? NavBackStackEntry
    // Schon beim Aufbau eintragen: sonst kennt die Seite sich selbst noch nicht, findet keinen
    // Vorgänger und zeigt „Zurück“ (Michelle 0.2.112)
    remember(entry, label) { entry?.let { PageTitles.titles[it.id] = label } }
    DisposableEffect(entry) {
        if (entry == null) return@DisposableEffect onDispose { }
        // Seite verlässt den Stapel → Titel weg; im Stapel liegende Seiten sind nur gestoppt
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY) PageTitles.titles.remove(entry.id)
        }
        entry.lifecycle.addObserver(observer)
        onDispose { entry.lifecycle.removeObserver(observer) }
    }
    // Vorige Seite aus dem echten Navigationsstapel (Michelle 0.2.152: „Wiederherstellen“ nannte
    // „Sicherung erstellen“ – eine längst verlassene Seite, deren Titel nie entfernt wurde)
    // Nur innerhalb der Navigation fragen: ohne NavHost fehlt LocalNavController (wirft)
    val backLabel = if (entry != null) {
        val backStack by LocalNavController.current.currentBackStack.collectAsState()
        PageTitles.previous(entry.id, backStack.map { it.id })
    } else {
        null
    }
    val back = stringResource(R.string.lilaunch_back)
    val labelColor = LiCupertino.label()
    // Typ ausdrücklich, damit das Lambda () -> Unit ist und nicht () -> Unit? (onBackPressed über ?.)
    val onBack: (() -> Unit)? = if (backArrowVisible) {
        { backDispatcher?.onBackPressed() }
    } else {
        null
    }

    LiUiNavigationLayout(
        titel = label,
        state = state,
        modifier = modifier,
        grosserTitel = !isExpandedScreen,
        onZurueck = onBack,
        zurueckBeschreibung = backLabel?.let { "$back, $it" } ?: back,
        dunkel = LiCupertino.isDark(),
        hintergrund = LiCupertino.groupedBackground(),
        textStil = LocalTextStyle.current,
        // Material-Knöpfe der Aktionen nehmen ihre Symbolfarbe aus LocalContentColor
        aktionen = { CompositionLocalProvider(LocalContentColor provides labelColor) { actions() } },
        kopf = header,
        inhalt = content,
    )
}

/** Titel der Seiten im Stapel (Eintrags-Id → Titel), damit die Zurück-Taste die vorige Seite nennen kann. */
private object PageTitles {
    val titles = HashMap<String, String>()

    /**
     * Titel der nächsten Seite unter [id] im Navigationsstapel [stack] (unten → oben). Die
     * Einfügereihenfolge taugt nicht: Der DESTROYED-Beobachter ist beim Verlassen oft schon in
     * onDispose abgemeldet, dann bleibt der Titel stehen und galt als „vorige Seite“. Darum zählt
     * der Stapel, und Titel von Einträgen außerhalb des Stapels fliegen hier raus.
     */
    fun previous(id: String, stack: List<String>): String? {
        val i = stack.indexOf(id)
        if (i < 0) return null
        titles.keys.retainAll(stack.toSet())
        // Unter der Seite können Einträge ohne Titel liegen (Navigationsgraph), die überspringen
        return stack.subList(0, i).asReversed().firstNotNullOfOrNull { titles[it] }
    }
}

/**
 * LiLaunch (c9d8ee28, Michelle 0.2.143): Textknopf in der Kopfzeile wie iOS 27 („Fertig“ oben
 * rechts statt Materials „Anwenden“ unten) – Akzentfarbe, Semibold 17, 44 hoch, steht in der
 * Glaskapsel der Aktionen (LiGlasGruppe legt sie um den Text). Gesperrt in tertiärer Textfarbe.
 */
@Composable
fun BarTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    // Bestätigen betont (Semibold), „Abbrechen“ in Blättern Regular (HIG „Sheets“, Richard)
    bold: Boolean = true,
) {
    Text(
        text = text,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.43).sp,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        color = if (enabled) LiCupertino.tint() else LiCupertino.tertiaryLabel(),
        maxLines = 1,
        modifier = modifier
            .heightIn(min = 44.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .wrapContentHeight()
            .padding(horizontal = 16.dp),
    )
}
