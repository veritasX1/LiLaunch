/*
 * Copyright 2022, Lawnchair
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package app.lawnchair

import android.animation.AnimatorSet
import android.app.ActivityOptions
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.Pair
import android.view.Display
import android.view.View
import android.view.ViewTreeObserver
import android.window.SplashScreen
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import app.lawnchair.LawnchairApp.Companion.showQuickstepWarningIfNecessary
import app.lawnchair.compat.LawnchairQuickstepCompat
import app.lawnchair.data.AppDatabase
import app.lawnchair.data.wallpaper.service.WallpaperService
import app.lawnchair.debug.DebugBadges
import app.lawnchair.debug.DebugFolder
import app.lawnchair.gestures.GestureController
import app.lawnchair.gestures.VerticalSwipeTouchController
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.gestures.ui.LawnchairShortcutActivity
import app.lawnchair.jiggle.JiggleMode
import app.lawnchair.nexuslauncher.OverlayCallbackImpl
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.theme.ThemeProvider
import app.lawnchair.ui.popup.CupertinoMenuView
import app.lawnchair.ui.popup.LauncherOptionsPopup
import app.lawnchair.ui.popup.LawnchairShortcut
import app.lawnchair.util.getThemedIconPacksInstalled
import app.lawnchair.util.unsafeLazy
import app.lawnchair.views.LawnchairFloatingSurfaceView
import app.lawnchair.wallpaper.LiWallpaper
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.BaseActivity
import com.android.launcher3.BubbleTextView
import com.android.launcher3.GestureNavContract
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherSettings.Favorites.CONTAINER_ALL_APPS_PREDICTION
import com.android.launcher3.LauncherSettings.Favorites.CONTAINER_HOTSEAT_PREDICTION
import com.android.launcher3.LauncherSettings.Favorites.CONTAINER_WIDGETS_PREDICTION
import com.android.launcher3.LauncherState
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.PredictedContainerInfo
import com.android.launcher3.popup.SystemShortcut
import com.android.launcher3.statemanager.StateManager
import com.android.launcher3.statemanager.StateManager.StateHandler
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.uioverrides.states.AllAppsState
import com.android.launcher3.uioverrides.states.BackgroundAppState
import com.android.launcher3.uioverrides.states.OverviewState
import com.android.launcher3.util.ActivityOptionsWrapper
import com.android.launcher3.util.Executors
import com.android.launcher3.util.RunnableList
import com.android.launcher3.util.SystemUiController
import com.android.launcher3.util.SystemUiController.UI_STATE_BASE_WINDOW
import com.android.launcher3.util.Themes
import com.android.launcher3.util.TouchController
import com.android.launcher3.views.OptionsPopupView
import com.android.launcher3.widget.LauncherWidgetHolder
import com.android.launcher3.widget.RoundedCornerEnforcement
import com.android.systemui.plugins.shared.LauncherOverlayManager
import com.android.systemui.shared.system.QuickStepContract
import com.kieronquinn.app.smartspacer.sdk.client.SmartspacerClient
import com.patrykmichalik.opto.core.onEach
import dev.kdrag0n.monet.theme.ColorScheme
import java.util.stream.Stream
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

class LawnchairLauncher : QuickstepLauncher() {
    private val defaultOverlay by unsafeLazy { OverlayCallbackImpl(this) }
    private val prefs by unsafeLazy { PreferenceManager.getInstance(this) }
    private val preferenceManager2 by unsafeLazy { PreferenceManager2.getInstance(this) }
    private val insetsController: WindowInsetsControllerCompat by lazy {
        val window = launcher.window
            ?: throw Exception("WindowInsetsControllerCompat not available.")
        WindowInsetsControllerCompat(window, rootView)
    }
    private val themeProvider by unsafeLazy { ThemeProvider.INSTANCE.get(this) }
    private val noStatusBarStateListener = object : StateManager.StateListener<LauncherState> {
        override fun onStateTransitionStart(toState: LauncherState) {
            if (toState is OverviewState) {
                insetsController.show(WindowInsetsCompat.Type.statusBars())
            }
        }
        override fun onStateTransitionComplete(finalState: LauncherState) {
            if (finalState !is OverviewState) {
                insetsController.hide(WindowInsetsCompat.Type.statusBars())
            }
        }
    }
    private val rememberPositionStateListener = object : StateManager.StateListener<LauncherState> {
        override fun onStateTransitionStart(toState: LauncherState) {
            if (toState is AllAppsState) {
                mAppsView.activeRecyclerView.restoreScrollPosition()
            }
        }
        override fun onStateTransitionComplete(finalState: LauncherState) {}
    }
    private val statusBarClockListener = object : StateManager.StateListener<LauncherState> {
        override fun onStateTransitionStart(toState: LauncherState) {
            when (toState) {
                is BackgroundAppState,
                is OverviewState,
                is AllAppsState,
                -> {
                    LawnchairApp.instance.restoreClockInStatusBar()
                }

                else -> {
                    workspace.updateStatusbarClock()
                }
            }
        }
        override fun onStateTransitionComplete(finalState: LauncherState) {}
    }
    private val clearSearchStateListener = object : StateManager.StateListener<LauncherState> {
        override fun onStateTransitionComplete(finalState: LauncherState) {
            if (finalState == LauncherState.NORMAL && mAppsView != null && mAppsView.isSearching) {
                mAppsView?.post {
                    mAppsView.reset(false, true)
                }
            }
        }
    }

    private lateinit var colorScheme: ColorScheme
    private var hasBackGesture = false

    val gestureController by unsafeLazy { GestureController(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        layoutInflater.factory2 = LawnchairLayoutFactory(this)
        super.onCreate(savedInstanceState)

        prefs.launcherTheme.subscribeChanges(this, ::updateTheme)
        prefs.feedProvider.subscribeChanges(this, defaultOverlay::reconnect)
        // LiLaunch (6be8af18): der Schalter zeigt oder verbirgt die Ansicht „Heute“, ein fremder Feed wird nie angebunden
        preferenceManager2.enableFeed.get().distinctUntilChanged().onEach { enable ->
            applyTodayPage(enable)
        }.launchIn(scope = lifecycleScope)
        launcher.stateManager.addStateListener(clearSearchStateListener)
        debugBadges.register()
        debugFolder.register()
        // LiLaunch (Karte 582a1950): App-Mediathek rechts der letzten Seite wie iOS 18
        workspace.setRightOverlay(appLibrary)
        applySearchPill()
        // Ansicht „Heute“ links der ersten Seite, wenn sie eingeschaltet ist
        applyTodayPage(preferenceManager2.enableFeed.firstCached())
        todayPage.resumePending()
        // Foto-Shuffle (ec34e814): „Beim Sperren“ = Bildschirm aus
        registerReceiver(shuffleReceiver, android.content.IntentFilter(Intent.ACTION_SCREEN_OFF), RECEIVER_NOT_EXPORTED)
        // Unscharfe Fassung des in LiLaunch gewählten Hintergrundbilds für Ordner und Dock laden
        refreshWallpaperSurfaces()
        WallpaperManager.getInstance(this)
            .addOnColorsChangedListener(wallpaperColorsListener, Executors.MAIN_EXECUTOR.handler)

        preferenceManager2.showStatusBar.get().distinctUntilChanged().onEach {
            with(insetsController) {
                if (it) {
                    show(WindowInsetsCompat.Type.statusBars())
                } else {
                    hide(WindowInsetsCompat.Type.statusBars())
                }
            }
            with(launcher.stateManager) {
                if (it) {
                    removeStateListener(noStatusBarStateListener)
                } else {
                    addStateListener(noStatusBarStateListener)
                }
            }
        }.launchIn(scope = lifecycleScope)

        preferenceManager2.statusBarClock.get().distinctUntilChanged().onEach {
            with(launcher.stateManager) {
                if (it) {
                    addStateListener(statusBarClockListener)
                } else {
                    removeStateListener(statusBarClockListener)
                    // Make sure status bar clock is restored when the preference is toggled off
                    LawnchairApp.instance.restoreClockInStatusBar()
                }
            }
        }.launchIn(scope = lifecycleScope)
        preferenceManager2.rememberPosition.get().onEach {
            with(launcher.stateManager) {
                if (it) {
                    addStateListener(rememberPositionStateListener)
                } else {
                    removeStateListener(rememberPositionStateListener)
                }
            }
        }.launchIn(scope = lifecycleScope)

        prefs.overrideWindowCornerRadius.subscribeValues(this) {
            QuickStepContract.sHasCustomCornerRadius = it
        }
        prefs.windowCornerRadius.subscribeValues(this) {
            QuickStepContract.sCustomCornerRadius = it.toFloat()
        }
        preferenceManager2.roundedWidgets.onEach(launchIn = lifecycleScope) {
            RoundedCornerEnforcement.sRoundedCornerEnabled = it
        }
        val isWorkspaceDarkText = Themes.getAttrBoolean(this, R.attr.isWorkspaceDarkText)
        preferenceManager2.darkStatusBar.onEach(launchIn = lifecycleScope) { darkStatusBar ->
            systemUiController?.updateUiState(UI_STATE_BASE_WINDOW, isWorkspaceDarkText || darkStatusBar)
        }
        preferenceManager2.backPressGestureHandler.onEach(launchIn = lifecycleScope) { handler ->
            hasBackGesture = handler !is GestureHandlerConfig.NoOp
        }

        LauncherOptionsPopup.restoreMissingPopupOptions(launcher)
        LauncherOptionsPopup.migrateLegacyPreferences(launcher)

        // Handle update from version 12 Alpha 4 to version 12 Alpha 5.
        if (
            prefs.themedIcons.get() &&
            packageManager.getThemedIconPacksInstalled(this).isEmpty()
        ) {
            prefs.themedIcons.set(newValue = false)
        }

        colorScheme = themeProvider.colorScheme

        showQuickstepWarningIfNecessary()

        reloadIconsIfNeeded()

        AppDatabase.INSTANCE.get(this).checkpointSync()
    }

    override fun onNewIntent(intent: Intent?) {
        jiggleMode.exit()
        if (intent != null && intent.action == LawnchairShortcutActivity.START_ACTION) {
            val handlerString = intent.getStringExtra(LawnchairShortcutActivity.EXTRA_HANDLER)
            val config = handlerString?.let { GestureHandlerConfig.fromString(it) }
            if (config != null && config.isExternallyInvokable()) {
                gestureController.handle(config)
            }
        }

        super.onNewIntent(intent)
    }

    override fun collectStateHandlers(out: MutableList<StateHandler<LauncherState>>) {
        super.collectStateHandlers(out)
        out.add(SearchBarStateHandler(this))
    }

    override fun getAllAppsItemLongClickListener(): View.OnLongClickListener {
        return View.OnLongClickListener { view ->
            if (view is FolderIcon && view.mInfo.id != ItemInfo.NO_ID) {
                LawnchairShortcut.showAppDrawerFolderPopup(this, view)
            } else {
                super.getAllAppsItemLongClickListener().onLongClick(view)
            }
        }
    }

    override fun getSupportedShortcuts(container: Int): Stream<SystemShortcut.Factory<*>> = Stream.concat(
        super.getSupportedShortcuts(container),
        Stream.concat(
            Stream.of(LawnchairShortcut.UNINSTALL, LawnchairShortcut.CUSTOMIZE, LawnchairShortcut.OPEN_IN_STORE),
            if (LawnchairApp.isRecentsEnabled) Stream.of(LawnchairShortcut.PAUSE_APPS) else Stream.empty(),
        ),
    )

    fun updateTheme() {
        if (themeProvider.colorScheme != colorScheme) {
            recreate()
        } else {
            mWallpaperThemeManager.updateTheme()
        }
    }

    override fun onStateBack() {
        if (jiggleMode.isActive) {
            // Erst ein offenes Menü oder Fenster schließen, dann den Wackelmodus
            val openView = AbstractFloatingView.getTopOpenView(this)
            if (openView != null) {
                openView.close(true)
            } else {
                jiggleMode.exit()
            }
            return
        }
        val searchInput = mAppsView?.searchUiManager?.editText
        val isSearching = mAppsView?.isSearching == true || searchInput?.hasFocus() == true
        if (isSearching) {
            mAppsView?.searchUiManager?.resetSearch()
            allAppsController.animateAllAppsToNoScale()
        } else {
            super.onStateBack()
        }
    }

    override fun createTouchControllers(): Array<TouchController> {
        val verticalSwipeController = VerticalSwipeTouchController(this, gestureController)
        return arrayOf<TouchController>(verticalSwipeController) + super.createTouchControllers()
    }

    override fun handleHomeTap() {
        gestureController.onHomePressed()
    }

    fun bindItems(items: List<ItemInfo>, forceAnimateIcons: Boolean) {
        // pE-TODO(QPR1): Note: null is modelWriter + bindItems override something
        val inflatedItems = items.map { i ->
            Pair.create(
                i,
                itemInflater?.inflateItem(
                    i,
                    null,
                ),
            )
        }.toList()
        bindInflatedItems(inflatedItems, if (forceAnimateIcons) AnimatorSet() else null)
    }

    override fun handleGestureContract(intent: Intent) {
        if (!LawnchairApp.isRecentsEnabled && prefs.enableGnc.get()) {
            val gnc = GestureNavContract.fromIntent(intent)
            if (gnc != null) {
                AbstractFloatingView.closeOpenViews(
                    this,
                    false,
                    AbstractFloatingView.TYPE_ICON_SURFACE,
                )
                LawnchairFloatingSurfaceView.show(this, gnc)
            }
        }
    }

    override fun onUiChangedWhileSleeping() {
        if (Utilities.ATLEAST_S) {
            super.onUiChangedWhileSleeping()
        }
    }

    /** Kapsel „Suchen“ über dem Dock (3fc672d0), nur wenn eingeschaltet (e19a33be); Tipp öffnet die lokale Suche. */
    private fun applySearchPill() {
        (workspace.pageIndicator as? com.android.launcher3.pageindicators.PageIndicatorDots)?.setSearchPill(
            prefs.lilaunchSearchPill.get(),
            getColor(R.color.lilaunch_folder_plate_tint),
            com.android.launcher3.util.Themes.getAttrColor(this, R.attr.workspaceTextColor),
            getString(R.string.lilaunch_today_search),
            getDrawable(R.drawable.ic_allapps_search)?.mutate(),
        ) {
            openSpotlight()
        }
    }

    /**
     * LiLaunch (63d348d6, Olaf 22.10.): Spotlight erscheint an Ort und Stelle und sinkt leicht von oben
     * ein wie bei iOS, statt als Blatt vom unteren Rand hochzufahren – die Bewegung passt zum Wisch nach
     * unten, und unten gehört dem System. Für Wisch nach unten und die Kapsel „Suchen“.
     */
    fun openSpotlight() {
        if (isInState(com.android.launcher3.LauncherState.ALL_APPS)) return
        val searchUiManager = appsView.searchUiManager
        searchUiManager.setDirectFocus(true)
        searchUiManager.editText?.showKeyboard()
        stateManager.goToState(com.android.launcher3.LauncherState.ALL_APPS, false)
        val drop = -SPOTLIGHT_DROP_DP * resources.displayMetrics.density
        val ease = android.view.animation.PathInterpolator(0.25f, 0.1f, 0.25f, 1f)
        appsView.alpha = 0f
        appsView.translationY = drop
        appsView.animate().alpha(1f).translationY(0f).setDuration(SPOTLIGHT_IN_MS).setInterpolator(ease).start()
        scrimView.alpha = 0f
        scrimView.animate().alpha(1f).setDuration(SPOTLIGHT_IN_MS).setInterpolator(ease).start()
    }

    /** LiLaunch (582a1950): Ansicht „Heute“ links der ersten Seite wie iOS 18. */
    val todayPage by lazy { app.lawnchair.today.TodayPage(this) }

    /** Links liegt die Ansicht „Heute“, solange sie in den Einstellungen an ist, sonst nichts. */
    override fun setLauncherOverlay(overlay: com.android.systemui.plugins.shared.LauncherOverlayManager.LauncherOverlayTouchProxy?) {
        super.setLauncherOverlay(overlay ?: todayPage.takeIf { preferenceManager2.enableFeed.firstCached() })
    }

    private fun applyTodayPage(enable: Boolean) {
        super.setLauncherOverlay(if (enable) todayPage else null)
    }

    /** LiLaunch (b4f918e3): gesperrte Apps erst nach Abfrage öffnen (nur Starts über LiLaunch). */
    override fun startActivitySafely(v: View?, intent: Intent, item: ItemInfo?): RunnableList? {
        val component = intent.component ?: item?.targetComponent
        // e58f26b2: Das eigene Symbol (Mediathek, Suche, Home) öffnete nur wieder den Startbildschirm –
        // wie die iOS-Einstellungen › Home-Bildschirm führt es jetzt in die Einstellungen
        if (component?.packageName == packageName && component.className == javaClass.name) {
            startActivity(Intent(this, app.lawnchair.ui.preferences.PreferenceActivity::class.java))
            return null
        }
        if (app.lawnchair.lock.AppLock.isLocked(this, component)) {
            app.lawnchair.lock.AppLock.authenticateToOpen(this, item?.title ?: component?.packageName.orEmpty()) {
                super.startActivitySafely(v, intent, item)
            }
            return null
        }
        return super.startActivitySafely(v, intent, item)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        todayPage.onActivityResult(requestCode, resultCode, data)
        // Immer weiterreichen: Launcher setzt dort mPendingActivityRequestCode zurück. Fehlte das,
        // schickte Quickstep bei jedem Fortsetzen erneut „abgebrochen“ über ProxyActivityStarter –
        // 259 Starts in 4 min, rapidActivityLaunch (Michelle 0.2.82 D2)
        super.onActivityResult(requestCode, resultCode, data)
    }

    /** LiLaunch: Wackelmodus wie iOS 18 statt Menü beim langen Drücken auf den Hintergrund. */
    val jiggleMode by lazy { JiggleMode(this) }

    /** LiLaunch (nur Debug): Beispielzahlen an Symbolen per adb. */
    private val debugBadges by lazy { DebugBadges(this) }

    /** LiLaunch (nur Debug): Teile der Ordner-Unschärfe per adb abschalten (Messung). */
    private val debugFolder by lazy { DebugFolder(this) }

    override fun getItemOnClickListener(): View.OnClickListener {
        val quickstepListener = super.getItemOnClickListener()
        return View.OnClickListener { v ->
            if (!jiggleMode.onItemClick(v)) quickstepListener.onClick(v)
        }
    }

    override fun showDefaultOptions(x: Float, y: Float) {
        if (isInState(LauncherState.NORMAL)) {
            jiggleMode.enter()
            return
        }
        // LiLaunch (36df8ebd): außerhalb des Home-Bildschirms iOS-Menü statt OptionsPopupView (auch
        // ohne „+carousel“, das nur das Aussehen der alten Liste wählte)
        CupertinoMenuView.showOptions(this, getPopupTarget(x, y), OptionsPopupView.getOptions(this))
    }

    fun createAppWidgetHolder(): LauncherWidgetHolder {
        val holder = LauncherWidgetHolder.newInstance(this)
        holder.setAppWidgetRemovedCallback { appWidgetId ->
            workspace.removeWidget(appWidgetId)
        }
        return holder
    }

    override fun makeDefaultActivityOptions(splashScreenStyle: Int): ActivityOptionsWrapper {
        val callbacks = RunnableList()
        val options = if (Utilities.ATLEAST_Q) {
            LawnchairQuickstepCompat.activityOptionsCompat.makeCustomAnimation(
                this,
                0,
                0,
                Executors.MAIN_EXECUTOR.handler,
                null,
            ) {
                callbacks.executeAllAndDestroy()
            }
        } else {
            ActivityOptions.makeBasic()
        }
        if (Utilities.ATLEAST_T) {
            options.splashScreenStyle = splashScreenStyle
        }

        Utilities.allowBGLaunch(options)
        return ActivityOptionsWrapper(options, callbacks)
    }

    override fun getActivityLaunchOptions(v: View?, item: ItemInfo?): ActivityOptionsWrapper {
        return runCatching {
            super.getActivityLaunchOptions(v, item)
        }.getOrElse {
            getActivityLaunchOptionsDefault(v)
        }
    }

    private fun getActivityLaunchOptionsDefault(v: View?): ActivityOptionsWrapper {
        var left = 0
        var top = 0
        var width = v!!.measuredWidth
        var height = v.measuredHeight
        if (v is BubbleTextView) {
            // Launch from center of icon, not entire view
            val icon: Drawable? = v.icon
            if (icon != null) {
                val bounds = icon.bounds
                left = (width - bounds.width()) / 2
                top = v.paddingTop
                width = bounds.width()
                height = bounds.height()
            }
        }
        val options = Utilities.allowBGLaunch(
            ActivityOptions.makeClipRevealAnimation(
                v,
                left,
                top,
                width,
                height,
            ),
        )
        if (Utilities.ATLEAST_T) {
            options.splashScreenStyle = SplashScreen.SPLASH_SCREEN_STYLE_ICON
        }
        options.launchDisplayId = if (v.display != null) v.display.displayId else Display.DEFAULT_DISPLAY
        val callback = RunnableList()
        return ActivityOptionsWrapper(options, callback)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) cancelDragOnFocusLoss()
    }

    /**
     * LiLaunch (Karte 53d904b7): Verliert das Fenster den Fokus (Mitteilungsleiste, Dialog einer
     * anderen App), kommt oft kein ACTION_CANCEL – das Ziehen hing dann und die nächste Berührung
     * zog weiter. Darum jedes laufende Ziehen abbrechen; das Symbol geht an seinen Platz zurück.
     */
    fun cancelDragOnFocusLoss() {
        if (dragController.isDragging) dragController.cancelDrag()
    }

    override fun onPause() {
        // LiLaunch: wie iOS endet der Wackelmodus, sobald man den Startbildschirm verlässt
        jiggleMode.exit()
        neigung.stop()
        super.onPause()
        app.lawnchair.lock.AppLock.endSession()
    }

    override fun onResume() {
        super.onResume()
        restartIfPending()
        neigungAnwenden(prefs.lilaunchNeigungGlanz.get(), prefs.lilaunchNeigungParallax.get())
        applySearchPill()
        // Foto-Shuffle: stündlich/täglich beim Zurückkehren prüfen
        val shuffleContext = applicationContext
        Executors.UI_HELPER_EXECUTOR.execute {
            app.lawnchair.wallpaper.LiShuffle.maybeAdvance(shuffleContext, "resume")
        }
        refreshWallpaperSurfaces()
        // „Automatisch“ in Bearbeiten › Anpassen: Symbole nach Hell/Dunkel-Wechsel umfärben
        (com.android.launcher3.graphics.ThemeManager.INSTANCE.get(this) as? app.lawnchair.icons.LawnchairThemeManager)
            ?.refreshIconStyle()
        refreshPredictionContainersFromModel()

        dragLayer.viewTreeObserver.addOnDrawListener(
            object : ViewTreeObserver.OnDrawListener {
                private var handled = false

                override fun onDraw() {
                    if (handled) {
                        return
                    }
                    handled = true

                    dragLayer.post {
                        dragLayer.viewTreeObserver.removeOnDrawListener(this)
                        // Drop stuck All Apps RenderEffect on icons after returning home.
                        depthController.clearStuckBlurOnResumeIfHome()
                    }
                }
            },
        )
    }

    override fun onStateSetEnd(state: LauncherState) {
        super.onStateSetEnd(state)
        refreshPredictionContainersFromModel()
    }

    private val shuffleReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            val appContext = applicationContext
            Executors.UI_HELPER_EXECUTOR.execute {
                app.lawnchair.wallpaper.LiShuffle.maybeAdvance(appContext, app.lawnchair.wallpaper.LiShuffle.ON_LOCK)
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(shuffleReceiver) }
        super.onDestroy()
        debugBadges.unregister()
        debugFolder.unregister()
        WallpaperManager.getInstance(this).removeOnColorsChangedListener(wallpaperColorsListener)
        // Only actually closes if required, safe to call if not enabled
        SmartspacerClient.close()
    }

    override fun getDefaultOverlay(): LauncherOverlayManager = defaultOverlay

    /**
     * Schalter „Licht folgt der Neigung“ und „Symbole folgen der Neigung“ (64408216): ohne Licht steht die Lichtachse,
     * ohne Symbole steht die Symbol-Ebene; sind beide aus, ist der Lagesensor abgemeldet.
     */
    fun neigungAnwenden(glanz: Boolean, parallax: Boolean) {
        val n = app.lawnchair.wallpaper.LiNeigung
        val anders = n.glanz != glanz || n.parallax != parallax
        n.glanz = glanz
        n.parallax = parallax
        if (anders) neigung.stop()
        if (!parallax) neigungParallax(0f, 0f)
        if (!glanz && li.material.LiGlas.lichtDrehung != 0f) {
            li.material.LiGlas.lichtDrehung = 0f
            invalidateWallpaperSurfaces()
        }
        neigung.start()
    }

    /** LiLaunch (9030f59b): Glanz folgt der Neigung des Geräts, nur solange der Startbildschirm sichtbar ist. */
    val neigung by lazy {
        app.lawnchair.wallpaper.LiNeigung(
            this,
            onChange = {
                invalidateWallpaperSurfaces()
                workspace.mapOverItems { _, view ->
                    view.background?.invalidateSelf()
                    false
                }
                (workspace.pageIndicator as? android.view.View)?.invalidate()
            },
            // Parallaxe wie iOS: nur die Symbol-Ebene der Seiten, Tapete und Dock stehen (Michelle 22.10.)
            onParallax = ::neigungParallax,
        )
    }

    private fun neigungParallax(x: Float, y: Float) {
        for (i in 0 until workspace.childCount) {
            (workspace.getChildAt(i) as? com.android.launcher3.CellLayout)?.shortcutsAndWidgets?.apply {
                translationX = x
                translationY = y
            }
        }
    }

    /** LiLaunch: App-Mediathek rechts der letzten Seite, auch per Geste zu öffnen (5d02e19a). */
    val appLibrary by lazy { app.lawnchair.applibrary.AppLibrary(this) }

    // LiLaunch: Bildwechsel (auch durch andere Apps) – die alte Fassung nicht bis zum ersten Ordner liegen lassen
    private val wallpaperColorsListener = WallpaperManager.OnColorsChangedListener { _, which ->
        if (which and WallpaperManager.FLAG_SYSTEM != 0) refreshWallpaperSurfaces()
    }

    /** LiLaunch: Fassung mit dem aktuellen Hintergrundbild abgleichen, Dock und Ordner neu zeichnen. */
    private fun refreshWallpaperSurfaces() {
        val appContext = applicationContext
        val insets = dragLayer.insets
        val statusBar = insets.top
        val navBar = insets.bottom
        Executors.UI_HELPER_EXECUTOR.execute {
            val changed = LiWallpaper.refresh(appContext)
            val bars = LiWallpaper.barsAreLight(statusBar, navBar)
            Executors.MAIN_EXECUTOR.execute {
                if (changed) {
                    invalidateWallpaperSurfaces()
                    findViewById<app.lawnchair.wallpaper.WallpaperDimView>(R.id.wallpaper_dim)?.update()
                }
                // iOS 18: Darstellung der Symbole gehört zum Hintergrundbild (8bfd5d7b) – bei jedem
                // Abgleich, auch ohne neue Fassung (SetWallpaperActivity legt sie selbst ab)
                app.lawnchair.icons.LiTintMemory.sync(this)
                applyBarsForWallpaper(bars)
                maybeShowGlassHint(LiWallpaper.foreignWallpaperId)
            }
        }
    }

    /**
     * LiLaunch (9e35469c): Ein über das System gesetztes Bild kann LiLaunch nicht lesen, Dock, Ordner
     * und Widgets bleiben dann ohne Glas. e80967a6 (Olaf: „muss dann bei uns ein einstellungsfenster
     * öffnen“): einmal je Bild öffnet LiLaunch beim Zurückkehren selbst seine Auswahl – Fotoauswahl
     * (ohne Speicherrecht, das zuletzt gesetzte Bild steht vorn), danach der Editor wie iOS.
     */
    private fun maybeShowGlassHint(wallpaperId: Int, retry: Boolean = true) {
        if (wallpaperId == 0 || isFinishing) return
        // Beim Zurückkehren kommt der Fokus erst nach onResume
        if (!hasWindowFocus()) {
            if (retry) dragLayer.postDelayed({ maybeShowGlassHint(wallpaperId, false) }, GLASS_HINT_RETRY_MS)
            return
        }
        if (!stateManager.state.equals(com.android.launcher3.LauncherState.NORMAL)) return
        if (com.android.launcher3.AbstractFloatingView.getTopOpenView(this) != null) return
        val hints = getSharedPreferences(HINTS_PREFS, MODE_PRIVATE)
        if (hints.getInt(HINT_GLASS_WALLPAPER_ID, 0) == wallpaperId) return
        hints.edit().putInt(HINT_GLASS_WALLPAPER_ID, wallpaperId).apply()
        startActivity(app.lawnchair.wallpaper.SetWallpaperActivity.pickIntent(this))
    }

    /**
     * LiLaunch (Karte bb4768b7): Status- und Navigationsleiste dunkel auf hellem Bildstreifen, hell
     * auf dunklem – wie iOS. Ohne eigene Fassung bleibt Lawnchairs Verhalten (Hinweis fürs ganze Bild).
     */
    private fun applyBarsForWallpaper(bars: kotlin.Pair<Boolean, Boolean>?) {
        val controller = systemUiController ?: return
        if (preferenceManager2.darkStatusBar.firstCached()) return
        if (bars == null) {
            controller.updateUiState(UI_STATE_BASE_WINDOW, Themes.getAttrBoolean(this, R.attr.isWorkspaceDarkText))
            return
        }
        val (statusLight, navLight) = bars
        controller.updateUiState(
            UI_STATE_BASE_WINDOW,
            (if (statusLight) SystemUiController.FLAG_LIGHT_STATUS else SystemUiController.FLAG_DARK_STATUS) or
                (if (navLight) SystemUiController.FLAG_LIGHT_NAV else SystemUiController.FLAG_DARK_NAV),
        )
    }

    /** LiLaunch: Dock und Ordnerplatten zeigen einen Ausschnitt der Fassung – neu zeichnen. */
    fun invalidateWallpaperSurfaces() {
        // Alle Flächen aus dem Glas-Baustein (7c528076), auch Menüs, Blätter, Mediathek und Kapseln
        app.lawnchair.wallpaper.LiGlasFlaeche.alleNeuZeichnen()
        hotseat?.invalidate()
        workspace?.mapOverItems { _, view ->
            // Widget-Platten zeigen ebenfalls Glas (c6535e4a: Messschalter wirkten am Uhr-Widget nicht)
            if (view is FolderIcon || view is com.android.launcher3.widget.BaseLauncherAppWidgetHostView) view.invalidate()
            false
        }
    }

    fun recreateIfNotScheduled() {
        if (sRestartFlags == 0) {
            recreate()
        }
    }

    private fun restartIfPending() {
        when {
            sRestartFlags and FLAG_RESTART != 0 -> lawnchairApp.restart(false)

            sRestartFlags and FLAG_RECREATE != 0 -> {
                sRestartFlags = 0
                recreate()
            }
        }
    }

    private fun refreshPredictionContainersFromModel() {
        LauncherAppState.getInstance(this).model.loadAsync { dataModel ->
            if (dataModel == null || isDestroyed) return@loadAsync

            val predictedContainers = synchronized(dataModel) {
                listOf(
                    dataModel.itemsIdMap[CONTAINER_ALL_APPS_PREDICTION] as? PredictedContainerInfo,
                    dataModel.itemsIdMap[CONTAINER_HOTSEAT_PREDICTION] as? PredictedContainerInfo,
                    dataModel.itemsIdMap[CONTAINER_WIDGETS_PREDICTION] as? PredictedContainerInfo,
                ).filterNotNull()
            }

            Executors.MAIN_EXECUTOR.execute {
                if (isDestroyed) return@execute
                predictedContainers.forEach(::bindPredictedContainerInfo)
            }
        }
    }

    /**
     * Reloads app icons if there is an active icon pack & [PreferenceManager2.alwaysReloadIcons] is enabled.
     */
    private fun reloadIconsIfNeeded() {
        if (
            preferenceManager2.alwaysReloadIcons.firstCached()
        ) {
            LauncherAppState.getInstance(this).model.reloadIfActive()
        }
    }

    companion object {
        private const val FLAG_RECREATE = 1 shl 0
        private const val FLAG_RESTART = 1 shl 1
        private const val SPOTLIGHT_DROP_DP = 24f
        private const val SPOTLIGHT_IN_MS = 220L
        private const val HINTS_PREFS = "lilaunch_hints"
        private const val HINT_GLASS_WALLPAPER_ID = "glass_wallpaper_id"
        private const val GLASS_HINT_RETRY_MS = 600L

        var sRestartFlags = 0

        val instance get() = LawnchairApp.launcher
    }
}

val Context.launcher: LawnchairLauncher
    get() = BaseActivity.fromContext(this)

val Context.launcherNullable: LawnchairLauncher? get() = try {
    launcher
} catch (_: IllegalArgumentException) {
    null
}
