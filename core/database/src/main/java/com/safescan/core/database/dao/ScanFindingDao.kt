package com.safescan.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.safescan.core.database.entity.ScanFindingEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanFindingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(finding: ScanFindingEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(findings: List<ScanFindingEntity>)

    @Query("SELECT * FROM scan_findings ORDER BY detectedAtEpochMillis DESC, findingId DESC")
    fun observeAll(): Flow<List<ScanFindingEntity>>

    @Query("SELECT * FROM scan_findings WHERE scanId = :scanId ORDER BY detectedAtEpochMillis DESC, findingId DESC")
    fun observeForScan(scanId: String): Flow<List<ScanFindingEntity>>

    @Query("SELECT * FROM scan_findings WHERE findingId = :findingId LIMIT 1")
    suspend fun findById(findingId: Long): ScanFindingEntity?

    @Query("UPDATE scan_findings SET actionTaken = :action WHERE findingId = :findingId")
    suspend fun updateAction(findingId: Long, action: String)

    @Query("SELECT COUNT(*) FROM scan_findings WHERE scanId = :scanId")
    suspend fun countForScan(scanId: String): Int

    @Query("SELECT COUNT(*) FROM scan_findings WHERE scanId = :scanId AND riskLevel = 'MALICIOUS'")
    suspend fun countDetectionsForScan(scanId: String): Int

    @Query("DELETE FROM scan_findings WHERE scanId = :scanId")
    suspend fun deleteForScan(scanId: String)
}
