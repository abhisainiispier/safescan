package com.safescan.scanner.scan

import android.net.Uri

data class InstalledApk(
    val packageName: String,
    val displayName: String,
    val apkPaths: List<String>
)

data class SelectedDocument(
    val uri: Uri,
    val displayName: String
)

enum class ScanRisk { MALICIOUS, KNOWN_BENIGN, NO_KNOWN_MATCH, NOT_SCANNED }

enum class ScanKind(val databaseValue: String) { QUICK("QUICK"), FILE("FILE") }

sealed interface ScanProgress {
    data class Started(val scanId: String, val totalItems: Int) : ScanProgress
    data class ItemCompleted(val scanId: String, val completed: Int, val total: Int, val name: String, val risk: ScanRisk) : ScanProgress
    data class Finished(val scanId: String, val scanned: Int, val detections: Int, val errors: Int) : ScanProgress
}
