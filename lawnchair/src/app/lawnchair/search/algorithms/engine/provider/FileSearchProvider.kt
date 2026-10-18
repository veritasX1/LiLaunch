package app.lawnchair.search.algorithms.engine.provider

import android.content.Context
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.search.algorithms.data.FileInfo
import app.lawnchair.search.algorithms.engine.SearchProvider
import app.lawnchair.search.algorithms.engine.SearchResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

// LiLaunch: Lawnchair durchsuchte über MediaStore alle Dateien, Fotos/Videos und Musik (Zugriff auf alle
// Dateien bzw. READ_MEDIA_*). Hier nur die Ordner, die man selbst über die Systemauswahl freigegeben hat.
object FileSearchProvider : SearchProvider {
    override val id = "Files"

    override fun search(
        context: Context,
        query: String,
    ): Flow<List<SearchResult>> = flow {
        val prefs = PreferenceManager.getInstance(context)
        if (query.isBlank() || !prefs.searchResultFilesToggle.get()) {
            emit(emptyList())
            return@flow
        }

        val maxResults = PreferenceManager2.getInstance(context).maxFileResultCount.firstCached()
        val results = FileSearchFolders.search(context, query, maxResults).map { entry ->
            SearchResult.File(
                FileInfo(
                    fileId = entry.documentId,
                    path = entry.uri.toString(),
                    name = entry.name,
                    size = entry.size,
                    dateModified = entry.lastModified,
                    mimeType = entry.mimeType,
                ),
            )
        }
        emit(results)
    }
}
