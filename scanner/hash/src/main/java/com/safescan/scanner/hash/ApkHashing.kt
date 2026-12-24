package com.safescan.scanner.hash

import java.io.File

data class ApkFileHash(
    val file: File,
    val sha256: String,
    val bytesProcessed: Long
)

data class ApkHashReport(
    val packageName: String,
    val files: List<ApkFileHash>
) {
    val allFilesHashed: Boolean
        get() = files.isNotEmpty()
}

/**
 * Hashes the base APK and every split APK path supplied by PackageManager.
 *
 * Each APK is represented independently because a split APK set is not one
 * concatenated file. A caller must treat any exception as an incomplete scan.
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

        val uniquePaths = apkPaths.distinct()
        val results = uniquePaths.map { path ->
            val file = File(path)
            val hash = hasher.hashFile(file)
            ApkFileHash(
                file = file,
                sha256 = hash.sha256,
                bytesProcessed = hash.bytesProcessed
            )
        }

        return ApkHashReport(packageName, results)
    }
}
