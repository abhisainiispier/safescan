package com.safescan.scanner.hash

import com.safescan.core.database.entity.FileFingerprintEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FingerprintCachePolicyTest {
    private val metadata = FileMetadata(
        documentUri = "content://provider/document/1",
        displayName = "sample.txt",
        sizeBytes = 100L,
        lastModifiedEpochMillis = 500L
    )

    private val cached = FileFingerprintEntity(
        documentUri = metadata.documentUri,
        displayName = metadata.displayName,
        sizeBytes = metadata.sizeBytes,
        lastModifiedEpochMillis = metadata.lastModifiedEpochMillis,
        sha256 = "a".repeat(64),
        lastScannedAtEpochMillis = 600L,
        lastKnownRiskLevel = "NONE"
    )

    @Test
    fun reusesCacheWhenUriSizeAndTimestampMatch() {
        assertTrue(FingerprintCachePolicy.canReuse(metadata, cached))
    }

    @Test
    fun rejectsCacheWhenSizeChanges() {
        assertFalse(
            FingerprintCachePolicy.canReuse(metadata.copy(sizeBytes = 101L), cached)
        )
    }

    @Test
    fun rejectsCacheWhenTimestampChanges() {
        assertFalse(
            FingerprintCachePolicy.canReuse(
                metadata.copy(lastModifiedEpochMillis = 501L),
                cached
            )
        )
    }

    @Test
    fun rejectsCacheWhenProviderHasNoTimestamp() {
        assertFalse(
            FingerprintCachePolicy.canReuse(
                metadata.copy(lastModifiedEpochMillis = null),
                cached.copy(lastModifiedEpochMillis = null)
            )
        )
    }

    @Test
    fun rejectsMalformedCachedHash() {
        assertFalse(
            FingerprintCachePolicy.canReuse(
                metadata,
                cached.copy(sha256 = "invalid")
            )
        )
    }

    @Test
    fun rejectsMissingCache() {
        assertFalse(FingerprintCachePolicy.canReuse(metadata, null))
    }
}
