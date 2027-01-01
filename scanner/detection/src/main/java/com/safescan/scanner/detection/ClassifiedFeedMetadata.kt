package com.safescan.scanner.detection

data class ClassifiedFeedMetadata(
    val version: Long,
    val generatedAtEpochMillis: Long,
    val expiresAtEpochMillis: Long
) {
    companion object {
        fun parse(text: String): ClassifiedFeedMetadata {
            val values = mutableMapOf<String, String>()
            text.lineSequence().map(String::trim)
                .filter { it.startsWith("# safescan-classified-feed-version=") ||
                    it.startsWith("# safescan-generated-at=") ||
                    it.startsWith("# safescan-expires-at=") }
                .forEach { line ->
                    val separator = line.indexOf('=')
                    require(separator > 0) { "Malformed classified-feed metadata." }
                    val key = line.substring(2, separator)
                    require(values.put(key, line.substring(separator + 1).trim()) == null) {
                        "Duplicate classified-feed metadata: $key"
                    }
                }
            fun required(key: String): Long = values[key]?.toLongOrNull()?.takeIf { it > 0L }
                ?: throw IllegalArgumentException("Missing or invalid classified-feed metadata: $key")
            val result = ClassifiedFeedMetadata(
                required("safescan-classified-feed-version"),
                required("safescan-generated-at"),
                required("safescan-expires-at")
            )
            require(result.expiresAtEpochMillis > result.generatedAtEpochMillis) {
                "Classified-feed expiry must follow generation time."
            }
            return result
        }
    }
}
