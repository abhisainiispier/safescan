package com.safescan.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanHistorySortPolicyTest {
    private data class Scan(val id: String, val startedAt: Long, val threats: Int, val review: Boolean)

    private val scans = listOf(
        Scan("older-clean", 100, 0, false),
        Scan("newer-threat", 300, 3, false),
        Scan("middle-review", 200, 0, true),
        Scan("newer-clean", 300, 0, false)
    )

    private fun sort(mode: String) = ScanHistorySortPolicy.sort(
        items = scans,
        mode = mode,
        startedAt = { it.startedAt },
        threats = { it.threats },
        needsReview = { it.review }
    ).map { it.id }

    @Test
    fun newestAndOldestSortByStartTime() {
        assertEquals(listOf("newer-threat", "newer-clean", "middle-review", "older-clean"), sort("NEWEST"))
        assertEquals(listOf("older-clean", "middle-review", "newer-threat", "newer-clean"), sort("OLDEST"))
    }

    @Test
    fun threatsSortPrioritizesHighestDetectionCount() {
        assertEquals(listOf("newer-threat", "newer-clean", "middle-review", "older-clean"), sort("THREATS"))
    }

    @Test
    fun reviewSortPrioritizesIncompleteScansThenNewest() {
        assertEquals(listOf("middle-review", "newer-threat", "newer-clean", "older-clean"), sort("REVIEW"))
    }

    @Test
    fun unknownModeFallsBackToNewest() {
        assertEquals(sort("NEWEST"), sort("UNRECOGNIZED"))
    }
}
