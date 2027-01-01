package com.safescan.scanner.scan

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScanRequestStoreTest {
    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun explicitUserCancellationIsMarkedAndRemovedWithoutAffectingOtherRequests() {
        val store = ScanRequestStore(context)
        val requestId = store.save(UserInitiatedScanWorker.KIND_FILES, emptyList(), emptyList())
        try {
            assertEquals(false, store.wasUserCancelled(requestId))
            store.markUserCancelled(requestId)
            assertEquals(true, store.wasUserCancelled(requestId))
            assertNotNull(store.load(requestId))
        } finally {
            store.delete(requestId)
        }
        assertEquals(false, store.wasUserCancelled(requestId))
        assertNull(store.load(requestId))
    }

    @Test
    fun persistsOneThousandDocumentsWithLongNamesAndSmallWorkRequestId() {
        val store = ScanRequestStore(context)
        val documents = List(1_000) { index ->
            SelectedDocument(
                uri = Uri.parse("content://com.example.documents/document/item-$index"),
                displayName = "document-$index-" + "long-name-segment-".repeat(120) + ".apk"
            )
        }
        val warnings = listOf("Folder access warning", "Document limit warning")

        val requestId = store.save(UserInitiatedScanWorker.KIND_FILES, documents, warnings)
        try {
            val restored = store.load(requestId)

            assertNotNull(restored)
            assertEquals(UserInitiatedScanWorker.KIND_FILES, restored?.kind)
            assertEquals(1_000, restored?.documents?.size)
            assertEquals(documents.first(), restored?.documents?.first())
            assertEquals(documents.last(), restored?.documents?.last())
            assertEquals(documents[500].displayName, restored?.documents?.get(500)?.displayName)
            assertEquals(warnings, restored?.warnings)
        } finally {
            store.delete(requestId)
        }

        assertNull(store.load(requestId))
    }
}
