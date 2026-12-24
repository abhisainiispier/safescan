package com.safescan.scanner.detection

import org.junit.Assert.assertEquals
import org.junit.Test

class SignedFeedMetadataTest {
    @Test
    fun parsesVersionAndValidityWindow() {
        val metadata = SignedFeedMetadata.parse(
            "# safescan-feed-version=12\n" +
                "# safescan-generated-at=1760000000000\n" +
                "# safescan-expires-at=1760600000000\n" +
                "abc\tThreat\thigh\t0"
        )
        assertEquals(12L, metadata.version)
        assertEquals(1760000000000L, metadata.generatedAtEpochMillis)
        assertEquals(1760600000000L, metadata.expiresAtEpochMillis)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMissingMetadata() {
        SignedFeedMetadata.parse("abc\tThreat\thigh\t0")
    }
}
