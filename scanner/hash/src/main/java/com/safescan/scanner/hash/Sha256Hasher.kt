package com.safescan.scanner.hash

import android.content.ContentResolver
import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Streams data through SHA-256 without loading the complete input into memory.
 *
 * All public suspend methods execute blocking I/O on Dispatchers.IO and are
 * cancellable between reads.
 */
class Sha256Hasher(
    private val bufferSize: Int = DEFAULT_BUFFER_SIZE
) {
    init {
        require(bufferSize > 0) { "bufferSize must be greater than zero" }
    }

    suspend fun hashFile(file: File): HashResult = withContext(Dispatchers.IO) {
        require(file.isFile) { "Path is not a regular file: ${file.path}" }
        file.inputStream().use { input -> hashStream(input) }
    }

    suspend fun hashUri(
        contentResolver: ContentResolver,
        uri: Uri
    ): HashResult = withContext(Dispatchers.IO) {
        val input = contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to open selected document")
        input.use { hashStream(it) }
    }

    suspend fun hashStream(input: InputStream): HashResult =
        withContext(Dispatchers.IO) {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(bufferSize)
            var totalBytes = 0L

            while (true) {
                coroutineContext.ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue

                digest.update(buffer, 0, count)
                totalBytes += count.toLong()
            }

            HashResult(
                sha256 = digest.digest().toHexString(),
                bytesProcessed = totalBytes
            )
        }

    /** Converts the fixed-size digest directly, avoiding per-byte formatter allocations. */
    private fun ByteArray.toHexString(): String {
        val alphabet = "0123456789abcdef"
        val chars = CharArray(size * 2)
        for (index in indices) {
            val value = this[index].toInt() and 0xff
            chars[index * 2] = alphabet[value ushr 4]
            chars[index * 2 + 1] = alphabet[value and 0x0f]
        }
        return String(chars)
    }

    companion object {
        const val DEFAULT_BUFFER_SIZE = 64 * 1024
    }
}
