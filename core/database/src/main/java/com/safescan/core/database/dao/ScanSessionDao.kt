package com.safescan.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.safescan.core.database.entity.ScanSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplace(session: ScanSessionEntity)

    @Query("SELECT * FROM scan_sessions ORDER BY startedAtEpochMillis DESC")
    fun observeAll(): Flow<List<ScanSessionEntity>>

    @Query("SELECT * FROM scan_sessions WHERE scanId = :scanId LIMIT 1")
    suspend fun findById(scanId: String): ScanSessionEntity?

    @Query("SELECT * FROM scan_sessions ORDER BY startedAtEpochMillis DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ScanSessionEntity>>

    @Query("DELETE FROM scan_sessions WHERE scanId = :scanId")
    suspend fun deleteById(scanId: String)

    @Query("DELETE FROM scan_sessions WHERE startedAtEpochMillis < :cutoffEpochMillis")
    suspend fun deleteOlderThan(cutoffEpochMillis: Long): Int

    @Query("SELECT COUNT(*) FROM scan_sessions")
    fun observeCount(): Flow<Int>
}
