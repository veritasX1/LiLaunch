package app.lawnchair.ui.preferences.components

import android.Manifest
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.lawnchair.ui.CupertinoAlert
import app.lawnchair.ui.CupertinoAlertDialog
import app.lawnchair.ui.util.isPlayStoreFlavor
import app.lawnchair.util.openAppPermissionSettings
import app.lawnchair.util.requestManageAllFilesAccessPermission
import com.android.launcher3.R
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.google.accompanist.permissions.rememberPermissionState
import com.google.accompanist.permissions.shouldShowRationale

/**
 * A dialog that requests a permission.
 *
 * @param title The title of the dialog.
 * @param text The text of the dialog.
 * @param isPermanentlyDenied Whether the permission is permanently denied.
 * @param onConfirm Called when the user confirms the dialog.
 * @param onDismiss Called when the dialog is dismissed.
 * @param onGoToSettings Called when the user clicks the "Go to settings" button.
 * @param modifier The modifier to be applied to the dialog.
 */
@Composable
fun PermissionDialog(
    title: String,
    text: String,
    isPermanentlyDenied: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onGoToSettings: () -> Unit,
    @Suppress("UNUSED_PARAMETER") modifier: Modifier = Modifier,
) {
    // LiLaunch (c9d8ee28 A1): Hinweis wie iOS statt Material-AlertDialog, „Abbrechen“ vorn
    val label = stringResource(
        if (isPermanentlyDenied) R.string.open_permission_settings else R.string.grant_requested_permissions,
    )
    CupertinoAlertDialog(
        title = title,
        message = text,
        actions = listOf(
            CupertinoAlert.Action(label) {
                if (isPermanentlyDenied) onGoToSettings() else onConfirm()
            },
        ),
        onDismiss = onDismiss,
    )
}

/**
 * A dialog that requests wallpaper access permission.
 *
 * @param onDismiss Called when the dialog is dismissed.
 * @param modifier The modifier to be applied to the dialog.
 * @param onPermissionRequest Called when a permission request is initiated.
 */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun WallpaperAccessPermissionDialog(
    managedFilesChecked: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onPermissionRequest: () -> Unit = {},
) {
    val context = LocalContext.current

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        if (isPlayStoreFlavor()) {
            // LiLaunch (A1, c9d8ee28): Hinweis wie iOS statt Material-AlertDialog, nur „OK“
            CupertinoAlertDialog(
                title = stringResource(R.string.manage_storage_access_denied_title),
                message = stringResource(
                    R.string.manage_storage_access_denied_description,
                    stringResource(id = R.string.derived_app_name),
                ),
                actions = emptyList(),
                onDismiss = onDismiss,
                cancelLabel = stringResource(android.R.string.ok),
            )
        } else {
            val latestOnDismiss by rememberUpdatedState(onDismiss)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val mediaPermission = rememberMultiplePermissionsState(
                    listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO),
                )

                // LiLaunch (A1, c9d8ee28): Hinweis wie iOS statt AlertDialog mit zwei Haken-Zeilen.
                // Er bietet den nächsten fehlenden Schritt an (erst „Alle Dateien“, dann „Fotos und
                // Videos“); nach der Rückkehr aus den Systemeinstellungen fragt die Seite neu
                val stepLabel = stringResource(
                    if (!managedFilesChecked) R.string.permission_label_manage_all_files else R.string.permission_label_read_photos_videos,
                )
                CupertinoAlertDialog(
                    title = stringResource(R.string.permission_desc_wallpaper_multiple),
                    message = stringResource(
                        R.string.permission_desc_wallpaper_multiple_desc,
                        stringResource(id = R.string.derived_app_name),
                    ),
                    actions = listOf(
                        CupertinoAlert.Action(stepLabel) {
                            onPermissionRequest()
                            if (!managedFilesChecked) {
                                context.requestManageAllFilesAccessPermission()
                            } else if (mediaPermission.shouldShowRationale) {
                                context.openAppPermissionSettings()
                            } else {
                                mediaPermission.launchMultiplePermissionRequest()
                            }
                        },
                    ),
                    onDismiss = onDismiss,
                )

                LaunchedEffect(managedFilesChecked, mediaPermission.allPermissionsGranted) {
                    if (managedFilesChecked && mediaPermission.allPermissionsGranted) {
                        latestOnDismiss()
                    }
                }
            } else {
                PermissionDialog(
                    title = stringResource(R.string.permissions_manage_storage),
                    modifier = modifier,
                    text = stringResource(
                        R.string.permission_desc_wallpaper_base,
                        stringResource(id = R.string.derived_app_name),
                        stringResource(R.string.permission_desc_ending_manage_all_files),
                    ),
                    isPermanentlyDenied = true,
                    onConfirm = {},
                    onDismiss = onDismiss,
                    onGoToSettings = {
                        context.requestManageAllFilesAccessPermission()
                    },
                )
                LaunchedEffect(managedFilesChecked) {
                    if (managedFilesChecked) {
                        latestOnDismiss()
                    }
                }
            }
        }
    } else {
        val permission = rememberPermissionState(Manifest.permission.READ_EXTERNAL_STORAGE)

        PermissionDialog(
            title = stringResource(R.string.permissions_external_storage),
            modifier = modifier,
            text = stringResource(
                R.string.permission_desc_wallpaper_base,
                stringResource(id = R.string.derived_app_name),
                stringResource(R.string.permission_desc_ending_read_all_files),
            ),
            isPermanentlyDenied = permission.status.shouldShowRationale,
            onConfirm = {
                onPermissionRequest()
                permission.launchPermissionRequest()
            },
            onDismiss = onDismiss,
            onGoToSettings = { context.openAppPermissionSettings() },
        )
    }
}
