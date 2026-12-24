package com.safescan.scanner.detection

import com.safescan.core.database.entity.MalwareSignatureEntity
import com.safescan.core.database.util.Sha256Format

/** TSV: sha256<TAB>threat-name<TAB>confidence<TAB>first-seen-epoch-millis */
class SignatureFeedParser {
    fun parse(text: String, source: String, updatedAtEpochMillis: Long): List<MalwareSignatureEntity> {
        require(source.isNotBlank()) { "Signature source must not be blank" }
        require(updatedAtEpochMillis > 0L) { "Update timestamp must be positive" }
        val records = mutableListOf<MalwareSignatureEntity>()
        val seen = HashSet<String>()

        text.lineSequence().forEachIndexed { index, raw ->
            // Preserve trailing tab fields: the fourth TSV column may be intentionally empty.
            val line = raw.trimEnd('\r')
            if (line.isBlank() || line.trimStart().startsWith("#")) return@forEachIndexed
            val fields = line.split('\t', limit = 4)
            require(fields.size == 4) { "Invalid field count on line ${index + 1}" }
            val hash = Sha256Format.normalize(fields[0].trim())
                ?: throw IllegalArgumentException("Invalid SHA-256 on line ${index + 1}")
            val name = fields[1].trim()
            val confidence = fields[2].trim().lowercase()
            val firstSeen = fields[3].trim().takeIf(String::isNotEmpty)?.toLongOrNull()
            require(name.isNotBlank() && name.length <= 160 && name.none { it.isISOControl() }) {
                "Invalid threat name on line ${index + 1}"
            }
            require(confidence in CONFIDENCE) { "Invalid confidence on line ${index + 1}" }
            require(fields[3].isBlank() || firstSeen != null && firstSeen >= 0L) {
                "Invalid first-seen timestamp on line ${index + 1}"
            }
            require(seen.add(hash)) { "Duplicate SHA-256 on line ${index + 1}" }
            records += MalwareSignatureEntity(hash, name, source, firstSeen, updatedAtEpochMillis, confidence)
        }
        require(records.isNotEmpty()) { "Signature feed contains no records" }
        return records
    }

    private companion object { val CONFIDENCE = setOf("known", "high", "medium") }
}
