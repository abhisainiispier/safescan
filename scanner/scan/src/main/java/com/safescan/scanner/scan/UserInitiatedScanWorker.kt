package com.safescan.scanner.scan

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.safescan.scanner.detection.DefinitionsUnavailableException
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect

/**
 * Persistent, user-initiated scan. WorkManager owns its lifetime across Activity
 * recreation and process restarts; the foreground notification makes long work visible.
 */
@HiltWorker
class UserInitiatedScanWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val installedAppSource: InstalledAppSource,
    private val scanCoordinator: ScanCoordinator
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val kind = inputData.getString(KEY_KIND) ?: return failure("Unknown scan type.")
        return try {
            setForeground(foregroundInfo("Preparing scan…"))
            val requestId = inputData.getString(KEY_REQUEST_ID)
                ?: return failure("The scan request is missing. Select the files again.")
            val requestStore = ScanRequestStore(applicationContext)
            val savedRequest = requestStore.load(requestId)
                ?: return failure("The saved scan request is unavailable. Select the files again.")
            if (savedRequest.kind != kind) {
                requestStore.delete(requestId)
                return failure("The saved scan request is invalid. Select the files again.")
            }
            val documents = savedRequest.documents

            val flow = if (kind == KIND_QUICK) {
                val apps = installedAppSource.getInstalledApps()
                if (apps.isEmpty()) {
                    requestStore.delete(requestId)
                    return failure("No visible apps were available to scan.")
                }
                scanCoordinator.quickScan(apps)
            } else {
                val warnings = savedRequest.warnings
                scanCoordinator.fileScan(applicationContext.contentResolver, documents, warnings)
            }

            var scanned = 0
            var total = 0
            var detections = 0
            var errors = 0
            flow.collect { progress ->
                when (progress) {
                    is ScanProgress.Started -> {
                        total = progress.totalItems
                        publish(progress.scanId, 0, total, null, 0, 0)
                    }
                    is ScanProgress.ItemCompleted -> {
                        scanned = progress.completed
                        total = progress.total
                        if (progress.risk == ScanRisk.MALICIOUS) detections++
                        publish(progress.scanId, scanned, total, progress.name, detections, errors)
                    }
                    is ScanProgress.Finished -> {
                        scanned = progress.scanned
                        total = progress.scanned
                        detections = progress.detections
                        errors = progress.errors
                        publish(progress.scanId, scanned, total, null, detections, errors)
                    }
                }
            }
            requestStore.delete(requestId)
            Result.success(
                Data.Builder()
                    .putInt(KEY_SCANNED, scanned)
                    .putInt(KEY_DETECTIONS, detections)
                    .putInt(KEY_ERRORS, errors)
                    .putStringArray(KEY_WARNINGS, savedRequest.warnings.toTypedArray())
                    .build()
            )
        } catch (cancelled: CancellationException) {
            // Explicit user cancellation is marked before WorkManager is cancelled.
            // Platform stops have no marker, so their request remains resumable.
            inputData.getString(KEY_REQUEST_ID)?.let { requestId ->
                val store = ScanRequestStore(applicationContext)
                if (store.wasUserCancelled(requestId)) store.delete(requestId)
            }
            throw cancelled
        } catch (error: DefinitionsUnavailableException) {
            inputData.getString(KEY_REQUEST_ID)?.let { ScanRequestStore(applicationContext).delete(it) }
            failure(error.message ?: "Virus definitions are missing or outdated.", ERROR_CODE_DEFINITIONS_UNAVAILABLE)
        } catch (error: Exception) {
            inputData.getString(KEY_REQUEST_ID)?.let { ScanRequestStore(applicationContext).delete(it) }
            failure(error.message ?: error.javaClass.simpleName)
        }
    }

    private suspend fun publish(
        scanId: String,
        completed: Int,
        total: Int,
        current: String?,
        detections: Int,
        errors: Int
    ) {
        setProgress(
            Data.Builder()
                .putString(KEY_SCAN_ID, scanId)
                .putInt(KEY_COMPLETED, completed)
                .putInt(KEY_TOTAL, total)
                .putString(KEY_CURRENT, current)
                .putInt(KEY_DETECTIONS, detections)
                .putInt(KEY_ERRORS, errors)
                .build()
        )
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification("Checked $completed of $total items"))
    }

    private fun foregroundInfo(message: String): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "SafeScan protection", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val type = if (Build.VERSION.SDK_INT >= 34) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else 0
        return ForegroundInfo(NOTIFICATION_ID, buildNotification(message), type)
    }

    private fun buildNotification(message: String): Notification =
        NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("SafeScan scan in progress")
            .setContentText(message)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun failure(message: String, errorCode: String = ERROR_CODE_SCAN_FAILED): Result = Result.failure(
        Data.Builder().putString(KEY_ERROR, message).putString(KEY_ERROR_CODE, errorCode).build()
    )

    companion object {
        const val UNIQUE_WORK_NAME = "safescan-user-initiated-scan"
        const val TAG = "safescan-user-scan"
        const val KIND_QUICK = "QUICK"
        const val KIND_FILES = "FILES"
        const val KEY_KIND = "kind"
        const val KEY_REQUEST_ID = "request_id"
        const val KEY_SCAN_ID = "scan_id"
        const val KEY_COMPLETED = "completed"
        const val KEY_TOTAL = "total"
        const val KEY_CURRENT = "current"
        const val KEY_DETECTIONS = "detections"
        const val KEY_ERRORS = "errors"
        const val KEY_WARNINGS = "warnings"
        const val KEY_SCANNED = "scanned"
        const val KEY_ERROR = "error"
        const val KEY_ERROR_CODE = "error_code"
        const val ERROR_CODE_SCAN_FAILED = "SCAN_FAILED"
        const val ERROR_CODE_DEFINITIONS_UNAVAILABLE = "DEFINITIONS_UNAVAILABLE"
        private const val CHANNEL_ID = "safescan_scan"
        private const val NOTIFICATION_ID = 4201
    }
}
