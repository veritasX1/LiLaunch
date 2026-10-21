package app.lawnchair.ui.preferences.destinations

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.lawnchair.data.folder.FolderEntry
import app.lawnchair.data.folder.model.FolderViewModel
import app.lawnchair.preferences.getAdapter
import app.lawnchair.preferences.preferenceManager
import app.lawnchair.ui.CupertinoAlert
import app.lawnchair.ui.preferences.LocalNavController
import app.lawnchair.ui.preferences.components.LiCupertino
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.BarTextAction
import app.lawnchair.ui.preferences.components.layout.CupertinoPlainButton
import app.lawnchair.ui.preferences.components.layout.LoadingScreen
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.lawnchair.ui.preferences.components.reorderable.ReorderableDragHandle
import app.lawnchair.ui.preferences.components.reorderable.ReorderablePreferenceGroup
import app.lawnchair.ui.preferences.navigation.AppDrawerAppListToFolder
import app.lawnchair.ui.preferences.navigation.AppDrawerFolder
import app.lawnchair.ui.util.bottomSheetHandler
import com.android.launcher3.R
import com.android.launcher3.util.MSDLPlayerWrapper
import com.google.android.msdl.data.model.MSDLToken
import li.ui.LiDetailWert

@Composable
fun AppDrawerFolderPreferenceItem(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(context)
    val navController = LocalNavController.current

    PreferenceGroup(
        modifier = modifier,
    ) {
        ClickablePreference(
            label = stringResource(R.string.app_drawer_folder),
            modifier = Modifier,
            hapticToken = null,
            onClick = {
                mMSDLPlayerWrapper.playToken(MSDLToken.TAP_HIGH_EMPHASIS)
                navController.navigate(route = AppDrawerFolder)
            },
        )
    }
}

@Composable
fun AppDrawerFoldersPreference(
    modifier: Modifier = Modifier,
    viewModel: FolderViewModel = viewModel(),
) {
    val navController = LocalNavController.current
    val folders by viewModel.folders.collectAsStateWithLifecycle()

    AppDrawerFoldersPreference(
        modifier = modifier,
        folders = folders,
        onCreateFolder = { label ->
            viewModel.createFolder(label)
        },
        onEditFolderItems = {
            navController.navigate(AppDrawerAppListToFolder(it))
        },
        onRenameFolder = { folderId, newTitle ->
            viewModel.renameFolder(folderId, newTitle)
        },
        onDeleteFolder = {
            viewModel.deleteFolder(it.id)
        },
        onOrderChange = {
            viewModel.updateFolderOrder(it)
        },
    )
}

