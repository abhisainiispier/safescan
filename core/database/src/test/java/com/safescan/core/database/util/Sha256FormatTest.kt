package com.safescan.core.database.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Sha256FormatTest {
    @Test
    fun acceptsSixtyFourLowercaseHexCharacters() {
        assertTrue(Sha256Format.isValid("a".repeat(64)))
    }

    @Test
    fun acceptsUppercaseHexCharacters() {
        assertTrue(Sha256Format.isValid("A".repeat(64)))
    }

    @Test
    fun rejectsIncorrectLength() {
        assertFalse(Sha256Format.isValid("a".repeat(63)))
        assertFalse(Sha256Format.isValid("a".repeat(65)))
    }

    @Test
    fun rejectsNonHexCharacters() {
        assertFalse(Sha256Format.isValid("g".repeat(64)))
    }

    @Test
    fun normalizeReturnsLowercaseForValidHash() {
        assertEquals("a".repeat(64), Sha256Format.normalize("A".repeat(64)))
    }

    @Test
    fun normalizeReturnsNullForInvalidHash() {
        assertEquals(null, Sha256Format.normalize("not-a-hash"))
    }
}
