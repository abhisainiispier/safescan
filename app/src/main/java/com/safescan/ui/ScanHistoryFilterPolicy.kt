package com.safescan.ui

/** Scan-level filters based on persisted item verdicts and session outcome. */
internal object ScanHistoryFilterPolicy {
    fun matches(
        filter: String,
        detectionCount: Int,
        status: String,
        hasError: Boolean,
        findingRiskLevels: Iterable<String>
    ): Boolean {
        val risks = findingRiskLevels.map { it.uppercase() }
        return when (filter) {
            "DETECTIONS" -> detectionCount > 0 || risks.any { it == "MALICIOUS" }
            "NO_KNOWN_MATCH" -> risks.any { it == "NO_KNOWN_MATCH" }
            "NOT_SCANNED" -> risks.any { it == "NOT_SCANNED" }
            "CANCELLED" -> status.equals("CANCELLED", ignoreCase = true)
            "NEEDS_REVIEW" -> hasError || risks.any { it == "NOT_SCANNED" } ||
                status.uppercase() in setOf("COMPLETED_WITH_ERRORS", "CANCELLED", "FAILED", "ERROR")
            else -> true
        }
    }
}
