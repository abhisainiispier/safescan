package com.safescan.scanner.scan

/**
 * A saved multi-file selection is reusable only when every URI still has a
 * persisted read grant and passed the caller's readability check.
 *
 * Requiring a complete match avoids silently scanning only a subset after
 * Android or a document provider revokes access to one selected item.
 */
object SavedDocumentSelectionPolicy {
    fun canReuse(savedUris: Set<String>, readableUris: Set<String>): Boolean =
        savedUris.isNotEmpty() &&
            savedUris.all { it.isNotBlank() } &&
            readableUris.containsAll(savedUris)
}
