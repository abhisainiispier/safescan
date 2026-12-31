package com.safescan.ui

/** Converts persisted scan diagnostics into a safe, user-actionable next step. */
internal object ScanFindingGuidance {
    fun forReason(reason: String): String {
        val message = reason.lowercase()
        return when {
            "securityexception" in message || "permission" in message || "access denied" in message ->
                "Grant access to the file or folder, then scan it again."
            "filenotfoundexception" in message || "no such file" in message || "not found" in message ->
                "The item may have moved or been deleted. Select its current location and scan again."
            "signature" in message && ("unavailable" in message || "database" in message || "lookup" in message) ->
                "Check that virus definitions are available, then retry the scan."
            "invalidhash" in message || "sha-256" in message || "sha256" in message ->
                "Select the item again and retry; SafeScan could not validate its file hash."
            "ioexception" in message || "could not read" in message || "unreadable" in message ->
                "Check that the file is accessible and not being moved or modified, then retry."
            else ->
                "Check that the item is still available and accessible, then run the scan again."
        }
    }
}
