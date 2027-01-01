package com.safescan.scanner.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RuntimeReleaseManifestTest {
    private fun manifest(version: String = "200", hash: String = "a".repeat(64)) = """
        {
          "manifest_schema_version": 2,
          "runtime_feeds": [{
            "id": "safescan-android-apk-sha256",
            "version": $version,
            "generated_at": 1800000000000,
            "expires_at": 1800600000000,
            "feed_sha256": "$hash"
          }]
        }
    """.trimIndent()

    @Test fun parsesSignedReleaseFields() {
        val parsed = RuntimeReleaseManifest.parse(manifest())
        assertEquals(200L, parsed.version)
        assertEquals(1800000000000L, parsed.generatedAtEpochMillis)
        assertEquals("a".repeat(64), parsed.feedSha256)
    }

    @Test fun rejectsUnsupportedManifestSchema() {
        assertThrows(IllegalArgumentException::class.java) {
            RuntimeReleaseManifest.parse(manifest().replace("\"manifest_schema_version\": 2", "\"manifest_schema_version\": 1"))
        }
    }

    @Test fun rejectsInvalidDigest() {
        assertThrows(IllegalArgumentException::class.java) {
            RuntimeReleaseManifest.parse(manifest(hash = "bad"))
        }
    }

    @Test fun rejectsMissingRuntimeFeed() {
        assertThrows(IllegalArgumentException::class.java) {
            RuntimeReleaseManifest.parse(manifest().replace(Regex("\"runtime_feeds\"[\\s\\S]*"), "\"runtime_feeds\": []}"))
        }
    }
}
