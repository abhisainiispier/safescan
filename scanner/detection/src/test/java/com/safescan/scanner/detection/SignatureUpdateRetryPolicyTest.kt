package com.safescan.scanner.detection

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignatureUpdateRetryPolicyTest {
    @Test
    fun retriesOnlyBeforeFinalAllowedAttempt() {
        (0 until SignatureUpdateRetryPolicy.MAX_RUN_ATTEMPTS - 1).forEach {
            assertTrue("Attempt $it should retry", SignatureUpdateRetryPolicy.shouldRetry(it))
        }
        assertFalse(
            "Final allowed attempt must stop retrying",
            SignatureUpdateRetryPolicy.shouldRetry(SignatureUpdateRetryPolicy.MAX_RUN_ATTEMPTS - 1)
        )
    }

    @Test
    fun rejectsInvalidAttemptCounts() {
        assertFalse(SignatureUpdateRetryPolicy.shouldRetry(-1))
    }
}
