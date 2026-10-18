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

package app.lawnchair.search.algorithms.engine.provider

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/**
 * LiLaunch: Ordner für die Dateisuche, die man selbst über die Systemauswahl (SAF) freigegeben hat.
 *
 * Die Liste ist genau die der dauerhaften Freigaben, die Android für LiLaunch speichert –
 * LiLaunch führt keine eigene. Entfernen gibt die Freigabe im System zurück. Durchsucht wird
 * nur innerhalb dieser Ordner, nach Dateinamen.
 */
object FileSearchFolders {
    private const val TAG = "FileSearchFolders"

    // Obergrenzen, damit die Suche bei großen Ordnern schnell bleibt
    private const val MAX_ENTRIES_PER_FOLDER = 20_000
    private const val MAX_DEPTH = 12
    private const val INDEX_MAX_AGE_MS = 2 * 60 * 1000L

    data class Entry(
        val uri: Uri,
        val documentId: String,
        val name: String,
        val mimeType: String?,
        val size: Long,
        val lastModified: Long,
    )

    private class Index(val builtAt: Long, val entries: List<Entry>)

    private val indexes = mutableMapOf<Uri, Index>()

    private val _folders = MutableStateFlow<List<Uri>>(emptyList())

    /** Freigegebene Ordner (Tree-URIs), wird nach [refresh], [add] und [remove] aktualisiert. */
    val folders: StateFlow<List<Uri>> = _folders

    fun refresh(context: Context): List<Uri> {
        val list = context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) }
            .map { it.uri }
        _folders.value = list
        synchronized(indexes) { indexes.keys.retainAll(list.toSet()) }
        return list
    }

    fun add(context: Context, treeUri: Uri) {
        context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        refresh(context)
    }

    fun remove(context: Context, treeUri: Uri) {
        try {
            context.contentResolver.releasePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            Log.w(TAG, "Freigabe war schon weg: $treeUri", e)
        }
        synchronized(indexes) { indexes.remove(treeUri) }
        refresh(context)
    }

    /** Anzeigename des Ordners (z. B. „Download“), sonst der letzte Teil der Adresse. */
    fun label(context: Context, treeUri: Uri): String {
        val rootDoc = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
        return try {
            context.contentResolver.query(rootDoc, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Name nicht lesbar: $treeUri", e)
            null
        } ?: DocumentsContract.getTreeDocumentId(treeUri).substringAfterLast(':').ifBlank { treeUri.toString() }
    }

    suspend fun search(context: Context, query: String, maxResults: Int): List<Entry> = withContext(Dispatchers.IO) {
        val needle = query.trim()
        if (needle.isEmpty()) return@withContext emptyList()
        refresh(context).asSequence()
            .flatMap { index(context, it).asSequence() }
            .filter { it.mimeType != Document.MIME_TYPE_DIR && it.name.contains(needle, ignoreCase = true) }
            .sortedByDescending { it.lastModified }
            .take(maxResults)
            .toList()
    }

    private fun index(context: Context, treeUri: Uri): List<Entry> {
        val now = System.currentTimeMillis()
        synchronized(indexes) {
            indexes[treeUri]?.takeIf { now - it.builtAt < INDEX_MAX_AGE_MS }?.let { return it.entries }
        }
        val entries = buildIndex(context, treeUri)
        synchronized(indexes) { indexes[treeUri] = Index(now, entries) }
        return entries
    }

    private fun buildIndex(context: Context, treeUri: Uri): List<Entry> {
        val projection = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
        )
        val entries = mutableListOf<Entry>()
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(DocumentsContract.getTreeDocumentId(treeUri) to 0)
        try {
            while (queue.isNotEmpty() && entries.size < MAX_ENTRIES_PER_FOLDER) {
                val (parentId, depth) = queue.removeFirst()
                val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
                context.contentResolver.query(children, projection, null, null, null)?.use { c ->
                    while (c.moveToNext() && entries.size < MAX_ENTRIES_PER_FOLDER) {
                        val id = c.getString(0) ?: continue
                        val name = c.getString(1) ?: continue
                        if (name.startsWith(".")) continue
                        val mime = c.getString(2)
                        entries += Entry(
                            uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id),
                            documentId = id,
                            name = name,
                            mimeType = mime,
                            size = if (c.isNull(3)) 0 else c.getLong(3),
                            lastModified = if (c.isNull(4)) 0 else c.getLong(4),
                        )
                        if (mime == Document.MIME_TYPE_DIR && depth < MAX_DEPTH) queue.add(id to depth + 1)
                    }
                }
            }
        } catch (e: Exception) {
            // Freigabe entzogen, Speicher entfernt o. Ä.: was bis hierher gelesen wurde, bleibt
            Log.w(TAG, "Ordner nicht vollständig lesbar: $treeUri", e)
        }
        return entries
    }
}
