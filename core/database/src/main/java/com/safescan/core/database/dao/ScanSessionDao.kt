package com.safescan.core.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import com.safescan.core.database.entity.ScanFindingEntity
import com.safescan.core.database.entity.ScanSessionEntity
import kotlinx.coroutines.flow.Flow

data class ScanHistoryTotals(
    val scanCount: Int,
    val itemsChecked: Int,
    val threats: Int
)

data class ScanSessionWithFindings(
    @Embedded val session: ScanSessionEntity,
    @Relation(
        parentColumn = "scanId",
        entityColumn = "scanId"
    )
    val findings: List<ScanFindingEntity>
)

@Dao
interface ScanSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplace(session: ScanSessionEntity)

    // scanId is a deterministic tie-breaker when sessions share a timestamp.
    @Query("SELECT * FROM scan_sessions ORDER BY startedAtEpochMillis DESC, scanId DESC")
    fun observeAll(): Flow<List<ScanSessionEntity>>

    @Transaction
    @Query("SELECT * FROM scan_sessions ORDER BY startedAtEpochMillis DESC, scanId DESC")
    fun observeWithFindings(): Flow<List<ScanSessionWithFindings>>

    @Transaction
    @Query("SELECT * FROM scan_sessions ORDER BY startedAtEpochMillis DESC, scanId DESC LIMIT :limit")
    fun observeRecentWithFindings(limit: Int): Flow<List<ScanSessionWithFindings>>

    @Transaction
    @Query("SELECT * FROM scan_sessions WHERE scanId = :scanId LIMIT 1")
    fun observeWithFindings(scanId: String): Flow<ScanSessionWithFindings?>

    @Query("SELECT * FROM scan_sessions WHERE scanId = :scanId LIMIT 1")
    suspend fun findById(scanId: String): ScanSessionEntity?

    @Query("SELECT * FROM scan_sessions ORDER BY startedAtEpochMillis DESC, scanId DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ScanSessionEntity>>

    @Query("DELETE FROM scan_sessions WHERE scanId = :scanId")
    suspend fun deleteById(scanId: String)

    @Query("DELETE FROM scan_sessions WHERE startedAtEpochMillis < :cutoffEpochMillis")
    suspend fun deleteOlderThan(cutoffEpochMillis: Long): Int

    @Query("""
        SELECT COUNT(*) AS scanCount,
               COALESCE(SUM(scannedItemCount), 0) AS itemsChecked,
               COALESCE(SUM(detectionCount), 0) AS threats
        FROM scan_sessions
    """)
    fun observeHistoryTotals(): Flow<ScanHistoryTotals>

    @Query("SELECT COUNT(*) FROM scan_sessions")
    fun observeCount(): Flow<Int>
}
