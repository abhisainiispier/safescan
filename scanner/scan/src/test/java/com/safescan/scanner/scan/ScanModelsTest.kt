package com.safescan.scanner.scan

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanModelsTest {
    @Test
    fun scanKindsHaveStableDatabaseValues() {
        assertEquals("QUICK", ScanKind.QUICK.databaseValue)
        assertEquals("FILE", ScanKind.FILE.databaseValue)
    }

    @Test
    fun riskStatesDistinguishUnknownFromUnscanned() {
        assertEquals(3, ScanRisk.entries.size)
        assertEquals(ScanRisk.NO_KNOWN_MATCH, ScanRisk.valueOf("NO_KNOWN_MATCH"))
        assertEquals(ScanRisk.NOT_SCANNED, ScanRisk.valueOf("NOT_SCANNED"))
    }
}
