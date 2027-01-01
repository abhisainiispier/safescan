package com.safescan.scanner.detection

import org.json.JSONObject

/** Fields covered by the detached signature over the exact manifest bytes. */
data class RuntimeReleaseManifest(
    val version: Long,
    val generatedAtEpochMillis: Long,
    val expiresAtEpochMillis: Long,
    val feedSha256: String
) {
    companion object {
        fun parse(text: String): RuntimeReleaseManifest {
            val root = JSONObject(text)
            require(root.optInt("manifest_schema_version") == 2) { "Unsupported signed manifest schema." }
            val feeds = root.getJSONArray("runtime_feeds")
            require(feeds.length() == 1) { "Manifest must contain exactly one runtime feed." }
            val feed = feeds.getJSONObject(0)
            require(feed.getString("id") == "safescan-android-apk-sha256") {
                "Manifest runtime feed identity is invalid."
            }
            val version = feed.getLong("version")
            val generated = feed.getLong("generated_at")
            val expires = feed.getLong("expires_at")
            val hash = feed.getString("feed_sha256").lowercase()
            require(version > 0L && generated > 0L && expires > generated) {
                "Manifest release metadata is invalid."
            }
            require(hash.matches(Regex("^[0-9a-f]{64}$"))) { "Manifest feed digest is invalid." }
            return RuntimeReleaseManifest(version, generated, expires, hash)
        }
    }
}
