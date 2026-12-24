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
