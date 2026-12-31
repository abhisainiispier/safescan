package com.safescan.ui

/** Case-insensitive search across scan metadata and persisted finding details. */
internal object ScanHistorySearchPolicy {
    data class FindingSearchFields(
        val displayName: String,
        val packageName: String?,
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
        val tokens = query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return true
        val searchableFields = buildList {
            add(scanType)
            add(status)
            add(errorMessage.orEmpty())
            findings.forEach { finding ->
                add(finding.displayName)
                add(finding.packageName.orEmpty())
                add(finding.reason)
                add(finding.sha256.orEmpty())
            }
        }
        // Every token must match at least one persisted field; tokens may match different fields.
        return tokens.all { token ->
            searchableFields.any { field -> field.contains(token, ignoreCase = true) }
        }
    }
}
