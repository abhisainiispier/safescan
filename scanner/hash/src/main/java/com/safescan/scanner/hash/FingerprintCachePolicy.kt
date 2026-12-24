package com.safescan.scanner.hash

import com.safescan.core.database.entity.FileFingerprintEntity
import com.safescan.core.database.util.Sha256Format

data class FileMetadata(
    val documentUri: String,
    val displayName: String,
    val sizeBytes: Long,
    val lastModifiedEpochMillis: Long?
)

/**
 * A cached digest may be reused only when the persisted URI, size and
 * modification timestamp still match and the stored digest is well-formed.
 *
 * If a provider does not expose a modification timestamp, the cache is
 * deliberately not reused: size alone cannot prove file contents are unchanged.
 */
object FingerprintCachePolicy {
    fun canReuse(
        current: FileMetadata,
        cached: FileFingerprintEntity?
    ): Boolean {
        if (cached == null) return false
        if (current.lastModifiedEpochMillis == null) return false

        return cached.documentUri == current.documentUri &&
            cached.sizeBytes == current.sizeBytes &&
            cached.lastModifiedEpochMillis == current.lastModifiedEpochMillis &&
            Sha256Format.isValid(cached.sha256)
    }
}
