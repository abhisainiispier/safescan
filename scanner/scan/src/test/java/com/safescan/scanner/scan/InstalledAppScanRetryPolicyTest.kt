package com.safescan.scanner.scan

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstalledAppScanRetryPolicyTest {
    @Test
    fun allowsInitialExecutionAndFiveRetries() {
        assertTrue(InstalledAppScanRetryPolicy.shouldRetry(0))
        assertTrue(InstalledAppScanRetryPolicy.shouldRetry(1))
        assertTrue(InstalledAppScanRetryPolicy.shouldRetry(4))
        assertTrue(InstalledAppScanRetryPolicy.shouldRetry(5))
    }

    @Test
    fun rejectsInvalidNegativeAttemptCount() {
        assertFalse(InstalledAppScanRetryPolicy.shouldRetry(-1))
    }

    @Test
    fun stopsRetryingAfterFiveRetries() {
        assertFalse(InstalledAppScanRetryPolicy.shouldRetry(6))
        assertFalse(InstalledAppScanRetryPolicy.shouldRetry(7))
    }
}
