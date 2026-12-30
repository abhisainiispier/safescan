package com.safescan.scanner.detection

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignatureUpdateHttpPolicyTest {
    @Test
    fun retriesTimeoutRateLimitAndServerErrors() {
        listOf(408, 429, 500, 502, 503, 599).forEach {
            assertTrue("HTTP $it should be retried", SignatureUpdateHttpPolicy.shouldRetry(it))
        }
    }

    @Test
    fun doesNotRetryPermanentClientErrorsOrSuccess() {
        listOf(200, 301, 400, 401, 403, 404, 410).forEach {
            assertFalse("HTTP $it should not be retried", SignatureUpdateHttpPolicy.shouldRetry(it))
        }
    }
}
