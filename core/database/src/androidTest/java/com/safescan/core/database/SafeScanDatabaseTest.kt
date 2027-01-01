package com.safescan.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.safescan.core.database.entity.FileFingerprintEntity
import com.safescan.core.database.entity.MalwareSignatureEntity
import com.safescan.core.database.entity.ScanFindingEntity
import com.safescan.core.database.entity.ScanSessionEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SafeScanDatabaseTest {
    private lateinit var database: SafeScanDatabase

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, SafeScanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun scanSessionAndFindingsPersistAndCascadeOnSessionDeletion() = kotlinx.coroutines.runBlocking {
        val sessionDao = database.scanSessionDao()
        val findingDao = database.scanFindingDao()
        val session = ScanSessionEntity(
            scanId = "scan-db-test",
            scanType = "FILE",
            startedAtEpochMillis = 100L,
            status = "COMPLETED",
            scannedItemCount = 1
        )
        sessionDao.insertOrReplace(session)
        val findingId = findingDao.insert(
            ScanFindingEntity(
                scanId = session.scanId,
                itemType = "FILE",
                displayName = "sample.apk",
                riskLevel = "MALICIOUS",
                reason = "Database persistence test",
                detectedAtEpochMillis = 200L
            )
        )

        assertNotNull(sessionDao.findById(session.scanId))
        assertNotNull(findingDao.findById(findingId))

        sessionDao.deleteById(session.scanId)

        assertNull(sessionDao.findById(session.scanId))
        assertNull(findingDao.findById(findingId))
    }

    @Test
    fun historyTotalsAggregateEveryStoredSession() = kotlinx.coroutines.runBlocking {
        val dao = database.scanSessionDao()
        dao.insertOrReplace(
            ScanSessionEntity(
                scanId = "history-total-1",
                scanType = "FILE",
                startedAtEpochMillis = 100L,
                status = "COMPLETED",
                scannedItemCount = 12,
                detectionCount = 2
            )
        )
        dao.insertOrReplace(
            ScanSessionEntity(
                scanId = "history-total-2",
                scanType = "QUICK",
                startedAtEpochMillis = 200L,
                status = "COMPLETED",
                scannedItemCount = 25,
                detectionCount = 1
            )
        )

        val totals = kotlinx.coroutines.flow.first(dao.observeHistoryTotals())

        assertEquals(2, totals.scanCount)
        assertEquals(37, totals.itemsChecked)
        assertEquals(3, totals.threats)
    }

    @Test
    fun replacingSignatureSourceInstallsCompleteVerifiedSnapshot() = kotlinx.coroutines.runBlocking {
        val dao = database.malwareSignatureDao()
        val source = "test-source"
        val first = signature("a".repeat(64), source, "First test threat")
        val second = signature("b".repeat(64), source, "Second test threat")

        val installed = dao.replaceSource(source, listOf(first, second))

        assertEquals(2, installed)
        assertEquals(2, dao.countForSource(source))
        assertEquals(0, dao.countInvalidForSource(source))
        assertEquals(first, dao.findByHash(first.sha256))
        assertEquals(second, dao.findByHash(second.sha256))
    }

    @Test
    fun replacementPreservesOtherSignatureSources() = kotlinx.coroutines.runBlocking {
        val dao = database.malwareSignatureDao()
        val primary = signature("a".repeat(64), "primary", "Primary source threat")
        val secondary = signature("b".repeat(64), "secondary", "Secondary source threat")
        dao.replaceSource("primary", listOf(primary))
        dao.replaceSource("secondary", listOf(secondary))

        val updatedPrimary = signature("c".repeat(64), "primary", "Updated primary threat")
        dao.replaceSource("primary", listOf(updatedPrimary))

        assertNull(dao.findByHash(primary.sha256))
        assertEquals(updatedPrimary, dao.findByHash(updatedPrimary.sha256))
        assertEquals(secondary, dao.findByHash(secondary.sha256))
        assertEquals(1, dao.countForSource("secondary"))
    }

    @Test
    fun failedReplacementRollsBackAndPreservesPreviousSnapshot() = kotlinx.coroutines.runBlocking {
        val dao = database.malwareSignatureDao()
        val source = "test-source"
        val previous = signature("a".repeat(64), source, "Previously installed threat")
        val replacement = signature("b".repeat(64), source, "Replacement threat")
        dao.replaceSource(source, listOf(previous))

        database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER reject_test_signature BEFORE INSERT ON malware_signatures " +
                "WHEN NEW.sha256 = '${replacement.sha256}' " +
                "BEGIN SELECT RAISE(ABORT, 'forced test insert failure'); END"
        )

        try {
            dao.replaceSource(source, listOf(replacement))
            throw AssertionError("Expected forced insert failure")
        } catch (expected: android.database.SQLException) {
            // The transaction must restore the previous source snapshot.
        }

        assertEquals(1, dao.countForSource(source))
        assertEquals(previous, dao.findByHash(previous.sha256))
        assertNull(dao.findByHash(replacement.sha256))
        assertEquals(0, dao.countInvalidForSource(source))
    }

    private fun signature(hash: String, source: String, name: String) = MalwareSignatureEntity(
        sha256 = hash,
        threatName = name,
        source = source,
        updatedAtEpochMillis = 1_700_000_000_000L,
        confidence = "known"
    )

    @Test
    fun fileFingerprintCanBeSavedReadAndCleared() = kotlinx.coroutines.runBlocking {
        val dao = database.fileFingerprintDao()
        val fingerprint = FileFingerprintEntity(
            documentUri = "content://test/document/1",
            displayName = "sample.bin",
            sizeBytes = 512L,
            lastModifiedEpochMillis = 1234L,
            sha256 = "a".repeat(64),
            lastScannedAtEpochMillis = 5678L,
            lastKnownRiskLevel = "NO_KNOWN_MATCH"
        )

        dao.save(fingerprint)
        assertEquals(fingerprint, dao.find(fingerprint.documentUri))

        dao.clear()
        assertNull(dao.find(fingerprint.documentUri))
    }
}
