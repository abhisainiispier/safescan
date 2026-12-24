package com.safescan.scanner.detection

data class ThreatMatch(val sha256: String, val threatName: String, val source: String, val confidence: String)

sealed interface HashVerdict {
    data class KnownThreat(val match: ThreatMatch) : HashVerdict
    data object NoKnownMatch : HashVerdict
    data class InvalidHash(val suppliedValue: String) : HashVerdict
}
