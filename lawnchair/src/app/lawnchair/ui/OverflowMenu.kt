package app.lawnchair.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.lawnchair.ui.preferences.components.LiCupertino
import com.android.launcher3.R
import com.android.launcher3.util.MSDLPlayerWrapper
import com.google.android.msdl.data.model.MSDLToken
import li.ui.LiMenueEintrag
import li.ui.LiOverflowMenu as LiUiOverflowMenu

/**
 * LiLaunch (c9d8ee28 A3): Mehr-Knopf „•••“ der Kopfzeile wie iOS, öffnet ein Pull-down-Menü
 * (LiMenue) am Knopf statt Materials DropdownMenu. Der Knopf selbst liegt seit 63a7665a in LiUI
 * ([li.ui.LiOverflowMenu]); hier kommen Text, Symbolfarbe aus dem Material-Thema und die
 * Vibration beim Öffnen dazu.
 */
@Composable
fun LiOverflowMenu(
    eintraege: List<LiMenueEintrag>,
    modifier: Modifier = Modifier,
) {
    val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(LocalContext.current)
    LiUiOverflowMenu(
        eintraege = eintraege,
        beschreibung = stringResource(R.string.lilaunch_more),
        modifier = modifier,
        dunkel = LiCupertino.isDark(),
        farbe = LocalContentColor.current,
        onOeffnen = { mMSDLPlayerWrapper.playToken(MSDLToken.TAP_MEDIUM_EMPHASIS) },
    )
}
