package com.safescan.scanner.detection

interface SignatureLookup {
    suspend fun find(sha256: String): ThreatMatch?

    /** Exact dataset-labelled benign match; this is not a safety guarantee. */
    suspend fun findBenign(sha256: String): KnownBenign? = null

    /** False when no verified, sufficiently recent definitions are installed. */
    suspend fun hasUsableDefinitions(): Boolean = true
}
