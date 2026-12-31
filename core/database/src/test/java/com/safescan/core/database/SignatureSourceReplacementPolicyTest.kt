package com.safescan.core.database

import com.safescan.core.database.entity.MalwareSignatureEntity
import org.junit.Assert.assertThrows
import org.junit.Test

class SignatureSourceReplacementPolicyTest {
    @Test
    fun acceptsNonEmptyUniqueSnapshotForRequestedSource() {
        SignatureSourceReplacementPolicy.validate(
            "safescan-community",
            listOf(signature("a".repeat(64)), signature("b".repeat(64)))
        )
    }

    @Test
    fun rejectsBlankSource() {
        assertThrows(IllegalArgumentException::class.java) {
            SignatureSourceReplacementPolicy.validate("", listOf(signature("a".repeat(64))))
        }
    }

    @Test
    fun rejectsEmptySnapshotBeforeAnyDeleteCanRun() {
        assertThrows(IllegalArgumentException::class.java) {
            SignatureSourceReplacementPolicy.validate("safescan-community", emptyList())
        }
    }

    @Test
    fun rejectsRecordsFromAnotherSource() {
        assertThrows(IllegalArgumentException::class.java) {
            SignatureSourceReplacementPolicy.validate(
                "safescan-community",
                listOf(signature("a".repeat(64), source = "unexpected-source"))
            )
        }
    }

    @Test
    fun rejectsDuplicateHashesInSnapshot() {
        val duplicate = "a".repeat(64)
        assertThrows(IllegalArgumentException::class.java) {
            SignatureSourceReplacementPolicy.validate(
                "safescan-community",
                listOf(signature(duplicate), signature(duplicate))
            )
        }
    }

    @Test
    fun rejectsMalformedHashAndRecordMetadata() {
        assertThrows(IllegalArgumentException::class.java) {
            SignatureSourceReplacementPolicy.validate("safescan-community", listOf(signature("not-a-hash")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SignatureSourceReplacementPolicy.validate(
                "safescan-community",
                listOf(signature("c".repeat(64), name = ""))
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            SignatureSourceReplacementPolicy.validate(
                "safescan-community",
                listOf(signature("d".repeat(64), confidence = "unknown-value"))
            )
        }
    }

    private fun signature(
        hash: String,
        source: String = "safescan-community",
        name: String = "Test threat",
        confidence: String = "known"
    ) = MalwareSignatureEntity(
        sha256 = hash,
        threatName = name,
        source = source,
        updatedAtEpochMillis = 1L,
        confidence = confidence
    )
}
