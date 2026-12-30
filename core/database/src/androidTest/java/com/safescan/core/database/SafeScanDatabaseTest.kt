package com.safescan.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import com.safescan.core.database.entity.MalwareSignatureEntity
import com.safescan.core.database.entity.ScanFindingEntity
import com.safescan.core.database.entity.ScanSessionEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SafeScanDatabaseTest {
    private lateinit var database: SafeScanDatabase

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            SafeScanDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun scanSessionAndFindingCanBeStoredAndObserved() = runBlocking {
        val session = ScanSessionEntity(
            scanId = "scan-1",
            scanType = "QUICK",
            startedAtEpochMillis = 100L,
            status = "COMPLETED",
            scannedItemCount = 3,
            detectionCount = 1
        )
        database.scanSessionDao().insertOrReplace(session)

        database.scanFindingDao().insert(
            ScanFindingEntity(
                scanId = session.scanId,
                itemType = "APP",
                displayName = "Example app",
                packageName = "com.example.app",
                sha256 = "a".repeat(64),
                riskLevel = "HIGH",
                reason = "Known test signature",
                detectedAtEpochMillis = 200L
            )
        )

        val sessions = database.scanSessionDao().observeAll().first()
        val findings = database.scanFindingDao().observeForScan("scan-1").first()

        assertEquals(1, sessions.size)
        assertEquals("scan-1", sessions.first().scanId)
        assertEquals(1, findings.size)
        assertEquals("com.example.app", findings.first().packageName)
    }

    @Test
    fun historyOrderingIsStableWhenSessionsShareStartTime() = runBlocking {
        val dao = database.scanSessionDao()
        dao.insertOrReplace(
            ScanSessionEntity(
                scanId = "scan-a",
                scanType = "QUICK",
                startedAtEpochMillis = 500L,
                status = "COMPLETED"
            )
        )
        dao.insertOrReplace(
            ScanSessionEntity(
                scanId = "scan-c",
                scanType = "FILE",
                startedAtEpochMillis = 500L,
                status = "CANCELLED"
            )
        )
        dao.insertOrReplace(
            ScanSessionEntity(
                scanId = "scan-b",
                scanType = "QUICK",
                startedAtEpochMillis = 400L,
                status = "COMPLETED_WITH_ERRORS"
            )
        )

        val sessions = dao.observeAll().first()
        val recent = dao.observeRecent(2).first()

        assertEquals(listOf("scan-c", "scan-a", "scan-b"), sessions.map { it.scanId })
        assertEquals(listOf("scan-c", "scan-a"), recent.map { it.scanId })
    }

    @Test
    fun deletingSessionCascadesToFindings() = runBlocking {
        database.scanSessionDao().insertOrReplace(
            ScanSessionEntity(
                scanId = "scan-2",
                scanType = "FILE",
                startedAtEpochMillis = 100L,
                status = "COMPLETED"
            )
        )
        database.scanFindingDao().insert(
            ScanFindingEntity(
                scanId = "scan-2",
                itemType = "FILE",
                displayName = "sample.bin",
                riskLevel = "LOW",
                reason = "No signature match",
                detectedAtEpochMillis = 200L
            )
        )

        database.scanSessionDao().deleteById("scan-2")

        assertTrue(database.scanFindingDao().observeForScan("scan-2").first().isEmpty())
    }

    @Test
    fun signatureCanBeInsertedAndLookedUpByHash() = runBlocking {
        val hash = "b".repeat(64)
        database.malwareSignatureDao().insertOrReplace(
            MalwareSignatureEntity(
                sha256 = hash,
                threatName = "Test.Detection",
                source = "unit-test",
                updatedAtEpochMillis = 300L
            )
        )

        assertTrue(database.malwareSignatureDao().containsHash(hash))
        assertNotNull(database.malwareSignatureDao().findByHash(hash))
        assertFalse(database.malwareSignatureDao().containsHash("c".repeat(64)))
    }
}
