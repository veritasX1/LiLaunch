package app.lawnchair.search.algorithms

import android.content.Context
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.search.adapter.SearchTargetCompat
import app.lawnchair.search.adapter.SearchTargetFactory
import app.lawnchair.search.algorithms.engine.ActionsSectionBuilder
import app.lawnchair.search.algorithms.engine.AppsAndShortcutsSectionBuilder
import app.lawnchair.search.algorithms.engine.CalculationSectionBuilder
import app.lawnchair.search.algorithms.engine.ContactsSectionBuilder
import app.lawnchair.search.algorithms.engine.EmptyStateSectionBuilder
import app.lawnchair.search.algorithms.engine.FilesSectionBuilder
import app.lawnchair.search.algorithms.engine.HistorySectionBuilder
import app.lawnchair.search.algorithms.engine.SearchProvider
import app.lawnchair.search.algorithms.engine.SearchResult
import app.lawnchair.search.algorithms.engine.SearchSettingsSectionBuilder
import app.lawnchair.search.algorithms.engine.SectionBuilder
import app.lawnchair.search.algorithms.engine.SettingsSectionBuilder
import app.lawnchair.search.algorithms.engine.SuggestionsSectionBuilder
import app.lawnchair.search.algorithms.engine.WebSuggestionsSectionBuilder
import app.lawnchair.search.algorithms.engine.provider.CalculatorSearchProvider
import app.lawnchair.search.algorithms.engine.provider.ContactsSearchProvider
import app.lawnchair.search.algorithms.engine.provider.FileSearchProvider
import app.lawnchair.search.algorithms.engine.provider.HistorySearchProvider
import app.lawnchair.search.algorithms.engine.provider.SettingsSearchProvider
import app.lawnchair.search.algorithms.engine.provider.ShortcutSearchProvider
import app.lawnchair.search.algorithms.engine.provider.apps.AppSearchProvider
import app.lawnchair.search.algorithms.engine.provider.web.WebSuggestionProvider
import com.android.launcher3.LauncherAppState
import com.android.launcher3.allapps.BaseAllAppsAdapter
import com.android.launcher3.search.SearchCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LawnchairLocalSearchAlgorithm(context: Context) : LawnchairSearchAlgorithm(context) {

    private val appState = LauncherAppState.getInstance(context)

    private val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var currentJob: Job? = null
    private var modelRetryJob: Job? = null

    private val appSearchProvider = AppSearchProvider
    private val shortcutSearchProvider = ShortcutSearchProvider
    private val historySearchProvider = HistorySearchProvider

    private val searchProviders: List<SearchProvider> = listOf(
        SettingsSearchProvider,
        FileSearchProvider,
        ContactsSearchProvider,
        WebSuggestionProvider,
    )

    override fun doSearch(query: String, callback: SearchCallback<BaseAllAppsAdapter.AdapterItem>) {
        modelRetryJob?.cancel()
        modelRetryJob = appState.model.runWhenModelLoaded(coroutineScope) { apps ->
            val appResults = appSearchProvider.search(context, query, apps)
            val shortcutResults = shortcutSearchProvider.search(context, appResults)

            currentJob?.cancel()
            currentJob = coroutineScope.launch {
                // Each provider flow starts by emitting an empty list so that combine() can
                // produce a first value without waiting for the slowest provider (e.g. web
                // suggestions blocked on a network roundtrip, or contacts/files with no
                // timeout). App and shortcut matches are computed synchronously above, so this
                // lets them appear immediately and then be augmented as providers complete.
                // See issue #7325 (symptom 1: results gated behind the slowest provider).
                val nonAppProvidersFlow = combine(
                    searchProviders.map { provider ->
                        provider.search(context, query).onStart { emit(emptyList()) }
                    },
                ) { resultsArray ->
                    resultsArray.toList().flatten()
                }

                nonAppProvidersFlow.collect { nonAppResults ->
                    val calcResult = CalculatorSearchProvider.search(context, query)
                        .firstOrNull()

                    val allResults = appResults + shortcutResults + (calcResult ?: emptyList()) + nonAppResults + generateActionResults(query)

                    val searchTargets = translateToSearchTargets(allResults)
                    setFirstItemQuickLaunch(searchTargets)
                    val adapterItems = transformSearchResults(searchTargets)
                    withContext(Dispatchers.Main) {
                        // LiLaunch: wie Spotlight „Keine Ergebnisse“ statt leerer Fläche (Michelle 0.2.84)
                        if (adapterItems.isEmpty() && query.isNotBlank()) {
                            val empty = BaseAllAppsAdapter.AdapterItem(BaseAllAppsAdapter.VIEW_TYPE_EMPTY_SEARCH)
                            empty.itemInfo = com.android.launcher3.model.data.AppInfo().apply { title = query }
                            callback.onSearchResult(query, arrayListOf(empty))
                        } else {
                            callback.onSearchResult(query, ArrayList(adapterItems))
                        }
                    }
                }
            }
        }
    }

    /**
     * LiLaunch (f5290c23, Olaf 22.10.): Startzustand wie Spotlight statt der A–Z-Liste – „Vorschläge“
     * (bis zu acht Apps aus der lokalen Vorhersage: zuletzt und oft gestartet, Dock und Startseite)
     * und darunter die letzten Suchbegriffe. Alles auf dem Gerät, ohne Web.
     */
    override fun doZeroStateSearch(callback: SearchCallback<BaseAllAppsAdapter.AdapterItem>) {
        modelRetryJob?.cancel()
        currentJob?.cancel()

        val prefs = PreferenceManager.getInstance(context)
        modelRetryJob = appState.model.runWhenModelLoaded(coroutineScope) { apps ->
            val suggestions = suggestedApps(apps.data).map { SearchResult.Suggestion(it) }
            currentJob?.cancel()
            currentJob = coroutineScope.launch {
                val history = if (prefs.searchResulRecentSuggestion.get()) {
                    val maxHistory = PreferenceManager2.getInstance(context).maxRecentResultCount.firstCached()
                    historySearchProvider.getRecentKeywords(context, maxHistory)
                } else {
                    emptyList()
                }
                val adapterItems = transformSearchResults(translateToSearchTargets(suggestions + history))
                withContext(Dispatchers.Main) {
                    if (adapterItems.isEmpty()) {
                        callback.clearSearchResult()
                    } else {
                        callback.onSearchResult("", ArrayList(adapterItems))
                    }
                }
            }
        }
    }

    /** Apps der Vorhersage (Starts aus Alle Apps vor denen aus Dock/Startseite), ohne ausgeblendete. */
    private fun suggestedApps(apps: List<com.android.launcher3.model.data.AppInfo>): List<com.android.launcher3.model.data.AppInfo> {
        val predictions = app.lawnchair.predictions.LawnchairPredictionManager.getInstance(context)
        val hidden = PreferenceManager2.getInstance(context).hiddenApps.firstCached()
        val byComponent = apps.associateBy { it.componentName?.flattenToString() }
        return (predictions.allAppsStore.getRanked() + predictions.hotseatStore.getRanked())
            .asSequence()
            .mapNotNull { app.lawnchair.predictions.PredictionAppKey.parse(it) }
            .mapNotNull { byComponent["${it.packageName}/${it.className}"] }
            .filter { it.toComponentKey().toString() !in hidden }
            .distinct()
            .take(MAX_SUGGESTIONS)
            .toList()
    }

    override fun cancel(interruptActiveRequests: Boolean) {
        modelRetryJob?.cancel()
        currentJob?.cancel()
    }

    // LiLaunch (f5290c23): Spotlight sucht nur auf dem Gerät (Kompass) – kein „Im Web suchen“, kein
    // Play Store, kein Link zu den Sucheinstellungen
    @Suppress("UNUSED_PARAMETER")
    private fun generateActionResults(query: String): List<SearchResult.Action> = emptyList()

    private val sectionBuilders: List<SectionBuilder> = listOf(
        SuggestionsSectionBuilder,
        AppsAndShortcutsSectionBuilder,
        CalculationSectionBuilder,
        WebSuggestionsSectionBuilder,
        ContactsSectionBuilder,
        FilesSectionBuilder,
        SettingsSectionBuilder,
        HistorySectionBuilder,
        ActionsSectionBuilder,
        EmptyStateSectionBuilder,
        SearchSettingsSectionBuilder,
    )

    private fun translateToSearchTargets(
        results: List<SearchResult>,
    ): List<SearchTargetCompat> {
        val factory = SearchTargetFactory(context)

        // The new function is just a flatMap. It's declarative and beautiful.
        return sectionBuilders.flatMap { builder ->
            builder.build(context, factory, results)
        }
    }

    private companion object {
        const val MAX_SUGGESTIONS = 8
    }
}
