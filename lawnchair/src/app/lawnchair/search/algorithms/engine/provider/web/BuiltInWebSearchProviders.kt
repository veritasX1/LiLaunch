package app.lawnchair.search.algorithms.engine.provider.web

import android.net.Uri
import com.android.launcher3.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

// LiLaunch: Die Anbieter holen keine Suchvorschläge mehr aus dem Netz (Lawnchair: Retrofit-Abfragen bei
// Google, DuckDuckGo, Startpage, Kagi). Übrig bleibt nur die Adresse, mit der der Browser sucht.

object GoogleWebSearchProvider : WebSearchProvider {
    override val label = R.string.search_provider_google

    override val iconRes = R.drawable.ic_super_g_color

    override val id: String = "google"

    override fun getSuggestions(query: String): Flow<List<String>> = flowOf(emptyList())

    override fun getSearchUrl(query: String): String {
        val encodedQuery = Uri.encode(query)
        return "https://google.com/search?q=$encodedQuery"
    }

    override fun toString(): String = id
}

object DuckDuckGoWebSearchProvider : WebSearchProvider {
    override val label = R.string.search_provider_duckduckgo

    override val iconRes = R.drawable.ic_duckduckgo

    override val id: String = "duckduckgo"

    override fun getSuggestions(query: String): Flow<List<String>> = flowOf(emptyList())

    override fun getSearchUrl(query: String): String {
        val encodedQuery = Uri.encode(query)
        return "https://duckduckgo.com/?q=$encodedQuery"
    }

    override fun toString(): String = id
}

object StartPageWebSearchProvider : WebSearchProvider {
    override val label = R.string.search_provider_startpage

    override val iconRes = R.drawable.ic_startpage

    override val id: String = "startpage"

    override fun getSuggestions(query: String): Flow<List<String>> = flowOf(emptyList())

    override fun getSearchUrl(query: String): String {
        val encodedQuery = Uri.encode(query)
        return "https://www.startpage.com/do/search?query=$encodedQuery&cat=web"
    }

    override fun toString(): String = id
}

object StartPageEUWebSearchProvider : WebSearchProvider {
    override val label = R.string.search_provider_startpage_eu

    override val iconRes = R.drawable.ic_startpage

    override val id: String = "startpage-eu"

    override fun getSuggestions(query: String): Flow<List<String>> = flowOf(emptyList())

    override fun getSearchUrl(query: String): String {
        val encodedQuery = Uri.encode(query)
        return "https://eu.startpage.com/do/search?query=$encodedQuery&cat=web"
    }

    override fun toString(): String = id
}

object KagiWebSearchProvider : WebSearchProvider {
    override val label = R.string.search_provider_kagi

    override val iconRes = R.drawable.ic_kagi

    override val id: String = "kagi"

    override fun getSuggestions(query: String): Flow<List<String>> = flowOf(emptyList())

    override fun getSearchUrl(query: String): String {
        val encodedQuery = Uri.encode(query)
        return "https://kagi.com/search?q=$encodedQuery"
    }

    override fun toString(): String = id
}
