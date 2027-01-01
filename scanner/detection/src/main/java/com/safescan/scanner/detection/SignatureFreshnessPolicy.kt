package com.safescan.scanner.detection

/** Describes age of the signed feed currently installed, not the last check time. */
object SignatureFreshnessPolicy {
    private const val FRESH_MAX_AGE_MS = 48L * 60 * 60 * 1000
    private const val AGING_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
    private const val FUTURE_CLOCK_TOLERANCE_MS = 24L * 60 * 60 * 1000

    enum class Freshness {
        UNKNOWN,
        FRESH,
        AGING,
        STALE,
        INVALID
    }

    fun evaluate(generatedAtEpochMillis: Long, nowEpochMillis: Long): Freshness {
        if (generatedAtEpochMillis <= 0L || nowEpochMillis <= 0L) return Freshness.UNKNOWN
        if (generatedAtEpochMillis > nowEpochMillis + FUTURE_CLOCK_TOLERANCE_MS) return Freshness.INVALID
        val ageMillis = (nowEpochMillis - generatedAtEpochMillis).coerceAtLeast(0L)
        return when {
            ageMillis <= FRESH_MAX_AGE_MS -> Freshness.FRESH
            ageMillis <= AGING_MAX_AGE_MS -> Freshness.AGING
            else -> Freshness.STALE
        }
    }
}
