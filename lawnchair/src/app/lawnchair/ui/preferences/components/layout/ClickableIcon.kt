package app.lawnchair.ui.preferences.components.layout

import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import app.lawnchair.ui.preferences.components.LiCupertino
import com.android.launcher3.util.MSDLPlayerWrapper
import com.google.android.msdl.data.model.MSDLToken

@Composable
fun ClickableIcon(
    painter: Painter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = LocalContentColor.current,
) {
    val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(LocalContext.current)
    // LiLaunch (c9d8ee28 A3, ad026645): Symbole ohne eigene Fläche wie iOS – in der Kopfzeile ist die
    // Glasgruppe der Behälter, in Zeilen steht das Symbol frei (HIG Toolbars: keine Symbole mit Rahmen).
    // Seit c9d8ee28 ohne Materials IconButton (Welle, Formwechsel beim Drücken): randloser
    // CupertinoPlainButton, gesperrt in tertiärer Textfarbe
    CupertinoPlainButton(
        onClick = {
            mMSDLPlayerWrapper.playToken(MSDLToken.TAP_MEDIUM_EMPHASIS)
            onClick()
        },
        modifier = modifier,
        enabled = enabled,
    ) {
        val color by animateColorAsState(
            targetValue = if (enabled) tint else LiCupertino.tertiaryLabel(),
            label = "",
        )
        Icon(
            painter = painter,
            contentDescription = null,
            tint = color,
        )
    }
}

@Composable
fun ClickableIcon(
    imageVector: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = LocalContentColor.current,
) {
    ClickableIcon(
        painter = rememberVectorPainter(image = imageVector),
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        tint = tint,
    )
}
