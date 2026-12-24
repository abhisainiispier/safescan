package com.safescan.scanner.scan

import org.junit.Assert.assertEquals
import org.junit.Test

class SafDocumentTreeWalkerTest {
    @Test
    fun defaultTraversalLimitsAreBounded() {
        assertEquals(32, SafDocumentTreeWalker.DEFAULT_MAX_DEPTH)
        assertEquals(20_000, SafDocumentTreeWalker.DEFAULT_MAX_DOCUMENTS)
    }
}
