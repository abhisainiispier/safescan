package com.safescan.scanner.scan

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstalledAppReconciliationRetryPolicyTest {
    @Test
    fun allowsInitialExecutionAndFiveRetries() {
        assertTrue(InstalledAppReconciliationRetryPolicy.shouldRetry(0))
        assertTrue(InstalledAppReconciliationRetryPolicy.shouldRetry(1))
        assertTrue(InstalledAppReconciliationRetryPolicy.shouldRetry(5))
    }

    @Test
    fun stopsAfterFiveRetries() {
        assertFalse(InstalledAppReconciliationRetryPolicy.shouldRetry(6))
        assertFalse(InstalledAppReconciliationRetryPolicy.shouldRetry(7))
    }

    @Test
    fun rejectsNegativeAttemptCount() {
        assertFalse(InstalledAppReconciliationRetryPolicy.shouldRetry(-1))
    }
}
