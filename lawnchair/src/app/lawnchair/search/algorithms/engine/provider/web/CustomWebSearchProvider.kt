package app.lawnchair.search.algorithms.engine.provider.web

import android.content.Context
import android.net.Uri
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import com.android.launcher3.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * A WebSearchProvider that uses user-defined URLs for searching and suggestions.
 */
object CustomWebSearchProvider : WebSearchProvider {
    override val id: String = "custom"

    /**
     * The label for this search provider.
     *
     * This label is dynamic. If the user provides a name for the custom search provider,
     * that name will be used. Otherwise, a default label will be used.
     *
     * Note: This property returns a raw [String], not a `@StringRes`. The UI layer
     * is responsible for handling this and displaying the appropriate string resource
     * if the user-provided name is not available.
     *
     * For simplicity in the [WebSearchProvider] interface, this property points to a
     * generic string resource ([R.string.search_provider_custom]) as a fallback.
     */
    override val label: Int = R.string.search_provider_custom

    override val iconRes: Int = R.drawable.ic_search

    private var searchUrlTemplate: String = ""
    private var suggestionsUrlTemplate: String = ""
    private var displayName: String = ""

    fun getDisplayName(): String = displayName

    override fun configure(context: Context): WebSearchProvider {
        val prefs = PreferenceManager2.getInstance(context)
        searchUrlTemplate = prefs.webSuggestionProviderUrl.firstCached()
        suggestionsUrlTemplate = prefs.webSuggestionProviderSuggestionsUrl.firstCached()
        displayName = prefs.webSuggestionProviderName.firstCached()
        return this
    }

    // LiLaunch: keine Vorschläge aus dem Netz, auch nicht von eigenen Anbietern
    override fun getSuggestions(query: String): Flow<List<String>> = flowOf(emptyList())

    override fun getSearchUrl(query: String): String {
        if (searchUrlTemplate.isBlank()) {
            // Fallback to a default search engine if the user's template is invalid.
            return GoogleWebSearchProvider.getSearchUrl(query)
        }
        val encodedQuery = Uri.encode(query)
        return searchUrlTemplate.replace("%s", encodedQuery)
    }

    override fun toString(): String = id
}
