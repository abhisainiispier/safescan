package com.safescan.scanner.scan

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import java.util.ArrayDeque
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Enumerates regular files below a user-selected SAF tree.
 * Providers may expose virtual or unreadable documents; those are left for the
 * scan coordinator to report as NOT_SCANNED if the caller includes them.
 */
data class SafDocumentTreeWalkResult(
    val documents: List<SelectedDocument>,
    val skippedFolders: Int,
    val reachedDocumentLimit: Boolean
) {
    fun warnings(): List<String> = buildList {
        if (skippedFolders > 0) add("$skippedFolders folder(s) could not be fully traversed because of access or depth limits.")
        if (reachedDocumentLimit) add("The folder scan reached its maximum document limit; some files were not checked.")
    }
}

class SafDocumentTreeWalker @Inject constructor() {
    suspend fun listFiles(
        resolver: ContentResolver,
        treeUri: Uri,
        maxDepth: Int = DEFAULT_MAX_DEPTH,
        maxDocuments: Int = DEFAULT_MAX_DOCUMENTS
    ): SafDocumentTreeWalkResult {
        require(maxDepth >= 0) { "maxDepth must not be negative" }
        require(maxDocuments > 0) { "maxDocuments must be positive" }
        require(DocumentsContract.isTreeUri(treeUri)) { "A SAF tree URI is required" }

        val coroutineContext = currentCoroutineContext()
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        val queue = ArrayDeque<Node>()
        queue.add(Node(rootId, 0))
        val visited = HashSet<String>()
        val visitedFiles = HashSet<String>()
        val results = ArrayList<SelectedDocument>()
        var skippedFolders = 0
        var reachedDocumentLimit = false

        while (queue.isNotEmpty() && results.size < maxDocuments) {
            coroutineContext.ensureActive()
            val node = queue.removeFirst()
            if (!visited.add(node.documentId) || node.depth > maxDepth) continue

            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                node.documentId
            )
            try {
                withContext(Dispatchers.IO) {
                resolver.query(
                    childrenUri,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        coroutineContext.ensureActive()
                        if (results.size >= maxDocuments) {
                            reachedDocumentLimit = true
                            break
                        }
                        val id = cursor.getStringOrNull(
                            cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                        ) ?: continue
                        val name = cursor.getStringOrNull(
                            cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                        ) ?: id
                        val mime = cursor.getStringOrNull(
                            cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                        )
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (node.depth < maxDepth) queue.add(Node(id, node.depth + 1))
                            else skippedFolders++
                        } else {
                            val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                            if (visitedFiles.add(documentUri.toString())) {
                                results.add(SelectedDocument(documentUri, name))
                            }
                        }
                    }
                }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                skippedFolders++
            }
        }
        if (results.size >= maxDocuments && queue.isNotEmpty()) reachedDocumentLimit = true
        // Do not report a successful enumeration if cancellation arrived as the
        // final provider query was completing or the traversal reached its limit.
        coroutineContext.ensureActive()
        return SafDocumentTreeWalkResult(results, skippedFolders, reachedDocumentLimit)
    }

    private data class Node(val documentId: String, val depth: Int)

    private fun Cursor.getStringOrNull(index: Int): String? =
        if (index >= 0 && !isNull(index)) getString(index) else null

    companion object {
        const val DEFAULT_MAX_DEPTH = 32
        const val DEFAULT_MAX_DOCUMENTS = 20_000
    }
}
