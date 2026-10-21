package app.lawnchair.ui.preferences.components.layout

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.preferences.components.LiCupertino

@Composable
fun PreferenceDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 0.dp,
    endIndent: Dp = 0.dp,
) {
    // LiLaunch (c9d8ee28 A4): Separators/Opaque wie in den Gruppen statt Materials outlineVariant
    HorizontalDivider(
        modifier = modifier
            .padding(start = startIndent + 16.dp, end = endIndent + 16.dp),
        thickness = LiCupertino.separatorThickness(),
        color = LiCupertino.separator(),
    )
}
