package com.safescan.ui

import org.junit.Assert.assertTrue
import org.junit.Test

class ScanFindingGuidanceTest {
    @Test
    fun recommendsRestoringAccessForPermissionFailures() {
        assertTrue(
            ScanFindingGuidance.forReason("Could not read document: SecurityException")
                .contains("Grant access")
        )
    }

    @Test
    fun recommendsReselectingMissingFiles() {
        assertTrue(
            ScanFindingGuidance.forReason("FileNotFoundException")
                .contains("moved or been deleted")
        )
    }

    @Test
    fun recommendsCheckingDefinitionsForSignatureLookupFailures() {
        assertTrue(
            ScanFindingGuidance.forReason("signature database unavailable: IllegalStateException")
                .contains("virus definitions")
        )
    }

    @Test
    fun providesSafeFallbackForUnknownErrors() {
        assertTrue(
            ScanFindingGuidance.forReason("Unexpected provider error")
                .contains("still available and accessible")
        )
    }
}
