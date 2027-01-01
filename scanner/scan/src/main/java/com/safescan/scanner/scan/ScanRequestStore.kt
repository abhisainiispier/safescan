package com.safescan.scanner.scan

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID

/** Durable app-private storage for scan inputs; WorkManager receives only its ID. */
data class SavedScanRequest(
    val kind: String,
    val documents: List<SelectedDocument>,
    val warnings: List<String>
)

class ScanRequestStore(context: Context) {
    private val directory = File(context.filesDir, DIRECTORY_NAME).apply { mkdirs() }

    @Synchronized
    fun save(kind: String, documents: List<SelectedDocument>, warnings: List<String>): String {
        val id = UUID.randomUUID().toString()
        val destination = fileFor(id)
        val temporary = File(directory, "$id.tmp")
        DataOutputStream(BufferedOutputStream(FileOutputStream(temporary))).use { output ->
            output.writeInt(FORMAT_VERSION)
            output.writeString(kind)
            output.writeInt(documents.size)
            documents.forEach { document ->
                output.writeString(document.uri.toString())
                output.writeString(document.displayName)
            }
            output.writeInt(warnings.size)
            warnings.forEach { warning -> output.writeString(warning) }
            output.flush()
        }
        if (!temporary.renameTo(destination)) {
            temporary.delete()
            throw IllegalStateException("Could not persist the scan request.")
        }
        return id
    }

    @Synchronized
    fun load(id: String): SavedScanRequest? {
        if (!isValidId(id)) return null
        val file = fileFor(id)
        if (!file.isFile) return null
        return runCatching {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
                require(input.readInt() == FORMAT_VERSION) { "Unsupported scan request format." }
                val kind = input.readString()
                val documentCount = input.readInt().also { require(it in 0..MAX_DOCUMENTS) }
                val documents = List(documentCount) {
                    SelectedDocument(Uri.parse(input.readString()), input.readString())
                }
                val warningCount = input.readInt().also { require(it in 0..MAX_WARNINGS) }
                val warnings = List(warningCount) { input.readString() }
                SavedScanRequest(kind, documents, warnings)
            }
        }.getOrNull()
    }

    @Synchronized
    fun markUserCancelled(id: String) {
        if (isValidId(id)) File(directory, "$id.cancelled").writeText("user")
    }

    @Synchronized
    fun wasUserCancelled(id: String): Boolean =
        isValidId(id) && File(directory, "$id.cancelled").isFile

    @Synchronized
    fun delete(id: String) {
        if (isValidId(id)) {
            fileFor(id).delete()
            File(directory, "$id.cancelled").delete()
        }
    }

    private fun fileFor(id: String) = File(directory, "$id.request")
    private fun isValidId(id: String) = id.matches(Regex("[0-9a-fA-F-]{36}"))

    private fun DataOutputStream.writeString(value: String) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        require(bytes.size <= MAX_STRING_BYTES) { "A scan request field is too large." }
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.readString(): String {
        val length = readInt().also { require(it in 0..MAX_STRING_BYTES) }
        val bytes = ByteArray(length)
        readFully(bytes)
        return String(bytes, StandardCharsets.UTF_8)
    }

    companion object {
        private const val DIRECTORY_NAME = "scan_requests"
        private const val FORMAT_VERSION = 1
        private const val MAX_DOCUMENTS = 20_000
        private const val MAX_WARNINGS = 256
        private const val MAX_STRING_BYTES = 1_048_576
    }
}
