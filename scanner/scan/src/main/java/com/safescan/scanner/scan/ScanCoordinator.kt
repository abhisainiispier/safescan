package com.safescan.scanner.scan

import android.content.ContentResolver
import android.database.Cursor
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.safescan.core.database.dao.FileFingerprintDao
import com.safescan.core.database.dao.ScanFindingDao
import com.safescan.core.database.dao.ScanSessionDao
import com.safescan.core.database.entity.FileFingerprintEntity
import com.safescan.core.database.entity.ScanFindingEntity
import com.safescan.core.database.entity.ScanSessionEntity
import com.safescan.scanner.detection.HashVerdict
import com.safescan.scanner.detection.MalwareDetectionEngine
import com.safescan.scanner.hash.ApkHashing
import com.safescan.scanner.hash.Sha256Hasher
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

/**
 * Executes scans over explicitly supplied inputs. It records only confirmed
 * signature matches as MALICIOUS; inaccessible/failed inputs are NOT_SCANNED.
 * NO_KNOWN_MATCH is not a guarantee that an item is safe.
 */
class ScanCoordinator @Inject constructor(
    private val sessionDao: ScanSessionDao,
    private val findingDao: ScanFindingDao,
    private val fingerprintDao: FileFingerprintDao,
    private val apkHashing: ApkHashing,
    private val hasher: Sha256Hasher,
    private val detectionEngine: MalwareDetectionEngine
) {
    fun quickScan(apps: List<InstalledApk>): Flow<ScanProgress> =
        scanApps(apps)

    fun fileScan(
        contentResolver: ContentResolver,
        documents: List<SelectedDocument>,
        preScanWarnings: List<String> = emptyList()
    ): Flow<ScanProgress> = flow {
        detectionEngine.ensureDefinitionsReady()
        val scanId = UUID.randomUUID().toString()
        val started = System.currentTimeMillis()
        sessionDao.insertOrReplace(
            ScanSessionEntity(scanId, ScanKind.FILE.databaseValue, started, status = "RUNNING")
        )
        var scanned = 0
        var detections = 0
        var errors = 0

        try {
        emit(ScanProgress.Started(scanId, documents.size))
        for ((index, document) in documents.withIndex()) {
            try {
                val metadata = readMetadata(contentResolver, document.uri)
                // Fingerprints are an optimization only; fall back to hashing if lookup fails.
                val cached = FileFingerprintCachePolicy.findReusable(
                    fingerprintDao,
                    document.uri.toString(),
                    metadata?.sizeBytes,
                    metadata?.lastModifiedEpochMillis
                )
                val hash = if (cached != null) {
                    com.safescan.scanner.hash.HashResult(cached.sha256, cached.sizeBytes)
                } else {
                    hasher.hashUri(contentResolver, document.uri)
                }
                val risk = when (val verdict = detectionEngine.check(hash.sha256)) {
                    is HashVerdict.KnownThreat -> {
                        detections++
                        findingDao.insert(
                            ScanFindingEntity(
                                scanId = scanId,
                                itemType = "FILE",
                                displayName = document.displayName,
                                documentUri = document.uri.toString(),
                                sha256 = hash.sha256,
                                riskLevel = "MALICIOUS",
                                reason = "SHA-256 matched signature: ${verdict.match.threatName}",
                                detectedAtEpochMillis = System.currentTimeMillis()
                            )
                        )
                        ScanRisk.MALICIOUS
                    }
                    is HashVerdict.KnownBenignMatch -> {
                        findingDao.insert(
                            ScanFindingEntity(
                                scanId = scanId,
                                itemType = "FILE",
                                displayName = document.displayName,
                                documentUri = document.uri.toString(),
                                sha256 = hash.sha256,
                                riskLevel = "KNOWN_BENIGN",
                                reason = "SHA-256 matched a dataset-labelled benign sample; this is not a safety guarantee.",
                                detectedAtEpochMillis = System.currentTimeMillis()
                            )
                        )
                        ScanRisk.KNOWN_BENIGN
                    }
                    HashVerdict.NoKnownMatch -> ScanRisk.NO_KNOWN_MATCH
                    is HashVerdict.InvalidHash -> {
                        errors++
                        findingDao.insert(
                            ScanFindingEntity(
                                scanId = scanId,
                                itemType = "FILE",
                                displayName = document.displayName,
                                documentUri = document.uri.toString(),
                                riskLevel = "NOT_SCANNED",
                                reason = "The calculated SHA-256 value was invalid and could not be checked",
                                detectedAtEpochMillis = System.currentTimeMillis()
                            )
                        )
                        ScanRisk.NOT_SCANNED
                    }
                }
                if (risk != ScanRisk.NOT_SCANNED && metadata?.sizeBytes != null && metadata.lastModifiedEpochMillis != null) {
                    FileFingerprintCachePolicy.saveBestEffort(
                        fingerprintDao,
                        FileFingerprintEntity(
                            documentUri = document.uri.toString(),
                            displayName = document.displayName,
                            sizeBytes = metadata.sizeBytes,
                            lastModifiedEpochMillis = metadata.lastModifiedEpochMillis,
                            sha256 = hash.sha256,
                            lastScannedAtEpochMillis = System.currentTimeMillis(),
                            lastKnownRiskLevel = risk.name
                        )
                    )
                }
                scanned++
                emit(ScanProgress.ItemCompleted(scanId, index + 1, documents.size, document.displayName, risk))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                errors++
                findingDao.insert(
                    ScanFindingEntity(
                        scanId = scanId,
                        itemType = "FILE",
                        displayName = document.displayName,
                        documentUri = document.uri.toString(),
                        riskLevel = "NOT_SCANNED",
                        reason = "The selected document could not be opened as a readable byte stream. Access may have been revoked or the provider may expose an unsupported virtual format (${error.javaClass.simpleName}).",
                        detectedAtEpochMillis = System.currentTimeMillis()
                    )
                )
                // Failed documents are still attempted items and must be reflected in
                // the persisted session's scannedItemCount, matching Quick Scan semantics.
                scanned++
                emit(ScanProgress.ItemCompleted(scanId, index + 1, documents.size, document.displayName, ScanRisk.NOT_SCANNED))
            }
        }
        finish(scanId, scanned, detections, errors, preScanWarnings)
        emit(ScanProgress.Finished(scanId, scanned, detections, errors))
        } catch (cancelled: CancellationException) {
            markCancelled(scanId, scanned)
            throw cancelled
        } catch (error: Exception) {
            markFailed(scanId, scanned, error)
            throw error
        }
    }

    private fun scanApps(apps: List<InstalledApk>): Flow<ScanProgress> = flow {
        detectionEngine.ensureDefinitionsReady()
        val scanId = UUID.randomUUID().toString()
        sessionDao.insertOrReplace(
            ScanSessionEntity(scanId, ScanKind.QUICK.databaseValue, System.currentTimeMillis(), status = "RUNNING")
        )
        var scanned = 0
        var detections = 0
        var errors = 0

        try {
        emit(ScanProgress.Started(scanId, apps.size))
        for ((index, app) in apps.withIndex()) {
            try {
                require(app.apkPaths.isNotEmpty()) { "No readable APK paths were provided" }
                val report = apkHashing.hashApkSet(app.packageName, app.apkPaths)
                var appRisk = ScanRisk.NO_KNOWN_MATCH
                var appHasInvalidHash = report.failures.isNotEmpty()
                var appHasInvalidHashVerdict = false
                var appHasThreat = false
                var appHasKnownBenign = false
                var appHasUnknownHash = false
                errors += report.failures.size
                report.failures.forEach { failure ->
                    findingDao.insert(
                        ScanFindingEntity(
                            scanId = scanId,
                            itemType = "APP_APK",
                            displayName = app.displayName,
                            packageName = app.packageName,
                            riskLevel = "NOT_SCANNED",
                            reason = "Could not hash APK split ${failure.file.name}: ${failure.reason}",
                            detectedAtEpochMillis = System.currentTimeMillis()
                        )
                    )
                }
                for (apk in report.files) {
                    when (val verdict = detectionEngine.check(apk.sha256)) {
                        is HashVerdict.KnownThreat -> {
                            if (!appHasThreat) {
                                appHasThreat = true
                                detections++
                                findingDao.insert(
                                    ScanFindingEntity(
                                        scanId = scanId,
                                        itemType = "APP_APK",
                                        displayName = app.displayName,
                                        packageName = app.packageName,
                                        sha256 = apk.sha256,
                                        riskLevel = "MALICIOUS",
                                        reason = "APK SHA-256 matched signature: ${verdict.match.threatName}",
                                        detectedAtEpochMillis = System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                        is HashVerdict.KnownBenignMatch -> {
                            appHasKnownBenign = true
                            findingDao.insert(
                                ScanFindingEntity(
                                    scanId = scanId,
                                    itemType = "APP_APK",
                                    displayName = app.displayName,
                                    packageName = app.packageName,
                                    sha256 = apk.sha256,
                                    riskLevel = "KNOWN_BENIGN",
                                    reason = "APK SHA-256 matched a dataset-labelled benign sample; this is not a safety guarantee.",
                                    detectedAtEpochMillis = System.currentTimeMillis()
                                )
                            )
                        }
                        HashVerdict.NoKnownMatch -> appHasUnknownHash = true
                        is HashVerdict.InvalidHash -> {
                            appHasInvalidHash = true
                            appHasInvalidHashVerdict = true
                            findingDao.insert(
                                ScanFindingEntity(
                                    scanId = scanId,
                                    itemType = "APP_APK",
                                    displayName = app.displayName,
                                    packageName = app.packageName,
                                    riskLevel = "NOT_SCANNED",
                                    reason = "The calculated SHA-256 value for APK ${apk.file.name} was invalid and could not be checked",
                                    detectedAtEpochMillis = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }
                // Count incomplete APK analysis even when another split already confirmed a threat.
                if (appHasInvalidHashVerdict) errors++
                // A confirmed threat takes precedence over an unreadable split APK.
                appRisk = when {
                    appHasThreat -> ScanRisk.MALICIOUS
                    appHasInvalidHash -> ScanRisk.NOT_SCANNED
                    appHasKnownBenign && !appHasUnknownHash -> ScanRisk.KNOWN_BENIGN
                    else -> ScanRisk.NO_KNOWN_MATCH
                }
                scanned++
                emit(ScanProgress.ItemCompleted(scanId, index + 1, apps.size, app.displayName, appRisk))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                errors++
                findingDao.insert(
                    ScanFindingEntity(
                        scanId = scanId,
                        itemType = "APP",
                        displayName = app.displayName,
                        packageName = app.packageName,
                        riskLevel = "NOT_SCANNED",
                        reason = "Could not read or analyse this app: ${error.javaClass.simpleName}",
                        detectedAtEpochMillis = System.currentTimeMillis()
                    )
                )
                // Count the app as attempted even when its APK set cannot be opened.
                scanned++
                emit(ScanProgress.ItemCompleted(scanId, index + 1, apps.size, app.displayName, ScanRisk.NOT_SCANNED))
            }
        }
        finish(scanId, scanned, detections, errors)
        emit(ScanProgress.Finished(scanId, scanned, detections, errors))
        } catch (cancelled: CancellationException) {
            markCancelled(scanId, scanned)
            throw cancelled
        } catch (error: Exception) {
            markFailed(scanId, scanned, error)
            throw error
        }
    }

    private data class DocumentMetadata(val sizeBytes: Long?, val lastModifiedEpochMillis: Long?)

    private suspend fun readMetadata(resolver: ContentResolver, uri: android.net.Uri): DocumentMetadata? =
        withContext(Dispatchers.IO) {
            try {
                resolver.query(
                    uri,
                    arrayOf(OpenableColumns.SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (!cursor.moveToFirst()) return@withContext null
                    DocumentMetadata(
                        sizeBytes = cursor.longOrNull(OpenableColumns.SIZE),
                        lastModifiedEpochMillis = cursor.longOrNull(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }

    private fun Cursor.longOrNull(columnName: String): Long? {
        val index = getColumnIndex(columnName)
        return if (index >= 0 && !isNull(index)) getLong(index) else null
    }

    private suspend fun markFailed(scanId: String, scanned: Int, error: Exception) =
        withContext(NonCancellable) {
            // Best-effort terminal state: preserve the original scan failure even if
            // the database is also unavailable while recording the failure.
            try {
                val session = sessionDao.findById(scanId) ?: return@withContext
                val detections = findingDao.countDetectionsForScan(scanId)
                sessionDao.insertOrReplace(
                    session.copy(
                        completedAtEpochMillis = System.currentTimeMillis(),
                        status = "FAILED",
                        scannedItemCount = scanned,
                        detectionCount = detections,
                        errorMessage = "Scan stopped unexpectedly: ${error.javaClass.simpleName}"
                    )
                )
            } catch (_: Exception) {
                // The original exception is rethrown by the caller.
            }
        }

    private suspend fun markCancelled(scanId: String, scanned: Int) = withContext(NonCancellable) {
        // Cancellation must remain cancellation even if the database is unavailable
        // while persisting the terminal state. Never replace the original cancellation
        // signal with a secondary persistence exception.
        try {
            val session = sessionDao.findById(scanId) ?: return@withContext
            val detections = findingDao.countDetectionsForScan(scanId)
            sessionDao.insertOrReplace(
                session.copy(
                    completedAtEpochMillis = System.currentTimeMillis(),
                    status = "CANCELLED",
                    scannedItemCount = scanned,
                    detectionCount = detections,
                    errorMessage = "Scan cancelled by the user"
                )
            )
        } catch (_: Exception) {
            // Best effort, matching markFailed: preserve the original cancellation.
        }
    }

    private suspend fun finish(
        scanId: String,
        scanned: Int,
        detections: Int,
        errors: Int,
        warnings: List<String> = emptyList()
    ) {
        val session = sessionDao.findById(scanId) ?: return
        sessionDao.insertOrReplace(
            session.copy(
                completedAtEpochMillis = System.currentTimeMillis(),
                status = ScanCompletenessPolicy.status(errors, warnings),
                scannedItemCount = scanned,
                detectionCount = detections,
                errorMessage = ScanCompletenessPolicy.message(errors, warnings)
            )
        )
    }
}
