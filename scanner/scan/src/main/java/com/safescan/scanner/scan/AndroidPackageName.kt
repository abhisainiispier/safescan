package com.safescan.scanner.scan

/**
 * Validates Android application IDs before they are placed in package: URIs.
 *
 * Each dot-separated segment must be a Java-style identifier using ASCII
 * letters, digits, or underscores, and must not start with a digit.
 */
internal object AndroidPackageName {
    private val applicationIdPattern =
        Regex("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+")

    fun isValid(value: String): Boolean =
        value.length <= 255 && applicationIdPattern.matches(value)
}
