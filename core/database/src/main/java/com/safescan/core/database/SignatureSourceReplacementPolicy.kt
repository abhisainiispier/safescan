package com.safescan.core.database

import com.safescan.core.database.entity.MalwareSignatureEntity

/**
 * Validates a complete source snapshot before the DAO starts its transactional replacement.
 * Keeping this policy pure makes destructive-input safeguards independently testable.
 */
internal object SignatureSourceReplacementPolicy {
    private val sha256Pattern = Regex("^[0-9a-f]{64}$")
    private val allowedConfidence = setOf("known", "high", "medium")

    fun validate(source: String, signatures: List<MalwareSignatureEntity>) {
        require(source.isNotBlank()) { "Signature source must not be blank." }
        require(signatures.isNotEmpty()) { "Refusing to replace a signature source with an empty feed." }
        require(signatures.all { it.source == source }) {
            "Every replacement signature must belong to the requested source."
        }
        require(signatures.map { it.sha256 }.distinct().size == signatures.size) {
            "Replacement signatures must not contain duplicate hashes."
        }
        require(signatures.all { sha256Pattern.matches(it.sha256) }) {
            "Every replacement record must contain a normalized SHA-256 hash."
        }
        require(signatures.all {
            it.threatName.isNotBlank() && it.threatName.length <= 160 &&
                it.threatName.none(Char::isISOControl)
        }) { "Replacement records contain an invalid threat name." }
        require(signatures.all { it.confidence in allowedConfidence }) {
            "Replacement records contain an unsupported confidence value."
        }
        require(signatures.all { it.updatedAtEpochMillis > 0L && (it.firstSeenEpochMillis == null || it.firstSeenEpochMillis >= 0L) }) {
            "Replacement records contain invalid timestamps."
        }
    }
}
