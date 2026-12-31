package com.safescan.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanHistoryFilterPolicyTest {
    @Test
    fun filtersThreatsByDetectionCountOrMaliciousFinding() {
        assertTrue(ScanHistoryFilterPolicy.matches("DETECTIONS", 1, "COMPLETED", false, emptyList()))
        assertTrue(ScanHistoryFilterPolicy.matches("DETECTIONS", 0, "COMPLETED", false, listOf("MALICIOUS")))
        assertFalse(ScanHistoryFilterPolicy.matches("DETECTIONS", 0, "COMPLETED", false, listOf("NO_KNOWN_MATCH")))
    }

    @Test
    fun filtersNoKnownMatchSeparatelyFromNotScanned() {
        assertTrue(ScanHistoryFilterPolicy.matches("NO_KNOWN_MATCH", 0, "COMPLETED", false, listOf("NO_KNOWN_MATCH")))
        assertFalse(ScanHistoryFilterPolicy.matches("NO_KNOWN_MATCH", 0, "COMPLETED", false, listOf("NOT_SCANNED")))
        assertTrue(ScanHistoryFilterPolicy.matches("NOT_SCANNED", 0, "COMPLETED_WITH_ERRORS", false, listOf("NOT_SCANNED")))
    }

    @Test
    fun keepsCancelledAndNeedsReviewFilters() {
        assertTrue(ScanHistoryFilterPolicy.matches("CANCELLED", 0, "CANCELLED", false, emptyList()))
        assertTrue(ScanHistoryFilterPolicy.matches("NEEDS_REVIEW", 0, "COMPLETED", true, emptyList()))
    }

    @Test
    fun allFilterIncludesAnyScan() {
        assertTrue(ScanHistoryFilterPolicy.matches("ALL", 0, "FAILED", true, listOf("NOT_SCANNED")))
    }
}
