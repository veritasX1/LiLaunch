package app.lawnchair.ui.preferences.components.reorderable

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.preferences.components.LiCupertino
import app.lawnchair.ui.preferences.components.layout.CupertinoReorderGrip
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import com.android.launcher3.R
import com.android.launcher3.util.MSDLPlayerWrapper
import com.google.android.msdl.data.model.MSDLToken
import li.ui.LiSchalter
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableListItemScope

@Composable
fun ReorderablePreferenceItem(
    isDragging: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // LiLaunch (c9d8ee28): wie eine iOS-Zelle beim Umsortieren – gleiche Zellenfarbe, beim Ziehen
    // gehoben mit weichem Schatten statt Materials getönter ElevatedCard. Schatten 8, Ecke 12: Annahme
    val shape = RoundedCornerShape(if (isDragging) 12.dp else 0.dp)
    Box(
        modifier = modifier
            .shadow(if (isDragging) 8.dp else 0.dp, shape)
            .clip(shape)
            .background(LiCupertino.cell()),
    ) {
        content()
    }
}

@Composable
fun ReorderableSwitchPreference(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    dragHandle: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    enabled: Boolean = true,
    description: String? = null,
) {
    val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(LocalContext.current)
    val wrappedOnCheckedChange: (Boolean) -> Unit = { newValue ->
        mMSDLPlayerWrapper.playToken(if (newValue) MSDLToken.SWITCH_ON else MSDLToken.SWITCH_OFF)
        onCheckedChange(newValue)
    }
    PreferenceTemplate(
        modifier = modifier.clickable(
            enabled = enabled,
            onClick = {
                wrappedOnCheckedChange(!checked)
            },
            interactionSource = interactionSource,
            // iOS hebt Zeilen mit Schalter beim Tippen nicht hervor (keine Welle)
            indication = null,
        ),
        contentModifier = Modifier
            .fillMaxHeight(),
        title = { Text(text = label) },
        description = description?.let { { Text(text = it) } },
        startWidget = {
            dragHandle()
        },
        endWidget = {
            // LiLaunch (9af8e6e9): LiUI-Schalter wie iOS, ohne Haken/Kreuz
            LiSchalter(
                an = checked,
                onAendern = wrappedOnCheckedChange,
                modifier = Modifier.padding(start = 12.dp, top = 6.5.dp, bottom = 6.5.dp),
                aktiv = enabled,
                dunkel = LiCupertino.isDark(),
            )
        },
        enabled = enabled,
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
        ),
    )
}

@Composable
fun ReorderableDragHandle(
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    isDraggable: Boolean = true,
) {
    // LiLaunch (c9d8ee28): Griff wie in iOS-Tabellen (drei Linien) statt Materials IconButton;
    // nicht verschiebbar → blass. Das Ziehen selbst hängt am Modifier (draggableHandle)
    val description = stringResource(R.string.lilaunch_drag_handle)
    CupertinoReorderGrip(
        modifier = modifier
            .alpha(if (isDraggable) 1f else 0.4f)
            .semantics { contentDescription = description },
    )
}

@Composable
fun ReorderableDragHandle(
    scope: ReorderableListItemScope,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    isDraggable: Boolean = true,
    onDragStart: () -> Unit = {},
    onDragStop: () -> Unit = {},
) {
    ObserveReorderHapticFeedback(interactionSource)

    ReorderableDragHandle(
        modifier = with(scope) {
            // LiLaunch (c9d8ee28): Griff zieht sofort wie in iOS-Tabellen, ohne langes Drücken
            modifier.draggableHandle(
                interactionSource = interactionSource,
                onDragStarted = {
                    onDragStart()
                },
                onDragStopped = {
                    onDragStop()
                },
            )
        },
        interactionSource = interactionSource,
        isDraggable = isDraggable,
    )
}

@Composable
fun ReorderableDragHandle(
    scope: ReorderableCollectionItemScope,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    isDraggable: Boolean = true,
    onDragStart: () -> Unit = {},
    onDragStop: () -> Unit = {},
) {
    ObserveReorderHapticFeedback(interactionSource)

    ReorderableDragHandle(
        modifier = with(scope) {
            // LiLaunch (c9d8ee28): Griff zieht sofort wie in iOS-Tabellen, ohne langes Drücken
            modifier.draggableHandle(
                interactionSource = interactionSource,
                onDragStarted = {
                    onDragStart()
                },
                onDragStopped = {
                    onDragStop()
                },
            )
        },
        interactionSource = interactionSource,
        isDraggable = isDraggable,
    )
}
