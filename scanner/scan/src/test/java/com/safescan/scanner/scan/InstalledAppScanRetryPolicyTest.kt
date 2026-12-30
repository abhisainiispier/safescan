package com.safescan.scanner.scan

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstalledAppScanRetryPolicyTest {
    @Test
    fun allowsInitialExecutionAndConfiguredRetryWindow() {
        assertTrue(InstalledAppScanRetryPolicy.shouldRetry(0))
        assertTrue(InstalledAppScanRetryPolicy.shouldRetry(1))
        assertTrue(InstalledAppScanRetryPolicy.shouldRetry(4))
    }

    @Test
    fun stopsRetryingAfterFiveRetries() {
        assertFalse(InstalledAppScanRetryPolicy.shouldRetry(5))
        assertFalse(InstalledAppScanRetryPolicy.shouldRetry(6))
    }
}
