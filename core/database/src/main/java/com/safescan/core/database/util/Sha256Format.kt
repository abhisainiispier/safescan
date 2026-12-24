package com.safescan.core.database.util

/**
 * Validates the textual representation of a SHA-256 digest.
 *
 * This checks formatting only; it does not calculate or authenticate a hash.
 */
object Sha256Format {
    private val pattern = Regex("^[a-fA-F0-9]{64}$")

    fun isValid(value: String): Boolean = pattern.matches(value)

    fun normalize(value: String): String? =
        value.takeIf(::isValid)?.lowercase()
}
