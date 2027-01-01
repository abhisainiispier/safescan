package com.safescan.scanner.detection

interface SignatureLookup {
    suspend fun find(sha256: String): ThreatMatch?\n\n    /** Exact dataset-labelled benign match; this is not a safety guarantee. */\n    suspend fun findBenign(sha256: String): KnownBenign? = null

    /** False when no verified, sufficiently recent definitions are installed. */
    suspend fun hasUsableDefinitions(): Boolean = true
}
