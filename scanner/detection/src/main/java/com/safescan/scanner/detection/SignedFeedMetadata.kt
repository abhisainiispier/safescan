package com.safescan.scanner.detection

/**
 * Signed feed preamble. The complete file, including these lines, is covered by
 * the detached RSA signature:
 * # safescan-feed-version=123
 * # safescan-generated-at=1760000000000
 * # safescan-expires-at=1760600000000
 */
data class SignedFeedMetadata(
    val version: Long,
    val generatedAtEpochMillis: Long,
    val expiresAtEpochMillis: Long
) {
    companion object {
        fun parse(feedText: String): SignedFeedMetadata {
            val values = mutableMapOf<String, String>()
            feedText.lineSequence()
                .map { it.trim() }
                .filter { it.startsWith("# safescan-") }
                .forEach { line ->
                    val separator = line.indexOf('=')
                    require(separator > 0) { "Malformed signed feed metadata." }
                    val name = line.substring(2, separator).trim()
                    val value = line.substring(separator + 1).trim()
                    require(name in REQUIRED_FIELDS) { "Unknown signed feed metadata: $name" }
                    require(values.put(name, value) == null) { "Duplicate signed feed metadata: $name" }
                }

            fun required(name: String): Long =
                values[name]?.toLongOrNull()?.takeIf { it > 0L }
                    ?: throw IllegalArgumentException("Missing or invalid $name metadata.")

            val metadata = SignedFeedMetadata(
                version = required("safescan-feed-version"),
                generatedAtEpochMillis = required("safescan-generated-at"),
                expiresAtEpochMillis = required("safescan-expires-at")
            )
            require(metadata.expiresAtEpochMillis > metadata.generatedAtEpochMillis) {
                "Feed expiry must be later than generation time."
            }
            return metadata
        }

        private val REQUIRED_FIELDS = setOf(
            "safescan-feed-version",
            "safescan-generated-at",
            "safescan-expires-at"
        )
    }
}