@Composable
fun AppDrawerFoldersPreference(
    folders: List<FolderEntry>?,
    onCreateFolder: (String) -> Unit,
    onEditFolderItems: (Int) -> Unit,
    onRenameFolder: (Int, String) -> Unit,
    onDeleteFolder: (FolderEntry) -> Unit,
    onOrderChange: (List<Int>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(context)
    val bottomSheetHandler = bottomSheetHandler
    val prefs = preferenceManager()

    val sortedDisplayList = folders ?: emptyList()

    LoadingScreen(
        isLoading = folders == null,
        modifier = modifier.fillMaxWidth(),
    ) {
        PreferenceLayout(
            label = stringResource(id = R.string.app_drawer_folder),
            backArrowVisible = true,
        ) {
            PreferenceGroup(
                heading = stringResource(R.string.settings),
            ) {
                SwitchPreference(
                    adapter = prefs.folderApps.getAdapter(),
                    label = stringResource(id = R.string.apps_in_folder_label),
                    description = stringResource(id = R.string.apps_in_folder_description),
                )
            }
            PreferenceGroup(heading = stringResource(R.string.folders_label)) {
                PreferenceTemplate(
                    title = {
                        Text(
                            text = stringResource(R.string.add_folder),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    startWidget = {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                    },
                    onClick = {
                        mMSDLPlayerWrapper.playToken(MSDLToken.TAP_MEDIUM_EMPHASIS)
                        bottomSheetHandler.show {
                            FolderEditSheet(
                                folderId = 0,
                                initialTitle = stringResource(R.string.my_folder_label),
                                itemCount = 0,
                                onRename = { _, title -> onCreateFolder(title) },
                                onNavigate = {},
                                onDismiss = {
                                    bottomSheetHandler.hide()
                                },
                                hideAppPicker = true,
                            )
                        }
                    },
                )
            }
            ReorderablePreferenceGroup(
                label = null,
                items = sortedDisplayList,
                defaultList = sortedDisplayList,
                onOrderChange = { updatedFolders ->
                    onOrderChange(updatedFolders.map { it.id })
                },
            ) { folderEntry, _, _ ->
                val interactionSource = remember { MutableInteractionSource() }
                FolderItem(
                    folderEntry = folderEntry,
                    onItemClick = {
                        mMSDLPlayerWrapper.playToken(MSDLToken.TAP_MEDIUM_EMPHASIS)
                        bottomSheetHandler.show {
                            FolderEditSheet(
                                folderId = folderEntry.id,
                                initialTitle = folderEntry.title,
                                itemCount = folderEntry.itemComponentKeys.size,
                                onRename = onRenameFolder,
                                onNavigate = {
                                    onEditFolderItems(it)
                                    bottomSheetHandler.hide()
                                },
                                onDismiss = {
                                    bottomSheetHandler.hide()
                                },
                            )
                        }
                    },
                    onItemDelete = { folderToDelete ->
                        // LiLaunch (Michelle 0.2.148): Löschen nur nach Rückfrage wie iOS, Aktion rot
                        CupertinoAlert(context).show(
                            context.getString(R.string.lilaunch_delete_folder_title, folderToDelete.title),
                            context.getString(R.string.lilaunch_delete_folder_message),
                            listOf(
                                CupertinoAlert.Action(context.getText(R.string.action_delete), destructive = true) {
                                    mMSDLPlayerWrapper.playToken(MSDLToken.SUCCESS)
                                    onDeleteFolder(folderToDelete)
                                },
                            ),
                        )
                    },
                    dragIndicator = {
                        ReorderableDragHandle(
                            interactionSource = interactionSource,
                            scope = this,
                        )
                    },
                    interactionSource = interactionSource,
                )
            }
        }
    }
}

/**
 * LiLaunch (A1, c9d8ee28): Blatt wie iOS (HIG „Sheets“, Kit 27 C.4) – Kopf „Abbrechen“ | Titel |
 * „Fertig“, der Name als Textfeldzeile, „Apps verwalten“ als Zeile mit Anzahl und Chevron; statt
 * Materials umrandetem Feld und Knöpfen unten.
 */
@Composable
fun FolderEditSheet(
    folderId: Int,
    initialTitle: String,
    itemCount: Int,
    onRename: (Int, String) -> Unit,
    onNavigate: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hideAppPicker: Boolean = false,
) {
    val resources = LocalResources.current
    // Neuer Ordner: Vorschlag ganz markiert, Tippen ersetzt ihn (Michelle 0.2.149: „TestordnerMein Ordner“)
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(initialTitle, TextRange(if (folderId == 0) 0 else initialTitle.length, initialTitle.length)))
    }
    val canSave = textFieldValue.text.isNotBlank()
    val save = {
        onRename(folderId, textFieldValue.text)
        onDismiss()
    }

    // Wie iOS: Namensfeld hat beim Öffnen den Fokus, die Tastatur erscheint (Michelle 0.2.147)
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { nameFocus.requestFocus() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .padding(bottom = 16.dp),
    ) {
        // Knopfzeile des Blatts (Kit: 44 hoch, Text ab 16 vom Rand)
        Box(Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
            BarTextAction(
                text = stringResource(android.R.string.cancel),
                onClick = onDismiss,
                bold = false,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            Text(
                text = stringResource(if (hideAppPicker) R.string.add_folder else R.string.edit_folder),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = LiCupertino.label(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 96.dp)
                    .semantics { heading() },
            )
            BarTextAction(
                text = stringResource(R.string.lilaunch_jiggle_done),
                onClick = save,
                enabled = canSave,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
        PreferenceGroup {
            // Textfeldzeile wie in den iOS-Einstellungen: ohne Rahmen, Platzhalter grau
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(LiCupertino.cell())
                    .heightIn(min = LiCupertino.RowMinHeight)
                    .padding(horizontal = 16.dp),
            ) {
                val style = LocalTextStyle.current.copy(fontSize = LiCupertino.TitleSize, color = LiCupertino.label())
                if (textFieldValue.text.isEmpty()) {
                    Text(
                        text = stringResource(id = R.string.label),
                        style = style.copy(color = LiCupertino.tertiaryLabel()),
                    )
                }
                BasicTextField(
                    value = textFieldValue,
                    onValueChange = { textFieldValue = it },
                    singleLine = true,
                    textStyle = style,
                    cursorBrush = SolidColor(LiCupertino.tint()),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (canSave) save() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),
                )
            }
        }
        if (!hideAppPicker) {
            PreferenceGroup {
                PreferenceTemplate(
                    title = { Text(text = stringResource(R.string.lilaunch_manage_apps)) },
                    endWidget = {
                        LiDetailWert(
                            text = resources.getQuantityString(R.plurals.apps_count, itemCount, itemCount),
                            dunkel = LiCupertino.isDark(),
                        )
                    },
                    onClick = { onNavigate(folderId) },
                )
            }
        }
    }
}

@Composable
fun FolderItem(
    folderEntry: FolderEntry,
    onItemClick: (FolderEntry) -> Unit,
    onItemDelete: (FolderEntry) -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    dragIndicator: @Composable () -> Unit,
) {
    val resources = LocalResources.current
    PreferenceTemplate(
        title = {
            Text(
                text = folderEntry.title,
            )
        },
        modifier = modifier,
        description = {
            Text(
                text = resources.getQuantityString(
                    R.plurals.apps_count,
                    folderEntry.itemComponentKeys.size,
                    folderEntry.itemComponentKeys.size,
                ),
            )
        },
        startWidget = {
            dragIndicator()
        },
        endWidget = {
            Row {
                // LiLaunch (c9d8ee28): randloser Knopf statt Materials IconButton (Welle, Formwechsel)
                CupertinoPlainButton(
                    onClick = {
                        onItemDelete(folderEntry)
                    },
                    contentDescription = stringResource(R.string.action_delete),
                ) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = colorResource(R.color.lilaunch_dialog_destructive),
                    )
                }
            }
        },
        onClick = {
            onItemClick(folderEntry)
        },
        interactionSource = interactionSource,
    )
}
