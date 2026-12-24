package com.safescan.scanner.detection

interface SignatureLookup {
    suspend fun find(sha256: String): ThreatMatch?
}
