package com.safescan.scanner.detection

import org.junit.Assert.assertEquals
import org.junit.Test

class SignedFeedMetadataTest {
    private val validMetadata =
        "# safescan-feed-version=12\n" +
            "# safescan-generated-at=1760000000000\n" +
            "# safescan-expires-at=1760600000000\n"

    @Test
    fun parsesVersionAndValidityWindow() {
        val metadata = SignedFeedMetadata.parse(validMetadata + "abc\\tThreat\\thigh\\t0")
        assertEquals(12L, metadata.version)
        assertEquals(1760000000000L, metadata.generatedAtEpochMillis)
        assertEquals(1760600000000L, metadata.expiresAtEpochMillis)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMissingMetadata() {
        SignedFeedMetadata.parse("abc\\tThreat\\thigh\\t0")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsDuplicateMetadataFields() {
        SignedFeedMetadata.parse(validMetadata + "# safescan-feed-version=13\\n")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnknownSafescanMetadataFields() {
        SignedFeedMetadata.parse(validMetadata + "# safescan-signature-algorithm=RSA\\n")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsExpiryBeforeGeneration() {
        SignedFeedMetadata.parse(
            "# safescan-feed-version=12\\n" +
                "# safescan-generated-at=1760600000000\\n" +
                "# safescan-expires-at=1760000000000\\n"
        )
    }
}
