/*
 * Copyright 2026, LiSoftware
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package app.lawnchair.lock

import android.content.ComponentName
import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import app.lawnchair.LawnchairLauncher
import app.lawnchair.preferences.PreferenceManager
import com.android.launcher3.R
import com.android.launcher3.util.Executors
import com.patrykmichalik.opto.core.setBlocking
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.util.firstBlocking
import app.lawnchair.ui.CupertinoAlert
import com.android.launcher3.model.ItemInstallQueue
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.ItemInfo

/**
 * LiLaunch (Karte b4f918e3, Phase 5): Apps sperren wie „Face ID anfordern“ in iOS 18. Eine
 * gesperrte App öffnet sich aus LiLaunch erst nach Fingerabdruck/Gesicht oder Gerätecode
 * (BiometricPrompt, starke Biometrie oder Gerätesperre). Ehrlich: Das schützt nur Starts über
 * LiLaunch – aus „Letzte Apps“, Mitteilungen oder anderen Apps heraus öffnet Android sie weiter
 * ohne Abfrage; das steht in der Abfrage selbst. Gespeichert werden nur Paketnamen.
 */
object AppLock {

    /** Wie bei Apple nicht sperrbar: die Einstellungen (sonst sperrt man sich aus). */
    private val NOT_LOCKABLE = setOf("com.android.settings")

    private const val ALLOWED = Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL

    fun isLockable(component: ComponentName?) =
        component != null && component.packageName !in NOT_LOCKABLE

    /** Nach einer Abfrage in dieser Sitzung freigegeben (Ordner „Ausgeblendet“); endet mit onPause. */
    private val sessionUnlocked = HashSet<String>()

    fun isLocked(context: Context, component: ComponentName?): Boolean {
        val pkg = component?.packageName ?: return false
        return pkg in load(context) && pkg !in sessionUnlocked
    }

    fun endSession() = sessionUnlocked.clear()

    fun isHidden(context: Context, app: AppInfo): Boolean =
        app.targetPackage in load(context) && app.toComponentKey().toString() in hiddenKeys(context)

    private fun hiddenKeys(context: Context): Set<String> = runCatching {
        PreferenceManager2.getInstance(context).hiddenApps.get().firstBlocking()
    }.getOrDefault(emptySet())

    private fun setHiddenKey(context: Context, key: String, hidden: Boolean) {
        val prefs2 = PreferenceManager2.getInstance(context)
        val set = hiddenKeys(context).toMutableSet()
        if (hidden) set.add(key) else set.remove(key)
        prefs2.hiddenApps.setBlocking(set)
    }

    /**
     * iOS 18: „Code anfordern“ fragt zuerst, ob die App zusätzlich ausgeblendet werden soll
     * (AppProtectionUI). Ist sie schon gesperrt, wird die Sperre nach Abfrage aufgehoben.
     */
    fun chooseLock(launcher: LawnchairLauncher, info: ItemInfo) {
        val component = info.targetComponent ?: return
        val label = info.title ?: component.packageName
        if (isLocked(launcher, component)) {
            toggle(launcher, component, label)
            return
        }
        CupertinoAlert(launcher).show(
            launcher.getString(R.string.lilaunch_lock_prompt_enable, label),
            launcher.getString(R.string.lilaunch_lock_prompt_hint),
            listOf(
                CupertinoAlert.Action(launcher.getString(R.string.lilaunch_lock_on)) {
                    toggle(launcher, component, label)
                },
                CupertinoAlert.Action(launcher.getString(R.string.lilaunch_hide_and_lock)) {
                    confirmHide(launcher, info, component, label)
                },
            ),
        )
    }

