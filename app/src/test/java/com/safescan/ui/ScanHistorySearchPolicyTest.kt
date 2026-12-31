package com.safescan.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanHistorySearchPolicyTest {
    private val finding = ScanHistorySearchPolicy.FindingSearchFields(
        displayName = "Banking sample.apk",
        packageName = "com.example.banking",
        threatName = "Android.Trojan.Test",
        reason = "Signature matched known threat",
        sha256 = "a".repeat(64)
    )

    private fun matches(query: String) = ScanHistorySearchPolicy.matches(
        query = query,
        scanType = "FILE",
        status = "COMPLETED_WITH_ERRORS",
        errorMessage = "One document was not accessible",
        findings = listOf(finding)
    )

    @Test
    fun searchesDisplayNamePackageThreatAndHash() {
        assertTrue(matches("Banking sample.apk"))
        assertTrue(matches("com.example.banking"))
        assertTrue(matches("Android.Trojan.Test"))
        assertTrue(matches("a".repeat(64)))
    }

    @Test
    fun searchesScanTypeStatusErrorAndReason() {
        assertTrue(matches("FILE"))
        assertTrue(matches("completed_with_errors"))
        assertTrue(matches("not accessible"))
        assertTrue(matches("signature matched"))
    }

    @Test
    fun ignoresCaseAndSurroundingWhitespace() {
        assertTrue(matches("  ANDROID.TROJAN.TEST  "))
    }

    @Test
    fun blankQueryMatchesAndUnknownTextDoesNot() {
        assertTrue(matches("   "))
        assertFalse(matches("definitely-not-present"))
    }
}
