package com.safescan.scanner.scan

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.test.mock.MockContentResolver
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScanCoordinatorFileScanTest {
    private lateinit var context: Context
    private lateinit var resolver: MockContentResolver
    private lateinit var provider: TestDocumentProvider
    private lateinit var file: File
    private lateinit var sessions: RecordingScanSessionDao
    private lateinit var findings: RecordingScanFindingDao
    private lateinit var fingerprints: RecordingFileFingerprintDao

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        resolver = MockContentResolver()
        provider = TestDocumentProvider()
        provider.attachInfo(context, ProviderInfo().apply {
            authority = AUTHORITY
            exported = false
            grantUriPermissions = true
        })
        resolver.addProvider(AUTHORITY, provider)
        file = File(context.cacheDir, "safescan-file-scan-test.apk").apply {
            writeBytes("SafeScan file scan test payload".toByteArray())
        }
        provider.file = file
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
            resolver,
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
            resolver,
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
            resolver,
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
        provider.unreadableIds += "unreadable"
        val progress = coordinator().fileScan(
            resolver,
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
    fun reusesFingerprintForUnchangedDocumentWithoutOpeningItAgain() = runBlocking {
        val uri = documentUri("cached")
        val coordinator = coordinator()

        coordinator.fileScan(resolver, listOf(SelectedDocument(uri, "cached.apk"))).toList()
        assertEquals(1, provider.openCount)
        assertEquals(1, fingerprints.saved.size)

        coordinator.fileScan(resolver, listOf(SelectedDocument(uri, "cached.apk"))).toList()

        assertEquals("A matching URI, size and modified time should reuse the cached digest", 1, provider.openCount)
        assertEquals(2, sessions.sessions.size)
        assertTrue(sessions.sessions.all { it.status == "COMPLETED" })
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

    private class TestDocumentProvider : ContentProvider() {
        lateinit var file: File
        val unreadableIds = mutableSetOf<String>()
        var openCount = 0

        override fun onCreate() = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor {
            val columns = projection ?: arrayOf(OpenableColumns.SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            return MatrixCursor(columns).apply {
                addRow(columns.map { column ->
                    when (column) {
                        OpenableColumns.SIZE -> file.length()
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED -> file.lastModified()
                        else -> null
                    }
                })
            }
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            if (uri.lastPathSegment in unreadableIds) {
                throw java.io.FileNotFoundException("Test document is unreadable")
            }
            openCount++
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        override fun getType(uri: Uri): String = "application/vnd.android.package-archive"
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }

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
        override suspend fun save(fingerprint: FileFingerprintEntity) {
            saved[fingerprint.documentUri] = fingerprint
        }
        override suspend fun find(documentUri: String): FileFingerprintEntity? = saved[documentUri]
        override fun observeAll(): Flow<List<FileFingerprintEntity>> = emptyFlow()
        override suspend fun delete(documentUri: String) { saved.remove(documentUri) }
        override suspend fun clear() { saved.clear() }
    }

    companion object {
        private const val AUTHORITY = "com.safescan.test.documents"
    }
}
