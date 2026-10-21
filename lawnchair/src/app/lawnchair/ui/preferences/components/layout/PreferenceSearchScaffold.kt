package app.lawnchair.ui.preferences.components.layout

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import app.lawnchair.ui.preferences.components.LiCupertino
import com.android.launcher3.R
import li.ui.LiSearchField
import li.ui.rememberLiNavigationState

/**
 * LiLaunch (c9d8ee28 A3): Seite mit Suche wie die iOS-Einstellungen – Kopfzeile mit Scroll-Kante
 * ([LiNavigationLayout]) und darunter das Suchfeld, das mit dem großen Titel wegscrollt.
 */
@Composable
fun PreferenceSearchScaffold(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    isExpandedScreen: Boolean,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val state = rememberLiNavigationState()
    val direction = LocalLayoutDirection.current
    Scaffold(
        modifier = modifier.nestedScroll(state.nestedScrollConnection),
        bottomBar = { BottomSpacer() },
        containerColor = LiCupertino.groupedBackground(),
    ) { padding ->
        LiNavigationLayout(
            backArrowVisible = true,
            label = label,
            isExpandedScreen = isExpandedScreen,
            state = state,
            actions = actions,
            // Suchfeld aus LiUI (63a7665a), Texte aus LiLaunch
            header = {
                LiSearchField(
                    wert = value,
                    onWert = onValueChange,
                    leerenText = stringResource(R.string.action_delete),
                    abbrechenText = stringResource(android.R.string.cancel),
                    platzhalter = placeholder,
                    dunkel = LiCupertino.isDark(),
                )
            },
        ) { top ->
            content(
                PaddingValues(
                    start = padding.calculateStartPadding(direction),
                    top = top,
                    end = padding.calculateEndPadding(direction),
                    bottom = padding.calculateBottomPadding(),
                ),
            )
        }
    }
}
