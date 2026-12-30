package com.safescan.core.database

import com.safescan.core.database.entity.MalwareSignatureEntity

/**
 * Validates a complete source snapshot before the DAO starts its transactional replacement.
 * Keeping this policy pure makes destructive-input safeguards independently testable.
 */
internal object SignatureSourceReplacementPolicy {
    fun validate(source: String, signatures: List<MalwareSignatureEntity>) {
        require(source.isNotBlank()) { "Signature source must not be blank." }
        require(signatures.isNotEmpty()) { "Refusing to replace a signature source with an empty feed." }
        require(signatures.all { it.source == source }) {
            "Every replacement signature must belong to the requested source."
        }
        require(signatures.map { it.sha256 }.distinct().size == signatures.size) {
            "Replacement signatures must not contain duplicate hashes."
        }
    }
}
