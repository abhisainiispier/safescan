package com.safescan.scanner.detection

/** Enforces bounded streaming downloads, including responses without Content-Length. */
internal object SignatureDownloadPolicy {
    fun validateDeclaredLength(contentLength: Long, maxBytes: Long) {
        require(maxBytes > 0) { "Download size limit must be positive." }
        require(contentLength <= maxBytes) { "Feed exceeds size limit." }
    }

    fun validateChunk(currentBytes: Long, chunkBytes: Long, maxBytes: Long) {
        require(currentBytes >= 0 && chunkBytes > 0 && maxBytes > 0) {
            "Invalid download size accounting."
        }
        require(currentBytes <= maxBytes && chunkBytes <= maxBytes - currentBytes) {
            "Feed exceeds size limit."
        }
    }
}
