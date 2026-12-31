package com.safescan.scanner.detection

import org.junit.Assert.assertEquals
import org.junit.Test

class SignatureReleasePolicyTest {
    @Test
    fun treatsInstalledOrOlderVersionsAsUpToDate() {
        assertEquals(
            SignatureReleaseDecision.UP_TO_DATE,
            SignatureReleasePolicy.evaluate(8, 300, 8, 200)
        )
        assertEquals(
            SignatureReleaseDecision.UP_TO_DATE,
            SignatureReleasePolicy.evaluate(7, 400, 8, 200)
        )
    }

    @Test
    fun rejectsHigherVersionWithOlderGenerationTimestamp() {
        assertEquals(
            SignatureReleaseDecision.REJECT_GENERATION_ROLLBACK,
            SignatureReleasePolicy.evaluate(9, 199, 8, 200)
        )
    }


    @Test
    fun allowsReinstallOfSameVersionWhenInstalledSourceIsInvalid() {
        assertEquals(
            SignatureReleaseDecision.ACCEPT,
            SignatureReleasePolicy.evaluate(8, 200, 8, 200, installedSourceValid = false)
        )
    }

    @Test
    fun doesNotReinstallSameVersionWhenInstalledSourceIsValid() {
        assertEquals(
            SignatureReleaseDecision.UP_TO_DATE,
            SignatureReleasePolicy.evaluate(8, 200, 8, 200, installedSourceValid = true)
        )
    }

    @Test
    fun acceptsHigherVersionWithNonDecreasingGenerationTimestamp() {
        assertEquals(
            SignatureReleaseDecision.ACCEPT,
            SignatureReleasePolicy.evaluate(9, 200, 8, 200)
        )
        assertEquals(
            SignatureReleaseDecision.ACCEPT,
            SignatureReleasePolicy.evaluate(9, 300, 8, 200)
        )
    }
}
