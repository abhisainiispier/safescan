package com.safescan.scanner.scan

import com.safescan.core.database.dao.FileFingerprintDao
import com.safescan.core.database.entity.FileFingerprintEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileFingerprintCachePolicyTest {
    private val fingerprint = FileFingerprintEntity(
        documentUri = "content://provider/document/1",
        displayName = "sample.apk",
        sizeBytes = 4096,
        lastModifiedEpochMillis = 1700000000000,
        sha256 = "a".repeat(64),
        lastScannedAtEpochMillis = 1700000000100,
        lastKnownRiskLevel = "NO_KNOWN_MATCH"
    )

    @Test
    fun reusesFingerprintWhenProviderMetadataIsUnchanged() {
        assertTrue(FileFingerprintCachePolicy.canReuse(fingerprint, 4096, 1700000000000))
    }

    @Test
    fun invalidatesFingerprintWhenSizeOrModifiedTimeChanges() {
        assertFalse(FileFingerprintCachePolicy.canReuse(fingerprint, 4097, 1700000000000))
        assertFalse(FileFingerprintCachePolicy.canReuse(fingerprint, 4096, 1700000000001))
    }

    @Test
    fun doesNotReuseWhenProviderMetadataIsMissingOrInvalid() {
        assertFalse(FileFingerprintCachePolicy.canReuse(fingerprint, null, 1700000000000))
        assertFalse(FileFingerprintCachePolicy.canReuse(fingerprint, 4096, null))
        assertFalse(FileFingerprintCachePolicy.canReuse(fingerprint, -1, 1700000000000))
    }

    @Test
    fun doesNotReuseMalformedCachedDigest() {
        assertFalse(FileFingerprintCachePolicy.canReuse(fingerprint.copy(sha256 = "not-a-digest"), 4096, 1700000000000))
    }

    @Test
    fun doesNotReuseFingerprintReturnedForDifferentDocumentUri() = runBlocking {
        val otherDocument = fingerprint.copy(documentUri = "content://provider/document/other")
        val dao = FailingFingerprintDao().apply { saved = otherDocument }

        assertNull(
            FileFingerprintCachePolicy.findReusable(
                dao,
                fingerprint.documentUri,
                fingerprint.sizeBytes,
                fingerprint.lastModifiedEpochMillis
            )
        )
    }

    @Test
    fun cacheLookupFailureReturnsNullSoCallerCanHashNormally() = runBlocking {
        val dao = FailingFingerprintDao(failReads = true)
        assertNull(FileFingerprintCachePolicy.findReusable(dao, fingerprint.documentUri, 4096, 1700000000000))
    }

    @Test
    fun cacheSaveFailureDoesNotEscapeAndInvalidateScan() = runBlocking {
        val dao = FailingFingerprintDao(failWrites = true)
        FileFingerprintCachePolicy.saveBestEffort(dao, fingerprint)
        assertNull(dao.saved)
    }

    @Test
    fun cacheLookupCancellationIsPropagated() = runBlocking {
        val dao = FailingFingerprintDao(failReads = true, cancellation = true)
        var propagated = false
        try {
            FileFingerprintCachePolicy.findReusable(dao, fingerprint.documentUri, 4096, 1700000000000)
        } catch (_: CancellationException) {
            propagated = true
        }
        assertTrue(propagated)
    }

    @Test
    fun cacheSaveCancellationIsPropagated() = runBlocking {
        val dao = FailingFingerprintDao(failWrites = true, cancellation = true)
        var propagated = false
        try {
            FileFingerprintCachePolicy.saveBestEffort(dao, fingerprint)
        } catch (_: CancellationException) {
            propagated = true
        }
        assertTrue(propagated)
    }

    private class FailingFingerprintDao(
        private val failReads: Boolean = false,
        private val failWrites: Boolean = false,
        private val cancellation: Boolean = false
    ) : FileFingerprintDao {
        var saved: FileFingerprintEntity? = null

        override suspend fun save(fingerprint: FileFingerprintEntity) {
            if (failWrites) {
                if (cancellation) throw CancellationException("test cancellation")
                throw IllegalStateException("test write failure")
            }
            saved = fingerprint
        }

        override suspend fun find(documentUri: String): FileFingerprintEntity? {
            if (failReads) {
                if (cancellation) throw CancellationException("test cancellation")
                throw IllegalStateException("test read failure")
            }
            return saved?.takeIf { it.documentUri == documentUri }
        }

        override fun observeAll(): Flow<List<FileFingerprintEntity>> = emptyFlow()
        override suspend fun delete(documentUri: String) { if (saved?.documentUri == documentUri) saved = null }
        override suspend fun clear() { saved = null }
    }
}
