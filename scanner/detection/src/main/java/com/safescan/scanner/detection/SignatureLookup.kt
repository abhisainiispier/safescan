package com.safescan.scanner.detection

interface SignatureLookup {
    suspend fun find(sha256: String): ThreatMatch?

    /** False when no verified, sufficiently recent definitions are installed. */
    suspend fun hasUsableDefinitions(): Boolean = true
}
