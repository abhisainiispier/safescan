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
        assertEquals(4, ScanRisk.entries.size)
        assertEquals(ScanRisk.KNOWN_BENIGN, ScanRisk.valueOf("KNOWN_BENIGN"))
        assertEquals(ScanRisk.NO_KNOWN_MATCH, ScanRisk.valueOf("NO_KNOWN_MATCH"))
        assertEquals(ScanRisk.NOT_SCANNED, ScanRisk.valueOf("NOT_SCANNED"))
    }
}
