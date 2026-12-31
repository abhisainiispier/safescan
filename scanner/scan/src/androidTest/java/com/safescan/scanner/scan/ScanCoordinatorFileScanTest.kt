package com.safescan.scanner.scan

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.safescan.core.database.dao.FileFingerprintDao
import com.safescan.core.database.dao.ScanFindingDao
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScanCoordinatorFileScanTest {
    private lateinit var context: Context
    private lateinit var file: File
    private lateinit var sessions: RecordingScanSessionDao
    private lateinit var findings: RecordingScanFindingDao
    private lateinit var fingerprints: RecordingFileFingerprintDao

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        TestDocumentStore.reset()
        file = File(context.cacheDir, "safescan-file-scan-test.apk").apply {
            writeBytes("SafeScan file scan test payload".toByteArray())
        }
        TestDocumentStore.file = file
        sessions = RecordingScanSessionDao()
        findings = RecordingScanFindingDao()
        fingerprints = RecordingFileFingerprintDao()
    }

    @After
    fun tearDown() {
        file.delete()
    }

    @Test
    fun scansUnknownFileAndPersistsCompletedSession() = runBlocking {
        val progress = coordinator().fileScan(
            context.contentResolver,
            listOf(SelectedDocument(documentUri("unknown"), "unknown.apk"))
        ).toList()

        val item = progress.filterIsInstance<ScanProgress.ItemCompleted>().single()
        val finished = progress.last() as ScanProgress.Finished
        assertEquals(ScanRisk.NO_KNOWN_MATCH, item.risk)
        assertEquals(1, finished.scanned)
        assertEquals(0, finished.detections)
        assertEquals(0, finished.errors)
        assertEquals("COMPLETED", sessions.savedSession?.status)
        assertEquals(1, sessions.savedSession?.scannedItemCount)
        assertTrue(findings.savedFindings.isEmpty())
    }

    @Test
    fun cancellingFileScanAfterStartPersistsCancelledSession() = runBlocking {
        val progress = coordinator().fileScan(
            context.contentResolver,
            listOf(SelectedDocument(documentUri("cancelled"), "cancelled.apk"))
        ).take(1).toList()

        assertEquals(1, progress.size)
        assertTrue(progress.single() is ScanProgress.Started)
        assertEquals("CANCELLED", sessions.savedSession?.status)
        assertEquals(0, sessions.savedSession?.scannedItemCount)
        assertEquals("Scan cancelled by the user", sessions.savedSession?.errorMessage)
        assertTrue(sessions.savedSession?.completedAtEpochMillis != null)
        assertTrue(findings.savedFindings.isEmpty())
    }

    @Test
    fun recordsKnownThreatAndPersistsFinding() = runBlocking {
        val digest = Sha256Hasher().hashFile(file).sha256
        val progress = coordinator(object : SignatureLookup {
            override suspend fun find(sha256: String) =
                if (sha256 == digest) ThreatMatch(sha256, "Test.File.Malware", "test-feed", "HIGH") else null
        }).fileScan(
            context.contentResolver,
            listOf(SelectedDocument(documentUri("malicious"), "malicious.apk"))
        ).toList()

        val item = progress.filterIsInstance<ScanProgress.ItemCompleted>().single()
        val finished = progress.last() as ScanProgress.Finished
        assertEquals(ScanRisk.MALICIOUS, item.risk)
        assertEquals(1, finished.detections)
        assertEquals("COMPLETED", sessions.savedSession?.status)
        assertEquals(1, sessions.savedSession?.detectionCount)
        assertEquals("MALICIOUS", findings.savedFindings.single().riskLevel)
        assertEquals(digest, findings.savedFindings.single().sha256)
    }

    @Test
    fun unreadableDocumentIsRecordedAndCountedAsError() = runBlocking {
        TestDocumentStore.unreadableIds += "unreadable"
        val progress = coordinator().fileScan(
            context.contentResolver,
            listOf(SelectedDocument(documentUri("unreadable"), "unreadable.apk"))
        ).toList()

        val item = progress.filterIsInstance<ScanProgress.ItemCompleted>().single()
        val finished = progress.last() as ScanProgress.Finished
        assertEquals(ScanRisk.NOT_SCANNED, item.risk)
        assertEquals(1, finished.scanned)
        assertEquals(1, finished.errors)
        assertEquals("COMPLETED_WITH_ERRORS", sessions.savedSession?.status)
        assertEquals(1, sessions.savedSession?.scannedItemCount)
        assertEquals("NOT_SCANNED", findings.savedFindings.single().riskLevel)
    }

    @Test
    fun unreadableDocumentDoesNotPreventFollowingDocumentsFromBeingScanned() = runBlocking {
        TestDocumentStore.unreadableIds += "unreadable-first"

        val progress = coordinator().fileScan(
            context.contentResolver,
            listOf(
                SelectedDocument(documentUri("unreadable-first"), "locked.pdf"),
                SelectedDocument(documentUri("readable-second"), "readable.apk")
            )
        ).toList()

        val items = progress.filterIsInstance<ScanProgress.ItemCompleted>()
        val finished = progress.last() as ScanProgress.Finished

        assertEquals(2, items.size)
        assertEquals(ScanRisk.NOT_SCANNED, items[0].risk)
        assertEquals(ScanRisk.NO_KNOWN_MATCH, items[1].risk)
        assertEquals("readable.apk", items[1].name)
        assertEquals(2, finished.scanned)
        assertEquals(0, finished.detections)
        assertEquals(1, finished.errors)
        assertEquals("COMPLETED_WITH_ERRORS", sessions.savedSession?.status)
        assertEquals(2, sessions.savedSession?.scannedItemCount)
        assertEquals(1, findings.savedFindings.count { it.riskLevel == "NOT_SCANNED" })
        assertEquals(1, TestDocumentStore.openCount)
    }

    @Test
    fun signatureLookupFailureMarksOnlyAffectedDocumentNotScanned() = runBlocking {
        val progress = coordinator(object : SignatureLookup {
            override suspend fun find(sha256: String): ThreatMatch? {
                throw IllegalStateException("signature lookup unavailable")
            }
        }).fileScan(
            context.contentResolver,
            listOf(
                SelectedDocument(documentUri("lookup-failure"), "lookup-failure.apk"),
                SelectedDocument(documentUri("normal-after-failure"), "normal-after-failure.apk")
            )
        ).toList()

        val items = progress.filterIsInstance<ScanProgress.ItemCompleted>()
        val finished = progress.last() as ScanProgress.Finished

        assertEquals(2, items.size)
        assertEquals(ScanRisk.NOT_SCANNED, items[0].risk)
        assertEquals(ScanRisk.NOT_SCANNED, items[1].risk)
        assertEquals(2, finished.scanned)
        assertEquals(2, finished.errors)
        assertEquals("COMPLETED_WITH_ERRORS", sessions.savedSession?.status)
        assertEquals(2, findings.savedFindings.count { it.riskLevel == "NOT_SCANNED" })
        assertTrue(findings.savedFindings.all { it.reason.contains("IllegalStateException") })
    }

    @Test
    fun reusesFingerprintForUnchangedDocumentWithoutOpeningItAgain() = runBlocking {
        val uri = documentUri("cached")
        val coordinator = coordinator()

        coordinator.fileScan(context.contentResolver, listOf(SelectedDocument(uri, "cached.apk"))).toList()
        assertEquals(1, TestDocumentStore.openCount)
        assertEquals(1, fingerprints.saved.size)

        coordinator.fileScan(context.contentResolver, listOf(SelectedDocument(uri, "cached.apk"))).toList()

        assertEquals("A matching URI, size and modified time should reuse the cached digest", 1, TestDocumentStore.openCount)
        assertEquals(2, sessions.sessions.size)
        assertTrue(sessions.sessions.all { it.status == "COMPLETED" })
    }


    @Test
    fun changedDocumentMetadataInvalidatesFingerprintAndRehashesFile() = runBlocking {
        val uri = documentUri("changed")
        val coordinator = coordinator()

        coordinator.fileScan(context.contentResolver, listOf(SelectedDocument(uri, "changed.apk"))).toList()
        val originalDigest = fingerprints.saved[uri.toString()]?.sha256
        assertEquals(1, TestDocumentStore.openCount)

        // A changed size is a reliable metadata signal that the previous digest is stale.
        file.writeBytes("SafeScan file scan test payload with changed contents".toByteArray())
        file.setLastModified(file.lastModified() + 5_000L)

        coordinator.fileScan(context.contentResolver, listOf(SelectedDocument(uri, "changed.apk"))).toList()

        val refreshed = fingerprints.saved[uri.toString()]
        assertEquals(2, TestDocumentStore.openCount)
        assertTrue(refreshed != null)
        assertTrue(refreshed?.sha256 != originalDigest)
        assertEquals(file.length(), refreshed?.sizeBytes)
        assertEquals("COMPLETED", sessions.savedSession?.status)
    }

    @Test
    fun fingerprintReadFailureFallsBackToHashingAndCompletesScan() = runBlocking {
        fingerprints.failFind = true
        val progress = coordinator().fileScan(
            context.contentResolver,
            listOf(SelectedDocument(documentUri("cache-read-failure"), "cache-read-failure.apk"))
        ).toList()

        val finished = progress.last() as ScanProgress.Finished
        assertEquals(1, TestDocumentStore.openCount)
        assertEquals(1, finished.scanned)
        assertEquals(0, finished.errors)
        assertEquals("COMPLETED", sessions.savedSession?.status)
    }

    @Test
    fun fingerprintWriteFailureDoesNotFailCompletedScan() = runBlocking {
        fingerprints.failSave = true
        val progress = coordinator().fileScan(
            context.contentResolver,
            listOf(SelectedDocument(documentUri("cache-write-failure"), "cache-write-failure.apk"))
        ).toList()

        val finished = progress.last() as ScanProgress.Finished
        assertEquals(1, TestDocumentStore.openCount)
        assertEquals(1, finished.scanned)
        assertEquals(0, finished.errors)
        assertEquals("COMPLETED", sessions.savedSession?.status)
        assertTrue(findings.savedFindings.isEmpty())
    }

    private fun coordinator(
        lookup: SignatureLookup = object : SignatureLookup {
            override suspend fun find(sha256: String) = null
        }
    ) = ScanCoordinator(
        sessionDao = sessions,
        findingDao = findings,
        fingerprintDao = fingerprints,
        apkHashing = ApkHashing(Sha256Hasher()),
        hasher = Sha256Hasher(),
        detectionEngine = MalwareDetectionEngine(lookup)
    )

    private fun documentUri(id: String): Uri = Uri.parse("content://$AUTHORITY/$id")


    private class RecordingScanSessionDao : ScanSessionDao {
        val sessions = mutableListOf<ScanSessionEntity>()
        var savedSession: ScanSessionEntity? = null
        override suspend fun insertOrReplace(session: ScanSessionEntity) {
            val index = sessions.indexOfFirst { it.scanId == session.scanId }
            if (index >= 0) sessions[index] = session else sessions += session
            savedSession = session
        }
        override fun observeAll(): Flow<List<ScanSessionEntity>> = emptyFlow()
        override fun observeWithFindings(): Flow<List<ScanSessionWithFindings>> = emptyFlow()
        override fun observeRecentWithFindings(limit: Int): Flow<List<ScanSessionWithFindings>> = emptyFlow()
        override fun observeWithFindings(scanId: String): Flow<ScanSessionWithFindings?> = emptyFlow()
        override suspend fun findById(scanId: String): ScanSessionEntity? = sessions.firstOrNull { it.scanId == scanId }
        override fun observeRecent(limit: Int): Flow<List<ScanSessionEntity>> = emptyFlow()
        override suspend fun deleteById(scanId: String) = Unit
        override suspend fun deleteOlderThan(cutoffEpochMillis: Long): Int = 0
        override fun observeCount(): Flow<Int> = emptyFlow()
    }

    private class RecordingScanFindingDao : ScanFindingDao {
        val savedFindings = mutableListOf<ScanFindingEntity>()
        override suspend fun insert(finding: ScanFindingEntity): Long {
            savedFindings += finding
            return savedFindings.size.toLong()
        }
        override suspend fun insertAll(findings: List<ScanFindingEntity>) { savedFindings += findings }
        override fun observeAll(): Flow<List<ScanFindingEntity>> = emptyFlow()
        override fun observeForScan(scanId: String): Flow<List<ScanFindingEntity>> = emptyFlow()
        override suspend fun findById(findingId: Long): ScanFindingEntity? = null
        override suspend fun updateAction(findingId: Long, action: String) = Unit
        override suspend fun countForScan(scanId: String): Int = savedFindings.count { it.scanId == scanId }
        override suspend fun countDetectionsForScan(scanId: String): Int =
            savedFindings.count { it.scanId == scanId && it.riskLevel == "MALICIOUS" }
        override suspend fun deleteForScan(scanId: String) = Unit
    }

    private class RecordingFileFingerprintDao : FileFingerprintDao {
        val saved = mutableMapOf<String, FileFingerprintEntity>()
        var failFind = false
        var failSave = false
        override suspend fun save(fingerprint: FileFingerprintEntity) {
            check(!failSave) { "Simulated fingerprint cache write failure" }
            saved[fingerprint.documentUri] = fingerprint
        }
        override suspend fun find(documentUri: String): FileFingerprintEntity? {
            check(!failFind) { "Simulated fingerprint cache read failure" }
            return saved[documentUri]
        }
        override fun observeAll(): Flow<List<FileFingerprintEntity>> = emptyFlow()
        override suspend fun delete(documentUri: String) { saved.remove(documentUri) }
        override suspend fun clear() { saved.clear() }
    }

    companion object {
        private const val AUTHORITY = "com.safescan.test.documents"
    }
}
