package com.safescan.scanner.scan

import com.safescan.core.database.dao.ScanFindingDao
import com.safescan.core.database.dao.ScanSessionDao
import com.safescan.core.database.dao.ScanSessionWithFindings
import com.safescan.core.database.entity.ScanFindingEntity
import com.safescan.core.database.entity.ScanSessionEntity
import com.safescan.scanner.detection.MalwareDetectionEngine
import com.safescan.scanner.detection.SignatureLookup
import com.safescan.scanner.hash.ApkHashing
import com.safescan.scanner.hash.Sha256Hasher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ScanCoordinatorCancellationTest {
    @Test
    fun cancellingQuickScanAfterStartPersistsCancelledSession() = runBlocking {
        val sessions = RecordingScanSessionDao()
        val findings = EmptyScanFindingDao()
        val coordinator = ScanCoordinator(
            sessionDao = sessions,
            findingDao = findings,
            apkHashing = ApkHashing(Sha256Hasher()),
            hasher = Sha256Hasher(),
            detectionEngine = MalwareDetectionEngine(object : SignatureLookup {
                override suspend fun find(sha256: String) = null
            })
        )

        val progress = coordinator.quickScan(emptyList()).take(1).toList()

        assertEquals(1, progress.size)
        assertEquals(0, (progress.single() as ScanProgress.Started).totalItems)
        val saved = sessions.savedSession
        assertNotNull(saved)
        assertEquals("CANCELLED", saved?.status)
        assertEquals(0, saved?.scannedItemCount)
        assertEquals("Scan cancelled by the user", saved?.errorMessage)
        assertNotNull(saved?.completedAtEpochMillis)
    }

    private class RecordingScanSessionDao : ScanSessionDao {
        var savedSession: ScanSessionEntity? = null

        override suspend fun insertOrReplace(session: ScanSessionEntity) {
            savedSession = session
        }

        override fun observeAll(): Flow<List<ScanSessionEntity>> = emptyFlow()
        override fun observeWithFindings(): Flow<List<ScanSessionWithFindings>> = emptyFlow()
        override fun observeRecentWithFindings(limit: Int): Flow<List<ScanSessionWithFindings>> = emptyFlow()
        override fun observeWithFindings(scanId: String): Flow<ScanSessionWithFindings?> = emptyFlow()
        override suspend fun findById(scanId: String): ScanSessionEntity? =
            savedSession?.takeIf { it.scanId == scanId }
        override fun observeRecent(limit: Int): Flow<List<ScanSessionEntity>> = emptyFlow()
        override suspend fun deleteById(scanId: String) = Unit
        override suspend fun deleteOlderThan(cutoffEpochMillis: Long): Int = 0
        override fun observeCount(): Flow<Int> = emptyFlow()
    }

    private class EmptyScanFindingDao : ScanFindingDao {
        override suspend fun insert(finding: ScanFindingEntity): Long = 1L
        override suspend fun insertAll(findings: List<ScanFindingEntity>) = Unit
        override fun observeAll(): Flow<List<ScanFindingEntity>> = emptyFlow()
        override fun observeForScan(scanId: String): Flow<List<ScanFindingEntity>> = emptyFlow()
        override suspend fun findById(findingId: Long): ScanFindingEntity? = null
        override suspend fun updateAction(findingId: Long, action: String) = Unit
        override suspend fun countForScan(scanId: String): Int = 0
        override suspend fun countDetectionsForScan(scanId: String): Int = 0
        override suspend fun deleteForScan(scanId: String) = Unit
    }
}
