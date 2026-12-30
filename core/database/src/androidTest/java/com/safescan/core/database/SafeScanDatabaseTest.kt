package com.safescan.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import com.safescan.core.database.entity.FileFingerprintEntity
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
    fun scanSessionAndFindingsPersistAndCascadeOnSessionDeletion() {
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
        val findingId = kotlinx.coroutines.runBlocking {
            findingDao.insert(
                ScanFindingEntity(
                    scanId = session.scanId,
                    itemType = "FILE",
                    displayName = "sample.apk",
                    riskLevel = "MALICIOUS",
                    reason = "Database persistence test",
                    detectedAtEpochMillis = 200L
                )
            )
        }

        assertNotNull(kotlinx.coroutines.runBlocking { sessionDao.findById(session.scanId) })
        assertNotNull(kotlinx.coroutines.runBlocking { findingDao.findById(findingId) })

        kotlinx.coroutines.runBlocking { sessionDao.deleteById(session.scanId) }

        assertNull(kotlinx.coroutines.runBlocking { sessionDao.findById(session.scanId) })
        assertNull(kotlinx.coroutines.runBlocking { findingDao.findById(findingId) })
    }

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
