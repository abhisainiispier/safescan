package com.safescan.ui

/** Aggregated finding outcomes; unknown or missing verdicts are never counted as clean. */
internal data class ScanHistoryVerdictSummary(
    val confirmedThreats: Int,
    val noKnownMatch: Int,
    val notScanned: Int
) {
    companion object {
        fun from(riskLevels: Iterable<String>): ScanHistoryVerdictSummary {
            var threats = 0
            var noMatch = 0
            var unchecked = 0
            riskLevels.forEach { risk ->
                when (risk.uppercase()) {
                    "MALICIOUS" -> threats++
                    "NO_KNOWN_MATCH" -> noMatch++
                    "NOT_SCANNED" -> unchecked++
                }
            }
            return ScanHistoryVerdictSummary(threats, noMatch, unchecked)
        }
    }
}
