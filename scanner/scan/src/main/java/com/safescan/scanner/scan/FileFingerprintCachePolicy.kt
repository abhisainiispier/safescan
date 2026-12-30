package com.safescan.scanner.scan

import com.safescan.core.database.entity.FileFingerprintEntity

/** Only reuse a fingerprint when the provider supplies stable size and modified-time metadata. */
internal object FileFingerprintCachePolicy {
    fun canReuse(cached: FileFingerprintEntity?, sizeBytes: Long?, lastModifiedEpochMillis: Long?): Boolean {
        if (cached == null || sizeBytes == null || lastModifiedEpochMillis == null) return false
        if (sizeBytes < 0 || lastModifiedEpochMillis < 0) return false
        return cached.sizeBytes == sizeBytes &&
            cached.lastModifiedEpochMillis == lastModifiedEpochMillis &&
            cached.sha256.matches(Regex("[0-9a-fA-F]{64}"))
    }
}
