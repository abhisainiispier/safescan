package com.safescan.scanner.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SignatureFeedParserTest {
    private val parser = SignatureFeedParser()
    private val hash = "A".repeat(64)

    @Test fun parsesAndNormalizesValidRecord() {
        val result = parser.parse("$hash\tTest.Trojan\thigh\t1700000000000", "test-feed", 1800000000000L)
        assertEquals(1, result.size)
        assertEquals("a".repeat(64), result.single().sha256)
        assertEquals("Test.Trojan", result.single().threatName)
    }

    @Test fun ignoresCommentsAndBlankLines() {
        val result = parser.parse("# test\n\n$hash\tTest.Trojan\tknown\t", "test-feed", 1800000000000L)
        assertEquals(1, result.size)
    }

    @Test fun rejectsInvalidHash() {
        assertThrows(IllegalArgumentException::class.java) {
            parser.parse("xyz\tTest.Trojan\thigh\t", "test-feed", 1L)
        }
    }

    @Test fun rejectsDuplicateHash() {
        val line = "$hash\tTest.Trojan\thigh\t"
        assertThrows(IllegalArgumentException::class.java) {
            parser.parse("$line\n$line", "test-feed", 1L)
        }
    }

    @Test fun rejectsUnknownConfidence() {
        assertThrows(IllegalArgumentException::class.java) {
            parser.parse("$hash\tTest.Trojan\tcertain\t", "test-feed", 1L)
        }
    }

    @Test fun rejectsEmptyFeed() {
        assertThrows(IllegalArgumentException::class.java) {
            parser.parse("# empty", "test-feed", 1L)
        }
    }
}
