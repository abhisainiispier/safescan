package com.safescan.scanner.scan

import com.safescan.core.database.dao.FileFingerprintDao
import com.safescan.core.database.entity.FileFingerprintEntity
import kotlinx.coroutines.CancellationException

/** Only reuse a fingerprint when the provider supplies stable size and modified-time metadata. */
internal object FileFingerprintCachePolicy {
    fun canReuse(cached: FileFingerprintEntity?, sizeBytes: Long?, lastModifiedEpochMillis: Long?): Boolean {
        if (cached == null || sizeBytes == null || lastModifiedEpochMillis == null) return false
        if (sizeBytes < 0 || lastModifiedEpochMillis < 0) return false
        return cached.sizeBytes == sizeBytes &&
            cached.lastModifiedEpochMillis == lastModifiedEpochMillis &&
            cached.sha256.matches(Regex("[0-9a-fA-F]{64}"))
    }

    /** A cache read is an optimization: database errors must fall back to hashing. */
    suspend fun findReusable(
        dao: FileFingerprintDao,
        documentUri: String,
        sizeBytes: Long?,
        lastModifiedEpochMillis: Long?
    ): FileFingerprintEntity? = try {
        dao.find(documentUri)?.takeIf {
            it.documentUri == documentUri && canReuse(it, sizeBytes, lastModifiedEpochMillis)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    /** Cache writes must not turn a completed scan into a failed scan. */
    suspend fun saveBestEffort(dao: FileFingerprintDao, fingerprint: FileFingerprintEntity) {
        try {
            dao.save(fingerprint)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The scan verdict remains valid even when the optimization cannot be persisted.
        }
    }
}
