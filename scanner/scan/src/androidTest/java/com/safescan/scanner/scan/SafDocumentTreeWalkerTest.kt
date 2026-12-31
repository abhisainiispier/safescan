package com.safescan.scanner.scan

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

@RunWith(AndroidJUnit4::class)
class SafDocumentTreeWalkerTest {
    private val walker = SafDocumentTreeWalker()
    private val resolver
        get() = ApplicationProvider.getApplicationContext<Context>().contentResolver

    @Test
    fun rejectsNegativeDepthBeforeQueryingProvider() = runBlocking {
        val error = captureFailure {
            walker.listFiles(resolver, treeUri(), maxDepth = -1)
        }
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun rejectsZeroDocumentLimitBeforeQueryingProvider() = runBlocking {
        val error = captureFailure {
            walker.listFiles(resolver, treeUri(), maxDocuments = 0)
        }
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun rejectsNonTreeUriBeforeQueryingProvider() = runBlocking {
        val error = captureFailure {
            walker.listFiles(resolver, Uri.parse("content://com.safescan.test.documents/document/root"))
        }
        assertTrue(error is IllegalArgumentException)
    }

    private fun treeUri(): Uri =
        Uri.parse("content://com.safescan.test.documents/tree/root")

    private suspend fun captureFailure(block: suspend () -> Unit): Throwable? =
        try {
            block()
            null
        } catch (error: Throwable) {
            error
        }
}
