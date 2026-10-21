package app.lawnchair.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.preferences.components.LiCupertino
import com.android.launcher3.R
import com.android.launcher3.util.MSDLPlayerWrapper
import com.google.android.msdl.data.model.MSDLToken
import li.ui.LiMenue
import li.ui.LiMenueEintrag

/**
 * LiLaunch (c9d8ee28 A3): Mehr-Knopf „•••“ der Kopfzeile wie iOS (SF „ellipsis“), öffnet ein
 * Pull-down-Menü (LiMenue) am Knopf statt Materials DropdownMenu. Gruppen trennt [LiMenueEintrag.gruppe].
 * Größe der Punkte nicht belegt.
 */
@Composable
fun LiOverflowMenu(
    eintraege: List<LiMenueEintrag>,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(LocalContext.current)
    val more = stringResource(R.string.lilaunch_more)
    val color = LocalContentColor.current
    val dark = LiCupertino.isDark()
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(BUTTON)
            .clickable(role = Role.Button) {
                mMSDLPlayerWrapper.playToken(MSDLToken.TAP_MEDIUM_EMPHASIS)
                open = true
            }
            .semantics { contentDescription = more },
    ) {
        Canvas(Modifier.size(width = 20.dp, height = 4.dp)) {
            val r = size.height / 2
            for (i in 0..2) {
                drawCircle(color, r, Offset(r + i * (size.width - 2 * r) / 2, r))
            }
        }
        if (open) {
            LiMenue(
                eintraege = eintraege,
                onSchliessen = { open = false },
                dunkel = dark,
            )
        }
    }
}

private val BUTTON = 44.dp
