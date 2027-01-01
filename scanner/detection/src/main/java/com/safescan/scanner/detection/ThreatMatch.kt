package com.safescan.scanner.detection

data class ThreatMatch(val sha256: String, val threatName: String, val source: String, val confidence: String)

data class KnownBenign(val sha256: String, val sourceLabel: String, val source: String)\n\nsealed interface HashVerdict {
    data class KnownThreat(val match: ThreatMatch) : HashVerdict\n    data class KnownBenignMatch(val match: KnownBenign) : HashVerdict
    data object NoKnownMatch : HashVerdict
    data class InvalidHash(val suppliedValue: String) : HashVerdict
}
