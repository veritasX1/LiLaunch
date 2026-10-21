package app.lawnchair.gestures.handlers

import android.content.Context
import android.content.Intent
import android.provider.Settings
import app.lawnchair.LawnchairLauncher
import app.lawnchair.lawnchairApp
import app.lawnchair.ui.CupertinoAlert
import com.android.launcher3.R

object GestureWithAccessibilityHandler {

    fun onTrigger(launcher: LawnchairLauncher, stringAction: Int, action: Int) {
        val app = launcher.lawnchairApp
        if (!app.isAccessibilityServiceBound()) {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            showServiceWarning(
                launcher,
                title = R.string.d2ts_recents_a11y_hint_title,
                action = stringAction,
                settingsIntent = intent,
            )
            return
        }
        app.performGlobalAction(action)
    }
}

/**
 * LiLaunch (c9d8ee28 A1): Hinweis wie iOS statt Material-Blatt – „Abbrechen“ vorn, daneben der Weg
 * in die Einstellungen.
 */
fun showServiceWarning(context: Context, title: Int, action: Int, settingsIntent: Intent) {
    val message = context.getString(R.string.generic_a11y_hint, context.getString(action)) +
        "\n\n" + context.getString(R.string.generic_a11y_disclaimer)
    CupertinoAlert(context).show(
        context.getString(title),
        message,
        listOf(
            CupertinoAlert.Action(context.getText(R.string.open_permission_settings)) {
                context.startActivity(settingsIntent)
            },
        ),
    )
}
