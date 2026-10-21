package app.lawnchair.ui.preferences.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Launch
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.lawnchair.preferences2.asState
import app.lawnchair.ui.preferences.components.layout.CupertinoSwipeToDelete
import app.lawnchair.ui.preferences.components.layout.ExpandAndShrink
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.lawnchair.ui.preferences.data.liveinfo.liveInformationManager
import app.lawnchair.ui.preferences.data.liveinfo.model.Announcement
import app.lawnchair.ui.util.addIf
import com.android.launcher3.R
import com.android.launcher3.util.MSDLPlayerWrapper
import com.google.android.msdl.data.model.MSDLToken
import kotlinx.coroutines.launch

@Composable
fun AnnouncementPreference() {
    val liveInformationManager = liveInformationManager()

    val coroutineScope = rememberCoroutineScope()
    val enabled by liveInformationManager.enabled.asState()
    val showAnnouncements by liveInformationManager.showAnnouncements.asState()
    val dismissedAnnouncementIds by liveInformationManager.dismissedAnnouncementIds.asState()
    val liveInformation by liveInformationManager.liveInformation.asState()

    val announcements = remember(liveInformation, dismissedAnnouncementIds) {
        liveInformation.announcements.filter { it.id !in dismissedAnnouncementIds }
    }

    if (enabled && showAnnouncements) {
        AnnouncementPreference(
            announcements = announcements,
            onDismiss = { announcement ->
                val dismissed = dismissedAnnouncementIds.toMutableSet().apply { add(announcement.id) }
                coroutineScope.launch { liveInformationManager.dismissedAnnouncementIds.set(dismissed) }
            },
        )
    }
}

@Composable
fun AnnouncementPreference(
    announcements: List<Announcement>,
    onDismiss: (Announcement) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 1. Add animateContentSize with a spring spec to the Column
    // This makes the list "spring" into place when an item is removed.
    Column(
        modifier = modifier.animateContentSize(
            animationSpec = spring(
                stiffness = Spring.StiffnessMediumLow,
                dampingRatio = Spring.DampingRatioLowBouncy,
            ),
        ),
    ) {
        announcements.forEachIndexed { index, announcement ->
            var dismissed by rememberSaveable { mutableStateOf(false) }
            val visible = announcement.shouldBeVisible && !dismissed

            AnnouncementItem(visible, announcement) {
                onDismiss(announcement)
                dismissed = true
            }
            if (index != announcements.lastIndex && visible) {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun AnnouncementItem(
    visible: Boolean,
    announcement: Announcement,
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
) {
    ExpandAndShrink(
        modifier = modifier,
        visible = visible,
    ) {
        AnnouncementItemContent(
            text = announcement.text,
            url = announcement.url,
            icon = announcement.iconVector,
            onClose = onClose,
        )
    }
}

@Composable
private fun AnnouncementItemContent(
    text: String,
    url: String?,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
) {
    // LiLaunch (c9d8ee28): Wegwischen wie in iOS-Listen (nach links, rote Aktion „Löschen“) statt
    // Materials SwipeToDismissBox nach rechts; Karte in Zellenfarbe mit Gruppenecke (Kit 27)
    CupertinoSwipeToDelete(
        deleteLabel = stringResource(R.string.action_delete),
        onDelete = onClose,
        shape = RoundedCornerShape(LiCupertino.GroupRadius),
        modifier = modifier.padding(horizontal = LiCupertino.GroupInset),
    ) {
        Box(Modifier.background(LiCupertino.cell())) {
            AnnouncementPreferenceItemContent(
                text = text,
                url = url,
                icon = icon,
            )
        }
    }
}


@Composable
private fun AnnouncementPreferenceItemContent(
    text: String,
    url: String?,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hasLink = !url.isNullOrBlank()
    val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(context)

    PreferenceTemplate(
        modifier = modifier.fillMaxWidth(),
        onClick = {
            if (hasLink) {
                mMSDLPlayerWrapper.playToken(MSDLToken.TAP_LOW_EMPHASIS)
                val webpage = url.toUri()
                val intent = Intent(Intent.ACTION_VIEW, webpage)
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                }
            }
        },
        title = {
            CompositionLocalProvider(
                LocalContentColor provides LiCupertino.tint(),
                // iOS: Fließtext 17 (Body) statt Materials bodyMedium
                LocalTextStyle provides LocalTextStyle.current.copy(fontSize = LiCupertino.TitleSize),
            ) {
                Text(
                    modifier = Modifier.fillMaxWidth(),
                    text = text,
                    textAlign = TextAlign.Center,
                )
            }
        },
        startWidget = {
            Icon(
                imageVector = icon,
                tint = LiCupertino.tint(),
                contentDescription = null,
            )
        },
        endWidget = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                if (hasLink) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Launch,
                        tint = LiCupertino.tint(),
                        contentDescription = null,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))
            }
        },
    )
}

@Preview
@Composable
private fun InfoPreferenceWithoutLinkPreview() {
    AnnouncementPreferenceItemContent(
        text = "Very important announcement ",
        url = "",
        icon = Icons.Rounded.NewReleases,
    )
}

@Preview
@Composable
private fun InfoPreferenceWithLinkPreview() {
    AnnouncementPreferenceItemContent(
        text = "Very important announcement with a very important link",
        url = "https://lawnchair.app/",
        icon = Icons.Rounded.NewReleases,
    )
}
