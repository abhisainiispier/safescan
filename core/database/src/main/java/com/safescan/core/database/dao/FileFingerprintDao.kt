package com.safescan.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.safescan.core.database.entity.FileFingerprintEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FileFingerprintDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(fingerprint: FileFingerprintEntity)

    @Query("SELECT * FROM file_fingerprints WHERE documentUri = :documentUri LIMIT 1")
    suspend fun find(documentUri: String): FileFingerprintEntity?

    @Query("SELECT * FROM file_fingerprints ORDER BY lastScannedAtEpochMillis DESC")
    fun observeAll(): Flow<List<FileFingerprintEntity>>

    @Query("DELETE FROM file_fingerprints WHERE documentUri = :documentUri")
    suspend fun delete(documentUri: String)

    @Query("DELETE FROM file_fingerprints")
    suspend fun clear()
}
