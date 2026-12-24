package com.safescan.scanner.hash

import java.io.ByteArrayInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class Sha256HasherTest {
    private val hasher = Sha256Hasher(bufferSize = 7)

    @Test
    fun hashesEmptyInput() = runBlocking {
        val result = hasher.hashStream(ByteArrayInputStream(ByteArray(0)))

        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            result.sha256
        )
        assertEquals(0L, result.bytesProcessed)
    }

    @Test
    fun hashesAbcKnownVector() = runBlocking {
        val result = hasher.hashStream(ByteArrayInputStream("abc".toByteArray()))

        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            result.sha256
        )
        assertEquals(3L, result.bytesProcessed)
    }

    @Test
    fun streamsAcrossMultipleBufferReads() = runBlocking {
        val bytes = "SafeScan streaming test".repeat(100).toByteArray()
        val result = hasher.hashStream(ByteArrayInputStream(bytes))

        val expected = java.security.MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

        assertEquals(expected, result.sha256)
        assertEquals(bytes.size.toLong(), result.bytesProcessed)
    }
}
