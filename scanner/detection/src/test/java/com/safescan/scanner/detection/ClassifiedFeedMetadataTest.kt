package com.safescan.scanner.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ClassifiedFeedMetadataTest {
    @Test fun parsesVersionAndValidityWindow() {
        val metadata = ClassifiedFeedMetadata.parse(
            "# safescan-classified-feed-version=2\n" +
                "# safescan-generated-at=1800000000000\n" +
                "# safescan-expires-at=1800604800000\n"
        )
        assertEquals(2L, metadata.version)
        assertEquals(1800000000000L, metadata.generatedAtEpochMillis)
    }

    @Test fun rejectsMissingOrInvalidExpiry() {
        assertThrows(IllegalArgumentException::class.java) {
            ClassifiedFeedMetadata.parse("# safescan-classified-feed-version=2\n# safescan-generated-at=1800000000000\n")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ClassifiedFeedMetadata.parse(
                "# safescan-classified-feed-version=2\n" +
                    "# safescan-generated-at=1800000000000\n" +
                    "# safescan-expires-at=1700000000000\n"
            )
        }
    }
}
