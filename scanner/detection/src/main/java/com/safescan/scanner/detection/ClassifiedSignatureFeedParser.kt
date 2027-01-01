package com.safescan.scanner.detection

import com.safescan.core.database.entity.ClassifiedSignatureEntity
import com.safescan.core.database.util.Sha256Format

class ClassifiedSignatureFeedParser {
    fun parse(
        text: String,
        source: String,
        classification: String,
        generatedAtEpochMillis: Long
    ): List<ClassifiedSignatureEntity> {
        require(source.isNotBlank())
        require(classification == MALICIOUS || classification == BENIGN)
        require(generatedAtEpochMillis > 0L)
        val seen = HashSet<String>()
        val records = mutableListOf<ClassifiedSignatureEntity>()
        text.lineSequence().forEachIndexed { index, raw ->
            val line = raw.trimEnd('\r')
            if (line.isBlank() || line.trimStart().startsWith("#")) return@forEachIndexed
            val fields = line.split('\t', limit = 5)
            require(fields.size == 4) { "Invalid classified signature field count on line ${index + 1}." }
            val hash = Sha256Format.normalize(fields[0].trim())
                ?: throw IllegalArgumentException("Invalid SHA-256 on line ${index + 1}.")
            val label = fields[1].trim()
            require(label.isNotBlank() && label.length <= 160 && label.none(Char::isISOControl)) {
                "Invalid dataset label on line ${index + 1}."
            }
            require(fields[2].trim() == "dataset_label") {
                "Unsupported classification basis on line ${index + 1}."
            }
            val timestamp = fields[3].trim().toLongOrNull()
            require(timestamp == generatedAtEpochMillis) {
                "Invalid generation timestamp on line ${index + 1}."
            }
            require(seen.add(hash)) { "Duplicate SHA-256 on line ${index + 1}." }
            records += ClassifiedSignatureEntity(hash, classification, label, source, generatedAtEpochMillis)
        }
        require(records.isNotEmpty()) { "Classified signature feed is empty." }
        return records
    }

    private companion object {
        const val MALICIOUS = "MALICIOUS"
        const val BENIGN = "BENIGN"
    }
}
