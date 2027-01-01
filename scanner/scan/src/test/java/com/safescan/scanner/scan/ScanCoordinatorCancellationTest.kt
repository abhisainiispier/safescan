package com.safescan.scanner.scan

import com.safescan.core.database.dao.FileFingerprintDao
import com.safescan.core.database.dao.ScanFindingDao
import com.safescan.core.database.dao.ScanHistoryTotals
import com.safescan.core.database.dao.ScanSessionDao
import com.safescan.core.database.dao.ScanSessionWithFindings
import com.safescan.core.database.entity.FileFingerprintEntity
import com.safescan.core.database.entity.ScanFindingEntity
import com.safescan.core.database.entity.ScanSessionEntity
import com.safescan.scanner.detection.MalwareDetectionEngine
import com.safescan.scanner.detection.SignatureLookup
import com.safescan.scanner.detection.ThreatMatch
import com.safescan.scanner.hash.ApkHashing
import com.safescan.scanner.hash.Sha256Hasher
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanCoordinatorCancellationTest {
    @Test
    fun cancellingQuickScanAfterStartPersistsCancelledSession() = runBlocking {
        val sessions = RecordingScanSessionDao()
        val findings = RecordingScanFindingDao()
        val progress = coordinator(sessions, findings).quickScan(emptyList()).take(1).toList()

        assertEquals(1, progress.size)
        assertEquals(0, (progress.single() as ScanProgress.Started).totalItems)
        val saved = sessions.savedSession
        assertNotNull(saved)
        assertEquals("CANCELLED", saved?.status)
        assertEquals(0, saved?.scannedItemCount)
        assertEquals("Scan cancelled by the user", saved?.errorMessage)
        assertNotNull(saved?.completedAtEpochMillis)
    }

    @Test
    fun cancellationIsNotReplacedWhenTerminalStateCannotBePersisted() = runBlocking {
        val sessions = RecordingScanSessionDao(failCancelledWrite = true)
        val findings = RecordingScanFindingDao()

        val progress = coordinator(sessions, findings).quickScan(emptyList()).take(1).toList()

        assertEquals(1, progress.size)
        // The database failure is intentionally swallowed; the original flow cancellation
        // still completes normally for the collector and the last durable state stays RUNNING.
        assertEquals("RUNNING", sessions.savedSession?.status)
    }

    @Test
    fun unreadableApkSplitIsRecordedAsIncompleteScan() = runBlocking {
        val readable = File.createTempFile("safescan-coordinator-readable", ".apk")
        readable.writeText("test apk content")
        val missing = File.createTempFile("safescan-missing-split", ".apk").apply { delete() }
        val sessions = RecordingScanSessionDao()
        val findings = RecordingScanFindingDao()

        try {
            val progress = coordinator(sessions, findings).quickScan(
                listOf(InstalledApk("com.example.app", "Example app", listOf(readable.absolutePath, missing.absolutePath)))
            ).toList()

            val item = progress.filterIsInstance<ScanProgress.ItemCompleted>().single()
            assertEquals(ScanRisk.NOT_SCANNED, item.risk)
            assertEquals(1, (progress.last() as ScanProgress.Finished).errors)
            assertEquals("COMPLETED_WITH_ERRORS", sessions.savedSession?.status)
            assertEquals(1, sessions.savedSession?.scannedItemCount)
            assertTrue(findings.savedFindings.any { it.riskLevel == "NOT_SCANNED" })
        } finally {
            readable.delete()
        }
    }

    @Test
    fun lookupFailureIsRecordedAsNotScannedNotAsNoKnownMatch() = runBlocking {
        val apk = File.createTempFile("safescan-lookup-failure", ".apk")
        apk.writeText("lookup failure sample")
        val sessions = RecordingScanSessionDao()
        val findings = RecordingScanFindingDao()
        val lookup = object : SignatureLookup {
            override suspend fun find(sha256: String): ThreatMatch? {
                throw IllegalStateException("signature database unavailable")
            }
        }

        try {
            val progress = coordinator(sessions, findings, lookup).quickScan(
                listOf(InstalledApk("com.example.lookupfailure", "Lookup failure app", listOf(apk.absolutePath)))
            ).toList()

            val item = progress.filterIsInstance<ScanProgress.ItemCompleted>().single()
            val finished = progress.last() as ScanProgress.Finished
            assertEquals(ScanRisk.NOT_SCANNED, item.risk)
            assertEquals(1, finished.errors)
            assertEquals(0, finished.detections)
            assertEquals("COMPLETED_WITH_ERRORS", sessions.savedSession?.status)
            assertEquals("NOT_SCANNED", findings.savedFindings.single().riskLevel)
            assertTrue(findings.savedFindings.single().reason.contains("IllegalStateException"))
        } finally {
            apk.delete()
        }
    }

    @Test
    fun cancellationAfterCompletedItemPersistsPartialProgress() = runBlocking {
        val first = File.createTempFile("safescan-cancel-first", ".apk")
        val second = File.createTempFile("safescan-cancel-second", ".apk")
        first.writeText("first sample")
        second.writeText("second sample")
        val sessions = RecordingScanSessionDao()
        val findings = RecordingScanFindingDao()

        try {
            val progress = coordinator(sessions, findings).quickScan(
                listOf(
                    InstalledApk("com.example.first", "First app", listOf(first.absolutePath)),
                    InstalledApk("com.example.second", "Second app", listOf(second.absolutePath))
                )
            ).take(2).toList()

            assertEquals(2, progress.size)
            assertTrue(progress[1] is ScanProgress.ItemCompleted)
            assertEquals("CANCELLED", sessions.savedSession?.status)
            assertEquals(1, sessions.savedSession?.scannedItemCount)
            assertNotNull(sessions.savedSession?.completedAtEpochMillis)
        } finally {
            first.delete()
            second.delete()
        }
    }

    @Test
    fun appWithoutApkPathsIsRecordedAsNotScanned() = runBlocking {
        val sessions = RecordingScanSessionDao()
        val findings = RecordingScanFindingDao()

        val progress = coordinator(sessions, findings).quickScan(
            listOf(InstalledApk("com.example.noapk", "Unavailable app", emptyList()))
        ).toList()

        val item = progress.filterIsInstance<ScanProgress.ItemCompleted>().single()
        val finished = progress.last() as ScanProgress.Finished
        assertEquals(ScanRisk.NOT_SCANNED, item.risk)
        assertEquals(1, finished.errors)
        assertEquals(0, finished.detections)
        assertEquals("COMPLETED_WITH_ERRORS", sessions.savedSession?.status)
        assertEquals(1, sessions.savedSession?.scannedItemCount)
        assertEquals(0, sessions.savedSession?.detectionCount)
        assertEquals("NOT_SCANNED", findings.savedFindings.single().riskLevel)
    }

    @Test
    fun multipleUnreadableApkSplitsAreCountedIndividually() = runBlocking {
        val missingFirst = File.createTempFile("safescan-missing-first", ".apk").apply { delete() }
        val missingSecond = File.createTempFile("safescan-missing-second", ".apk").apply { delete() }
        val sessions = RecordingScanSessionDao()
        val findings = RecordingScanFindingDao()

        val progress = coordinator(sessions, findings).quickScan(
            listOf(
                InstalledApk(
                    "com.example.unreadable",
                    "Unreadable app",
                    listOf(missingFirst.absolutePath, missingSecond.absolutePath)
                )
            )
        ).toList()

        val item = progress.filterIsInstance<ScanProgress.ItemCompleted>().single()
        val finished = progress.last() as ScanProgress.Finished
        assertEquals(ScanRisk.NOT_SCANNED, item.risk)
        assertEquals(2, finished.errors)
        assertEquals(0, finished.detections)
        assertEquals("COMPLETED_WITH_ERRORS", sessions.savedSession?.status)
        assertEquals(1, sessions.savedSession?.scannedItemCount)
        assertEquals(2, findings.savedFindings.count { it.riskLevel == "NOT_SCANNED" })
    }

    @Test
    fun knownThreatTakesPrecedenceWhenAnotherApkSplitIsUnreadable() = runBlocking {
        val readable = File.createTempFile("safescan-mixed-readable", ".apk")
        readable.writeText("known malicious split")
        val missing = File.createTempFile("safescan-mixed-missing", ".apk").apply { delete() }
        val sessions = RecordingScanSessionDao()
        val findings = RecordingScanFindingDao()
        val lookup = object : SignatureLookup {
            override suspend fun find(sha256: String) =
                ThreatMatch(sha256, "Test.Split.Malware", "test-feed", "HIGH")
        }

        try {
            val progress = coordinator(sessions, findings, lookup).quickScan(
                listOf(InstalledApk("com.example.mixed", "Mixed app", listOf(readable.absolutePath, missing.absolutePath)))
            ).toList()

            val item = progress.filterIsInstance<ScanProgress.ItemCompleted>().single()
            val finished = progress.last() as ScanProgress.Finished
            assertEquals(ScanRisk.MALICIOUS, item.risk)
            assertEquals(1, finished.detections)
            assertEquals(1, finished.errors)
            assertEquals("COMPLETED_WITH_ERRORS", sessions.savedSession?.status)
            assertEquals(1, sessions.savedSession?.scannedItemCount)
            assertEquals(1, sessions.savedSession?.detectionCount)
            assertTrue(findings.savedFindings.any { it.riskLevel == "MALICIOUS" })
            assertTrue(findings.savedFindings.any { it.riskLevel == "NOT_SCANNED" })
        } finally {
            readable.delete()
        }
    }

    @Test
    fun knownSignatureMatchIsRecordedAsMalicious() = runBlocking {
        val apk = File.createTempFile("safescan-known-threat", ".apk")
        apk.writeText("known malicious sample")
        val sessions = RecordingScanSessionDao()
        val findings = RecordingScanFindingDao()
        val lookup = object : SignatureLookup {
            override suspend fun find(sha256: String) =
                ThreatMatch(sha256, "Test.Malware", "test-feed", "HIGH")
        }

        try {
            val progress = coordinator(sessions, findings, lookup).quickScan(
                listOf(InstalledApk("com.example.malware", "Test app", listOf(apk.absolutePath)))
            ).toList()

            val item = progress.filterIsInstance<ScanProgress.ItemCompleted>().single()
            assertEquals(ScanRisk.MALICIOUS, item.risk)
            assertEquals(1, (progress.last() as ScanProgress.Finished).detections)
            assertEquals("COMPLETED", sessions.savedSession?.status)
            assertEquals(1, sessions.savedSession?.detectionCount)
            assertEquals("MALICIOUS", findings.savedFindings.single().riskLevel)
            assertEquals("Test.Malware", findings.savedFindings.single().reason.substringAfter("signature: "))
        } finally {
            apk.delete()
        }
    }

    @Test
    fun unmatchedHashIsNotRecordedAsConfirmedSafeOrThreat() = runBlocking {
        val apk = File.createTempFile("safescan-unknown", ".apk")
        apk.writeText("unclassified sample")
        val sessions = RecordingScanSessionDao()
        val findings = RecordingScanFindingDao()

        try {
            val progress = coordinator(sessions, findings).quickScan(
                listOf(InstalledApk("com.example.unknown", "Unknown app", listOf(apk.absolutePath)))
            ).toList()

            val item = progress.filterIsInstance<ScanProgress.ItemCompleted>().single()
            assertEquals(ScanRisk.NO_KNOWN_MATCH, item.risk)
            assertEquals(0, (progress.last() as ScanProgress.Finished).detections)
            assertEquals("COMPLETED", sessions.savedSession?.status)
            assertEquals(0, sessions.savedSession?.detectionCount)
            assertTrue(findings.savedFindings.isEmpty())
        } finally {
            apk.delete()
        }
    }

    @Test
    fun unexpectedFinalizationFailurePersistsFailedStateAndRethrows() = runBlocking {
        val sessions = RecordingScanSessionDao(failFirstRead = true)
        val findings = RecordingScanFindingDao()
        var thrown: IllegalStateException? = null

        try {
            coordinator(sessions, findings).quickScan(emptyList()).toList()
        } catch (error: IllegalStateException) {
            thrown = error
        }

        assertNotNull(thrown)
        assertEquals("database read failed", thrown?.message)
        assertEquals("FAILED", sessions.savedSession?.status)
        assertEquals("Scan stopped unexpectedly: IllegalStateException", sessions.savedSession?.errorMessage)
        assertNotNull(sessions.savedSession?.completedAtEpochMillis)
    }

    private fun coordinator(
        sessions: RecordingScanSessionDao,
        findings: RecordingScanFindingDao,
        lookup: SignatureLookup = object : SignatureLookup {
            override suspend fun find(sha256: String) = null
        }
    ) = ScanCoordinator(
        sessionDao = sessions,
        findingDao = findings,
        fingerprintDao = RecordingFileFingerprintDao(),
        apkHashing = ApkHashing(Sha256Hasher()),
        hasher = Sha256Hasher(),
        detectionEngine = MalwareDetectionEngine(lookup)
    )

    private class RecordingFileFingerprintDao : FileFingerprintDao {
        private val fingerprints = mutableMapOf<String, FileFingerprintEntity>()
        override suspend fun save(fingerprint: FileFingerprintEntity) {
            fingerprints[fingerprint.documentUri] = fingerprint
        }
        override suspend fun find(documentUri: String): FileFingerprintEntity? = fingerprints[documentUri]
        override fun observeAll(): Flow<List<FileFingerprintEntity>> = emptyFlow()
        override suspend fun delete(documentUri: String) { fingerprints.remove(documentUri) }
        override suspend fun clear() { fingerprints.clear() }
    }

    private class RecordingScanSessionDao(
        private var failFirstRead: Boolean = false,
        private val failCancelledWrite: Boolean = false
    ) : ScanSessionDao {
        var savedSession: ScanSessionEntity? = null

        override suspend fun insertOrReplace(session: ScanSessionEntity) {
            if (failCancelledWrite && session.status == "CANCELLED") {
                throw IllegalStateException("database write failed")
            }
            savedSession = session
        }

        override fun observeAll(): Flow<List<ScanSessionEntity>> = emptyFlow()
        override fun observeWithFindings(): Flow<List<ScanSessionWithFindings>> = emptyFlow()
        override fun observeRecentWithFindings(limit: Int): Flow<List<ScanSessionWithFindings>> = emptyFlow()
        override fun observeWithFindings(scanId: String): Flow<ScanSessionWithFindings?> = emptyFlow()
        override suspend fun findById(scanId: String): ScanSessionEntity? {
            if (failFirstRead) {
                failFirstRead = false
                throw IllegalStateException("database read failed")
            }
            return savedSession?.takeIf { it.scanId == scanId }
        }
        override fun observeRecent(limit: Int): Flow<List<ScanSessionEntity>> = emptyFlow()
        override suspend fun deleteById(scanId: String) = Unit
        override suspend fun deleteOlderThan(cutoffEpochMillis: Long): Int = 0
        override fun observeHistoryTotals(): Flow<ScanHistoryTotals> = emptyFlow()
        override fun observeCount(): Flow<Int> = emptyFlow()
    }

    private class RecordingScanFindingDao : ScanFindingDao {
        val savedFindings = mutableListOf<ScanFindingEntity>()

        override suspend fun insert(finding: ScanFindingEntity): Long {
            savedFindings += finding
            return savedFindings.size.toLong()
        }
        override suspend fun insertAll(findings: List<ScanFindingEntity>) {
            savedFindings += findings
        }
        override fun observeAll(): Flow<List<ScanFindingEntity>> = emptyFlow()
        override fun observeForScan(scanId: String): Flow<List<ScanFindingEntity>> = emptyFlow()
        override suspend fun findById(findingId: Long): ScanFindingEntity? = null
        override suspend fun updateAction(findingId: Long, action: String) = Unit
        override suspend fun countForScan(scanId: String): Int = savedFindings.count { it.scanId == scanId }
        override suspend fun countDetectionsForScan(scanId: String): Int =
            savedFindings.count { it.scanId == scanId && it.riskLevel == "MALICIOUS" }
        override suspend fun deleteForScan(scanId: String) = Unit
    }
}
