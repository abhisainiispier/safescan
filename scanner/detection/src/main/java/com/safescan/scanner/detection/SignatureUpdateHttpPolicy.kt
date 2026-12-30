package com.safescan.scanner.detection

/** Classifies HTTP responses from the signed definition feed. */
internal object SignatureUpdateHttpPolicy {
    fun shouldRetry(statusCode: Int): Boolean =
        statusCode == 408 || statusCode == 429 || statusCode in 500..599
}
