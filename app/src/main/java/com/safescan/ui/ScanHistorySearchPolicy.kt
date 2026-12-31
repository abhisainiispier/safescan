package com.safescan.ui

/** Case-insensitive search across scan metadata and persisted finding details. */
internal object ScanHistorySearchPolicy {
    data class FindingSearchFields(
        val displayName: String,
        val packageName: String?,
        val threatName: String?,
        val reason: String,
        val sha256: String?
    )

    fun matches(
        query: String,
        scanType: String,
        status: String,
        errorMessage: String?,
        findings: Iterable<FindingSearchFields>
    ): Boolean {
        val term = query.trim()
        if (term.isEmpty()) return true
        if (listOf(scanType, status, errorMessage.orEmpty()).any { it.contains(term, ignoreCase = true) }) {
            return true
        }
        return findings.any { finding ->
            listOf(
                finding.displayName,
                finding.packageName.orEmpty(),
                finding.threatName.orEmpty(),
                finding.reason,
                finding.sha256.orEmpty()
            ).any { it.contains(term, ignoreCase = true) }
        }
    }
}
