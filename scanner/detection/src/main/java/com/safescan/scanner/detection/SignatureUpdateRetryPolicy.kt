package com.safescan.scanner.detection

/** Limits transient WorkManager retries to a finite number of executions. */
internal object SignatureUpdateRetryPolicy {
    const val MAX_RUN_ATTEMPTS = 5

    fun shouldRetry(runAttemptCount: Int): Boolean =
        runAttemptCount >= 0 && runAttemptCount < MAX_RUN_ATTEMPTS - 1
}