    private fun confirmHide(
        launcher: LawnchairLauncher,
        info: ItemInfo,
        component: ComponentName,
        label: CharSequence,
    ) {
        CupertinoAlert(launcher).show(
            launcher.getString(R.string.lilaunch_hide_prompt_title, label),
            launcher.getString(R.string.lilaunch_hide_prompt_detail),
            listOf(
                CupertinoAlert.Action(launcher.getString(R.string.lilaunch_hide_app)) {
                    authenticate(launcher, launcher.getString(R.string.lilaunch_hide_prompt_title, label)) {
                        save(launcher, load(launcher) + component.packageName)
                        setHiddenKey(launcher, com.android.launcher3.util.ComponentKey(component, info.user).toString(), true)
                        // Wie iOS verschwindet sie vom Home-Bildschirm (auch aus Ordnern und Dock)
                        launcher.workspace.persistRemoveItemsByMatcher(
                            com.android.launcher3.util.ItemInfoMatcher.ofPackages(setOf(component.packageName), info.user),
                            "LiLaunch: App ausgeblendet",
                        )
                    }
                },
            ),
        )
    }

    /** Ordner „Ausgeblendet“ öffnen: einmal abfragen, dann gelten die Apps bis onPause als frei. */
    fun unlockHidden(launcher: LawnchairLauncher, packages: Collection<String>, onSuccess: () -> Unit) {
        authenticate(launcher, launcher.getString(R.string.lilaunch_lock_prompt_title, launcher.getString(R.string.lilaunch_library_hidden))) {
            sessionUnlocked.addAll(packages)
            onSuccess()
        }
    }

    /** „App einblenden“: zurück auf den Home-Bildschirm, die Code-Abfrage bleibt (wie iOS). */
    fun unhide(launcher: LawnchairLauncher, app: AppInfo) {
        CupertinoAlert(launcher).show(
            launcher.getString(R.string.lilaunch_unhide_title, app.title),
            launcher.getString(R.string.lilaunch_unhide_message),
            listOf(
                CupertinoAlert.Action(launcher.getString(R.string.lilaunch_unhide_app)) {
                    setHiddenKey(launcher, app.toComponentKey().toString(), false)
                    app.targetPackage?.let {
                        ItemInstallQueue.INSTANCE.get(launcher).queueItem(it, app.user)
                    }
                },
            ),
        )
    }

    private fun load(context: Context): Set<String> =
        PreferenceManager.getInstance(context).lilaunchLockedApps.get()
            .split(";").filter { it.isNotBlank() }.toSet()

    private fun save(context: Context, set: Set<String>) {
        PreferenceManager.getInstance(context).lilaunchLockedApps.set(set.sorted().joinToString(";"))
    }

    /** Sperren bzw. entsperren – wie iOS erst nach erfolgreicher Abfrage. */
    fun toggle(launcher: LawnchairLauncher, component: ComponentName, label: CharSequence) {
        val locked = isLocked(launcher, component)
        val title = launcher.getString(
            if (locked) R.string.lilaunch_lock_prompt_title else R.string.lilaunch_lock_prompt_enable, label,
        )
        authenticate(launcher, title) {
            val set = load(launcher).toMutableSet()
            if (locked) set.remove(component.packageName) else set.add(component.packageName)
            save(launcher, set)
        }
    }

    /** Öffnen einer gesperrten App: „Code zum Öffnen von … erforderlich“ (Apple, AppProtectionUI). */
    fun authenticateToOpen(launcher: LawnchairLauncher, label: CharSequence, onSuccess: () -> Unit) =
        authenticate(launcher, launcher.getString(R.string.lilaunch_lock_prompt_title, label), onSuccess)

    /** Abfrage mit [title]; [onSuccess] läuft auf dem Hauptthread. Abbruch tut nichts. */
    private fun authenticate(launcher: LawnchairLauncher, title: CharSequence, onSuccess: () -> Unit) {
        val prompt = BiometricPrompt.Builder(launcher)
            .setTitle(title)
            .setDescription(launcher.getString(R.string.lilaunch_lock_prompt_hint))
            .setAllowedAuthenticators(ALLOWED)
            .build()
        prompt.authenticate(
            CancellationSignal(),
            Executors.MAIN_EXECUTOR,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            },
        )
    }
}
