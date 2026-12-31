package com.safescan.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanHistoryVerdictSummaryTest {
    @Test
    fun countsThreatsNoMatchAndUncheckedSeparately() {
        val summary = ScanHistoryVerdictSummary.from(
            listOf("MALICIOUS", "NO_KNOWN_MATCH", "NOT_SCANNED", "NO_KNOWN_MATCH", "COMPLETED")
        )
        assertEquals(1, summary.confirmedThreats)
        assertEquals(2, summary.noKnownMatch)
        assertEquals(1, summary.notScanned)
    }

    @Test
    fun treatsRiskLabelsCaseInsensitively() {
        val summary = ScanHistoryVerdictSummary.from(listOf("malicious", "no_known_match", "not_scanned"))
        assertEquals(1, summary.confirmedThreats)
        assertEquals(1, summary.noKnownMatch)
        assertEquals(1, summary.notScanned)
    }

    @Test
    fun doesNotCountUnknownStatusesAsNoKnownMatch() {
        val summary = ScanHistoryVerdictSummary.from(listOf("UNKNOWN", "FAILED", "COMPLETED_WITH_ERRORS"))
        assertEquals(0, summary.confirmedThreats)
        assertEquals(0, summary.noKnownMatch)
        assertEquals(0, summary.notScanned)
    }
}
