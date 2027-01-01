package com.safescan.scanner.scan

import org.junit.Assert.assertEquals
import org.junit.Test

class SafDocumentTreeWalkResultTest {
    @Test fun reportsSkippedFolders() {
        val result = SafDocumentTreeWalkResult(emptyList(), skippedFolders = 2, reachedDocumentLimit = false)
        assertEquals(1, result.warnings().size)
        assertEquals(true, result.warnings().single().contains("2 folder"))
    }
    @Test fun reportsReachedDocumentLimit() {
        val result = SafDocumentTreeWalkResult(emptyList(), skippedFolders = 0, reachedDocumentLimit = true)
        assertEquals(1, result.warnings().size)
        assertEquals(true, result.warnings().single().contains("maximum document limit"))
    }
    @Test fun reportsBothIncompleteConditions() {
        val result = SafDocumentTreeWalkResult(emptyList(), skippedFolders = 1, reachedDocumentLimit = true)
        assertEquals(2, result.warnings().size)
    }
}
