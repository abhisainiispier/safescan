package com.safescan.scanner.detection

import org.junit.Assert.assertEquals
import org.junit.Test

class SignatureFreshnessPolicyTest {
    private val now = 1_800_000_000_000L

    @Test
    fun unknownWhenNoVerifiedGenerationTimestampExists() {
        assertEquals(SignatureFreshnessPolicy.Freshness.UNKNOWN, SignatureFreshnessPolicy.evaluate(0, now))
        assertEquals(SignatureFreshnessPolicy.Freshness.UNKNOWN, SignatureFreshnessPolicy.evaluate(-1, now))
    }

    @Test
    fun marksRecentFeedFreshThroughFortyEightHours() {
        assertEquals(SignatureFreshnessPolicy.Freshness.FRESH, SignatureFreshnessPolicy.evaluate(now, now))
        assertEquals(
            SignatureFreshnessPolicy.Freshness.FRESH,
            SignatureFreshnessPolicy.evaluate(now - 48L * 60 * 60 * 1000, now)
        )
    }

    @Test
    fun marksFeedAgingAfterFortyEightHoursThroughSevenDays() {
        assertEquals(
            SignatureFreshnessPolicy.Freshness.AGING,
            SignatureFreshnessPolicy.evaluate(now - 48L * 60 * 60 * 1000 - 1, now)
        )
        assertEquals(
            SignatureFreshnessPolicy.Freshness.AGING,
            SignatureFreshnessPolicy.evaluate(now - 7L * 24 * 60 * 60 * 1000, now)
        )
    }

    @Test
    fun marksFeedStaleAfterSevenDays() {
        assertEquals(
            SignatureFreshnessPolicy.Freshness.STALE,
            SignatureFreshnessPolicy.evaluate(now - 7L * 24 * 60 * 60 * 1000 - 1, now)
        )
    }

    @Test
    fun acceptsFutureGenerationTimestampWithinTwentyFourHourClockTolerance() {
        assertEquals(SignatureFreshnessPolicy.Freshness.FRESH, SignatureFreshnessPolicy.evaluate(now + 1, now))
        assertEquals(
            SignatureFreshnessPolicy.Freshness.FRESH,
            SignatureFreshnessPolicy.evaluate(now + 24L * 60 * 60 * 1000, now)
        )
    }

    @Test
    fun rejectsFutureGenerationTimestampBeyondTwentyFourHourClockTolerance() {
        assertEquals(
            SignatureFreshnessPolicy.Freshness.INVALID,
            SignatureFreshnessPolicy.evaluate(now + 24L * 60 * 60 * 1000 + 1, now)
        )
    }
}
