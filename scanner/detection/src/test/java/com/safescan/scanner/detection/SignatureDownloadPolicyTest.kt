package com.safescan.scanner.detection

import org.junit.Assert.assertThrows
import org.junit.Test

class SignatureDownloadPolicyTest {
    @Test
    fun acceptsUnknownOrWithinLimitDeclaredLength() {
        SignatureDownloadPolicy.validateDeclaredLength(-1, 100)
        SignatureDownloadPolicy.validateDeclaredLength(100, 100)
    }

    @Test
    fun rejectsDeclaredLengthAboveLimit() {
        assertThrows(IllegalArgumentException::class.java) {
            SignatureDownloadPolicy.validateDeclaredLength(101, 100)
        }
    }

    @Test
    fun acceptsChunksThatRemainWithinLimit() {
        SignatureDownloadPolicy.validateChunk(60, 40, 100)
    }

    @Test
    fun rejectsChunkThatWouldExceedLimit() {
        assertThrows(IllegalArgumentException::class.java) {
            SignatureDownloadPolicy.validateChunk(99, 2, 100)
        }
    }

    @Test
    fun rejectsInvalidSizeAccounting() {
        assertThrows(IllegalArgumentException::class.java) {
            SignatureDownloadPolicy.validateChunk(-1, 1, 100)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SignatureDownloadPolicy.validateChunk(1, 0, 100)
        }
    }
}
