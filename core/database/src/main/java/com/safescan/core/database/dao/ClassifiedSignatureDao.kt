package com.safescan.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.safescan.core.database.entity.ClassifiedSignatureEntity

@Dao
interface ClassifiedSignatureDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<ClassifiedSignatureEntity>)

    @Query("DELETE FROM classified_signatures")
    suspend fun clearAll()

    @Query("SELECT * FROM classified_signatures WHERE sha256 = :sha256 AND classification = :classification LIMIT 1")
    suspend fun find(sha256: String, classification: String): ClassifiedSignatureEntity?

    @Query("SELECT COUNT(*) FROM classified_signatures")
    suspend fun countAll(): Int

    @Query("SELECT MAX(generatedAtEpochMillis) FROM classified_signatures")
    suspend fun latestGeneratedAt(): Long?

    @Transaction
    suspend fun replaceSnapshot(records: List<ClassifiedSignatureEntity>): Int {
        require(records.isNotEmpty()) { "Refusing to install an empty classified signature snapshot." }
        require(records.all { it.sha256.matches(Regex("^[0-9a-f]{64}$")) }) {
            "Classified snapshot contains an invalid SHA-256."
        }
        require(records.all { it.classification == "MALICIOUS" || it.classification == "BENIGN" }) {
            "Classified snapshot contains an unsupported classification."
        }
        require(records.all { it.sourceLabel.isNotBlank() && it.sourceLabel.length <= 160 }) {
            "Classified snapshot contains an invalid source label."
        }
        require(records.all { it.generatedAtEpochMillis > 0L }) {
            "Classified snapshot contains an invalid generation timestamp."
        }
        require(records.map { it.sha256 to it.classification }.distinct().size == records.size) {
            "Classified snapshot contains duplicate classification records."
        }
        clearAll()
        insertAll(records)
        val installed = countAll()
        check(installed == records.size) { "Classified snapshot installation count mismatch." }
        return installed
    }
}
