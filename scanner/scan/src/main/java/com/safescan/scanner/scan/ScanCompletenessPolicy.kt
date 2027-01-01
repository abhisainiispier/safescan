package com.safescan.scanner.scan

/** Determines whether traversal warnings make a scan incomplete. */
internal object ScanCompletenessPolicy {
    fun status(errors: Int, warnings: List<String>): String =
        if (errors > 0 || warnings.isNotEmpty()) "COMPLETED_WITH_ERRORS" else "COMPLETED"

    fun message(errors: Int, warnings: List<String>): String? = buildList {
        if (errors > 0) add("$errors item(s) could not be fully scanned")
        addAll(warnings)
    }.takeIf { it.isNotEmpty() }?.joinToString(" ")
}
