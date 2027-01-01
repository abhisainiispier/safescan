package com.safescan.scanner.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScanCompletenessPolicyTest {
    @Test fun warningsMakeScanIncompleteEvenWhenEveryListedFileWasRead() {
        assertEquals("COMPLETED_WITH_ERRORS", ScanCompletenessPolicy.status(0, listOf("Skipped folders")))
    }
    @Test fun preservesExplicitTraversalWarningsInHistoryMessage() {
        assertEquals("Skipped 2 folders. Reached limit.", ScanCompletenessPolicy.message(0, listOf("Skipped 2 folders.", "Reached limit.")))
    }
    @Test fun ordinaryScanRemainsCompleted() {
        assertEquals("COMPLETED", ScanCompletenessPolicy.status(0, emptyList()))
        assertNull(ScanCompletenessPolicy.message(0, emptyList()))
    }
}
