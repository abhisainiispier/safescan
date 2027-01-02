package com.safescan.scanner.detection

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RuntimeReleaseManifestTest {
    @Test
    fun parsesSignedReleaseFields() {
        val manifest = RuntimeReleaseManifest.parse(validManifest())

        assertEquals(42L, manifest.version)
        assertEquals(1_735_689_600_000L, manifest.generatedAtEpochMillis)
        assertEquals(1_738_281_600_000L, manifest.expiresAtEpochMillis)
        assertEquals("a".repeat(64), manifest.feedSha256)
    }

    @Test
    fun rejectsUnsupportedManifestSchema() {
        assertThrows(IllegalArgumentException::class.java) {
            RuntimeReleaseManifest.parse(validManifest().replace(
                "\"manifest_schema_version\":2", "\"manifest_schema_version\":1"
            ))
        }
    }

    @Test
    fun rejectsMissingRuntimeFeed() {
        assertThrows(IllegalArgumentException::class.java) {
            RuntimeReleaseManifest.parse(
                """{"manifest_schema_version":2,"runtime_feeds":[]}"""
            )
        }
    }

    @Test
    fun rejectsInvalidDigest() {
        assertThrows(IllegalArgumentException::class.java) {
            RuntimeReleaseManifest.parse(validManifest().replace("a".repeat(64), "not-a-digest"))
        }
    }

    private fun validManifest() = """
        {
          "manifest_schema_version": 2,
          "runtime_feeds": [
            {
              "id": "safescan-android-apk-sha256",
              "version": 42,
              "generated_at": 1735689600000,
              "expires_at": 1738281600000,
              "feed_sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
            }
          ]
        }
    """.trimIndent()
}
