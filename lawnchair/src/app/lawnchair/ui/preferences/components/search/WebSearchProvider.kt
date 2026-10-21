package app.lawnchair.ui.preferences.components.search

import android.text.InputType
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.lawnchair.preferences.PreferenceAdapter
import app.lawnchair.search.algorithms.engine.provider.web.WebSearchProvider
import app.lawnchair.ui.CupertinoAlert
import app.lawnchair.ui.CupertinoAlertDialog
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import app.lawnchair.ui.preferences.components.layout.DividerColumn
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import com.android.launcher3.R

@Composable
fun WebSearchProvider(
    adapter: PreferenceAdapter<WebSearchProvider>,
    nameAdapter: PreferenceAdapter<String>,
    urlAdapter: PreferenceAdapter<String>,
    suggestionsUrlAdapter: PreferenceAdapter<String>,
    modifier: Modifier = Modifier,
) {
    val entries = remember {
        WebSearchProvider.values().map { mode ->
            ListPreferenceEntry(
                value = mode,
                label = { stringResource(id = mode.label) },
            )
        }
    }

    DividerColumn(modifier) {
        ListPreference(
            adapter = adapter,
            entries = entries,
            label = stringResource(R.string.allapps_web_suggestion_provider_label),
        )
        if (adapter.state.value == WebSearchProvider.fromString("custom")) {
            SearchPopupPreference(
                title = stringResource(R.string.custom_search_label),
                initialValue = nameAdapter.state.value,
                placeholder = stringResource(R.string.custom),
                onConfirm = nameAdapter::onChange,
                isErrorCheck = { it.isEmpty() },
            )
            SearchPopupPreference(
                title = stringResource(R.string.custom_search_url),
                initialValue = urlAdapter.state.value,
                placeholder = stringResource(R.string.custom_search_input_placeholder),
                hint = stringResource(R.string.custom_search_input_hint),
                onConfirm = urlAdapter::onChange,
                modifier = Modifier,
            )
            SearchPopupPreference(
                title = stringResource(R.string.custom_search_suggestions_url),
                initialValue = suggestionsUrlAdapter.state.value,
                placeholder = stringResource(R.string.custom_search_input_placeholder),
                hint = stringResource(R.string.custom_search_suggestions_hint),
                onConfirm = suggestionsUrlAdapter::onChange,
                modifier = Modifier,
            )
        }
    }
}

@Composable
fun SearchPopupPreference(
    title: String,
    initialValue: String,
    placeholder: String,
    onConfirm: (String) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    isErrorCheck: (String) -> Boolean = { it.isEmpty() || !it.contains("%s") },
) {
    var showPopup by remember { mutableStateOf(false) }

    if (showPopup) {
        // LiLaunch (c9d8ee28 A1): Hinweis mit Textfeld wie iOS statt Material-AlertDialog; „OK“
        // bleibt grau, solange die Adresse ungültig ist (vorher nur rot markiert)
        CupertinoAlertDialog(
            title = title,
            message = hint,
            actions = listOf(CupertinoAlert.Action.withText(stringResource(id = android.R.string.ok), onText = onConfirm)),
            onDismiss = { showPopup = false },
            textField = CupertinoAlert.TextFieldSpec(
                initial = initialValue,
                hint = placeholder,
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
                isValid = { !isErrorCheck(it) },
            ),
        )
    }

    PreferenceTemplate(
        modifier = modifier,
        onClick = {
            showPopup = true
        },
        contentModifier = Modifier
            .fillMaxHeight(),
        title = { Text(text = title) },
        description = if (initialValue.isNotEmpty()) {
            { Text(initialValue) }
        } else {
            null
        },
    )
}
