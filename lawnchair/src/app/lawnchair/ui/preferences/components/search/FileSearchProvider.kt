package app.lawnchair.ui.preferences.components.search

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lawnchair.preferences.getAdapter
import app.lawnchair.preferences.preferenceManager
import app.lawnchair.preferences2.preferenceManager2
import app.lawnchair.search.algorithms.engine.provider.FileSearchFolders
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.MainSwitchPreference
import app.lawnchair.ui.preferences.components.controls.SliderPreference
import app.lawnchair.ui.preferences.components.layout.ExpandAndShrink
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import com.android.launcher3.R

// LiLaunch: Statt Zugriff auf alle Dateien oder Medien wählt man die Ordner selbst über die Systemauswahl.
// Durchsucht wird nur das Gewählte; jede Freigabe lässt sich hier zurücknehmen.
@Composable
fun FileSearchProvider(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs = preferenceManager()
    val prefs2 = preferenceManager2()
    val mainAdapter = prefs.searchResultFilesToggle.getAdapter()
    val folders by FileSearchFolders.folders.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { FileSearchFolders.refresh(context) }
    LifecycleResumeEffect(Unit) {
        FileSearchFolders.refresh(context)
        onPauseOrDispose {}
    }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            FileSearchFolders.add(context, uri)
            mainAdapter.onChange(true)
        }
    }

    MainSwitchPreference(
        checked = mainAdapter.state.value && folders.isNotEmpty(),
        onCheckedChange = mainAdapter::onChange,
        label = stringResource(R.string.search_pref_result_files_title),
        enabled = folders.isNotEmpty(),
        modifier = modifier,
    )
    PreferenceGroup(
        heading = stringResource(R.string.lilaunch_file_search_folders),
        description = stringResource(R.string.lilaunch_file_search_folders_description),
    ) {
        folders.forEach { uri ->
            val label = remember(uri) { FileSearchFolders.label(context, uri) }
            ClickablePreference(
                label = label,
                subtitle = stringResource(R.string.lilaunch_file_search_folder_remove_hint),
                confirmationText = stringResource(R.string.lilaunch_file_search_folder_remove_confirm, label),
                onClick = {
                    FileSearchFolders.remove(context, uri)
                    if (FileSearchFolders.folders.value.isEmpty()) mainAdapter.onChange(false)
                },
            )
        }
        ClickablePreference(
            label = stringResource(R.string.lilaunch_file_search_folder_add),
            onClick = { pickFolder.launch(null) },
        )
    }

    ExpandAndShrink(folders.isNotEmpty()) {
        PreferenceGroup {
            SliderPreference(
                label = stringResource(id = R.string.max_file_result_count_title),
                adapter = prefs2.maxFileResultCount.getAdapter(),
                step = 1,
                valueRange = 3..10,
            )
        }
    }
}
