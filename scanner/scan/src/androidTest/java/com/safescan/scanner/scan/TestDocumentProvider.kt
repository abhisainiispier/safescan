package com.safescan.scanner.scan

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

internal object TestDocumentStore {
    lateinit var file: File
    val unreadableIds = mutableSetOf<String>()
    var openCount = 0

    fun reset() {
        unreadableIds.clear()
        openCount = 0
    }
}

class TestDocumentProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val columns = projection ?: arrayOf(OpenableColumns.SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        return MatrixCursor(columns).apply {
            addRow(columns.map { column ->
                when (column) {
                    OpenableColumns.SIZE -> TestDocumentStore.file.length()
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED -> TestDocumentStore.file.lastModified()
                    else -> null
                }
            })
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (uri.lastPathSegment in TestDocumentStore.unreadableIds) {
            throw FileNotFoundException("Test document is unreadable")
        }
        TestDocumentStore.openCount++
        return ParcelFileDescriptor.open(TestDocumentStore.file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = "application/vnd.android.package-archive"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
