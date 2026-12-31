package com.safescan.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanHistorySearchPolicyTest {
    private val finding = ScanHistorySearchPolicy.FindingSearchFields(
        displayName = "Banking sample.apk",
        packageName = "com.example.banking",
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
    fun searchesDisplayNamePackageAndHash() {
        assertTrue(matches("Banking sample.apk"))
        assertTrue(matches("com.example.banking"))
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
    fun supportsMultipleSearchTermsAcrossDifferentFields() {
        assertTrue(matches("banking completed_with_errors"))
        assertTrue(matches("sample.apk com.example.banking"))
        assertFalse(matches("banking malware-that-is-not-present"))
    }

    @Test
    fun ignoresCaseAndSurroundingWhitespaceForPersistedFields() {
        assertTrue(matches("  BANKING SAMPLE.APK  "))
    }

    @Test
    fun blankQueryMatchesAndUnknownTextDoesNot() {
        assertTrue(matches("   "))
        assertFalse(matches("definitely-not-present"))
    }
}
