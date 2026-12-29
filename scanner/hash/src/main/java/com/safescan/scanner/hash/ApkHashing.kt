package com.safescan.scanner.hash

import java.io.File
import kotlinx.coroutines.CancellationException

data class ApkFileHash(
    val file: File,
    val sha256: String,
    val bytesProcessed: Long
)

data class ApkFileFailure(
    val file: File,
    val reason: String
)

data class ApkHashReport(
    val packageName: String,
    val files: List<ApkFileHash>,
    val failures: List<ApkFileFailure>
) {
    val allFilesHashed: Boolean
        get() = files.isNotEmpty() && failures.isEmpty()
}

/**
 * Hashes the base APK and every split APK independently. A failure for one
 * split does not prevent the remaining APKs from being checked.
 */
class ApkHashing(
    private val hasher: Sha256Hasher
) {
    suspend fun hashApkSet(
        packageName: String,
        apkPaths: List<String>
    ): ApkHashReport {
        require(packageName.isNotBlank()) { "packageName must not be blank" }
        require(apkPaths.isNotEmpty()) { "At least one APK path is required" }

        val files = mutableListOf<ApkFileHash>()
        val failures = mutableListOf<ApkFileFailure>()
        for (path in apkPaths.distinct()) {
            val file = File(path)
            try {
                val hash = hasher.hashFile(file)
                files += ApkFileHash(
                    file = file,
                    sha256 = hash.sha256,
                    bytesProcessed = hash.bytesProcessed
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                failures += ApkFileFailure(
                    file = file,
                    reason = error.message ?: error.javaClass.simpleName
                )
            }
        }

        return ApkHashReport(packageName, files, failures)
    }
}
