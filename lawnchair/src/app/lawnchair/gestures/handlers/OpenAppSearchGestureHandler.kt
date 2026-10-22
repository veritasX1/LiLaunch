package app.lawnchair.gestures.handlers

import android.content.Context
import app.lawnchair.LawnchairLauncher

class OpenAppSearchGestureHandler(context: Context) : GestureHandler(context) {

    override suspend fun onTrigger(launcher: LawnchairLauncher) {
        // LiLaunch (63d348d6): wie iOS von oben einblenden, nicht vom unteren Rand hochfahren
        launcher.openSpotlight()
    }
}
