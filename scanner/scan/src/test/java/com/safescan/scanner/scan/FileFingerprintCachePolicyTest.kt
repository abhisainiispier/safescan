package com.safescan.scanner.scan

import com.safescan.core.database.entity.FileFingerprintEntity
import org.junit.Assert.assertFalse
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
}
