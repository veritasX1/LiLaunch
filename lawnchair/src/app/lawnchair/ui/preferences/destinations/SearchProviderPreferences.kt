package app.lawnchair.ui.preferences.destinations

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.preferences.getAdapter
import app.lawnchair.preferences2.preferenceManager2
import app.lawnchair.qsb.providers.QsbSearchProvider
import app.lawnchair.qsb.providers.QsbSearchProviderType
import app.lawnchair.ui.CupertinoAlert
import app.lawnchair.ui.preferences.components.controls.CheckmarkPreference
import app.lawnchair.ui.preferences.components.layout.ClickableIcon
import app.lawnchair.ui.preferences.components.layout.DividerColumn
import app.lawnchair.ui.preferences.components.layout.ExpandAndShrink
import app.lawnchair.ui.preferences.components.layout.PreferenceDivider
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import com.android.launcher3.R

@Composable
fun SearchProviderPreferences(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val adapter = preferenceManager2().hotseatQsbProvider.getAdapter()
    val forceWebsiteAdapter = preferenceManager2().hotseatQsbForceWebsite.getAdapter()

    PreferenceLayout(
        label = stringResource(R.string.search_provider),
        modifier = modifier,
    ) {
        PreferenceGroup(
            itemSpacing = 0.dp,
        ) {
            QsbSearchProvider.values().forEach { qsbSearchProvider ->
                val appInstalled = qsbSearchProvider.isDownloaded(context)
                val selected = adapter.state.value == qsbSearchProvider
                val hasAppAndWebsite = qsbSearchProvider.type == QsbSearchProviderType.APP_AND_WEBSITE
                val showDownloadButton = qsbSearchProvider.type == QsbSearchProviderType.APP && !appInstalled
                Column {
                    val title = stringResource(id = qsbSearchProvider.name)
                    ListItem(
                        title = title,
                        showDownloadButton = showDownloadButton,
                        enabled = qsbSearchProvider.type != QsbSearchProviderType.APP || appInstalled,
                        selected = selected,
                        onClick = { adapter.onChange(newValue = qsbSearchProvider) },
                        onDownloadClick = { qsbSearchProvider.launchOnAppMarket(context = context) },
                        onSponsorDisclaimerClick = fun() {
                            // LiLaunch (c9d8ee28 A1): Hinweis wie iOS mit „OK“ statt Material-Blatt
                            CupertinoAlert(context).show(
                                title,
                                context.getString(R.string.search_provider_sponsored_description, title),
                                emptyList(),
                                cancelLabel = context.getText(android.R.string.ok),
                            )
                        }.takeIf { qsbSearchProvider.sponsored },
                        description = if (showDownloadButton) {
                            stringResource(id = R.string.qsb_search_provider_app_required)
                        } else {
                            null
                        },
                    )
                    ExpandAndShrink(visible = selected && hasAppAndWebsite) {
                        Options(
                            appEnabled = appInstalled,
                            appSelected = !forceWebsiteAdapter.state.value && appInstalled,
                            onAppClick = { forceWebsiteAdapter.onChange(newValue = false) },
                            onAppDownloadClick = { qsbSearchProvider.launchOnAppMarket(context = context) },
                            onWebsiteClick = { forceWebsiteAdapter.onChange(newValue = true) },
                            showAppDownloadButton = !appInstalled,
                        )
                    }
                    Spacer(Modifier.height(ListItemDefaults.SegmentedGap))
                }
            }
        }
    }
}

@Composable
private fun ListItem(
    title: String,
    description: String?,
    showDownloadButton: Boolean,
    enabled: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onSponsorDisclaimerClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
    ) {
        // LiLaunch (c9d8ee28 A1): Häkchen rechts wie iOS-Listen statt Radioknopf vorn
        CheckmarkPreference(
            title = { Text(text = title) },
            selected = selected,
            enabled = enabled,
            description = if (description != null) {
                { Text(text = description) }
            } else {
                null
            },
            endWidget = {
                Row {
                    if (onSponsorDisclaimerClick != null) {
                        ClickableIcon(
                            painter = painterResource(id = R.drawable.ic_about),
                            onClick = onSponsorDisclaimerClick,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 4.dp),
                        )
                    }
                    if (showDownloadButton) {
                        ClickableIcon(
                            painter = painterResource(id = R.drawable.ic_download),
                            onClick = onDownloadClick,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 4.dp),
                        )
                    }
                }
            },
            onClick = if (enabled) onClick else null,
        )
    }
}

@Composable
private fun Options(
    appEnabled: Boolean,
    appSelected: Boolean,
    showAppDownloadButton: Boolean,
    onAppClick: () -> Unit,
    onAppDownloadClick: () -> Unit,
    onWebsiteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Linien beginnen beim Text der Unterwahl wie UIKit (c9d8ee28 A4): 16 + 40 + 16 = 72
    PreferenceDivider(startIndent = OPTION_TEXT_START - 16.dp)
    DividerColumn(
        modifier = modifier,
        startIndent = OPTION_TEXT_START,
    ) {
        // Unterwahl eingerückt wie die Trennlinien (40), Häkchen rechts
        CheckmarkPreference(
            title = { Text(stringResource(id = R.string.app_label)) },
            selected = appSelected,
            enabled = appEnabled,
            startWidget = { Spacer(Modifier.width(OPTION_INDENT)) },
            endWidget = {
                if (showAppDownloadButton) {
                    ClickableIcon(
                        painter = painterResource(R.drawable.ic_download),
                        onClick = onAppDownloadClick,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 4.dp),
                    )
                }
            },
            onClick = if (appEnabled) onAppClick else null,
        )
        CheckmarkPreference(
            title = { Text(text = stringResource(id = R.string.website_label)) },
            selected = !appSelected,
            startWidget = { Spacer(Modifier.width(OPTION_INDENT)) },
            onClick = onWebsiteClick,
        )
    }
}

private val OPTION_INDENT = 40.dp
private val OPTION_TEXT_START = 16.dp + OPTION_INDENT + 16.dp
