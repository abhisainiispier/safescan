package com.safescan.scanner.scan

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect

@HiltWorker
class InstalledAppScanWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val installedAppSource: InstalledAppSource,
    private val scanCoordinator: ScanCoordinator
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val packageName = inputData.getString(KEY_PACKAGE_NAME)
            ?.takeIf { it.isNotBlank() } ?: return Result.failure()

        if (!InstalledAppScanRetryPolicy.shouldRetry(runAttemptCount)) return Result.failure()

        val app = try {
            installedAppSource.getInstalledApp(packageName)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            publishRetryProgress(packageName, error)
            return Result.retry()
        } ?: return Result.success(
            terminalData(packageName, "SKIPPED_NOT_INSTALLED")
        )

        return try {
            var hadScanErrors = false
            scanCoordinator.quickScan(listOf(app)).collect { progress ->
                when (progress) {
                    is ScanProgress.Started -> setProgress(
                        progressData(
                            phase = "SCANNING",
                            completed = 0,
                            total = progress.totalItems
                        )
                    )
                    is ScanProgress.ItemCompleted -> setProgress(
                        progressData(
                            phase = "SCANNING",
                            completed = progress.completed,
                            total = progress.total,
                            currentItem = progress.name,
                            risk = progress.risk.name
                        )
                    )
                    is ScanProgress.Finished -> {
                        hadScanErrors = progress.errors > 0
                        setProgress(
                            progressData(
                                phase = if (hadScanErrors) "COMPLETED_WITH_ERRORS" else "COMPLETED",
                                completed = progress.scanned,
                                total = progress.scanned,
                                errors = progress.errors,
                                detections = progress.detections
                            )
                        )
                    }
                }
            }
            val finalPhase = if (hadScanErrors) "COMPLETED_WITH_ERRORS" else "COMPLETED"
            val output = terminalData(
                packageName = packageName,
                status = finalPhase,
                errors = if (hadScanErrors) 1 else 0
            )
            if (hadScanErrors) Result.failure(output) else Result.success(output)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            publishRetryProgress(packageName, error)
            Result.retry()
        }
    }

    companion object {
        const val KEY_PACKAGE_NAME = "package_name"
        const val TAG = "installed-app-scan"

        const val KEY_PROGRESS_PHASE = "scan_phase"
        const val KEY_PROGRESS_COMPLETED = "scan_completed"
        const val KEY_PROGRESS_TOTAL = "scan_total"
        const val KEY_PROGRESS_CURRENT_ITEM = "scan_current_item"
        const val KEY_PROGRESS_RISK = "scan_current_risk"
        const val KEY_PROGRESS_ERRORS = "scan_errors"
        const val KEY_PROGRESS_DETECTIONS = "scan_detections"
        const val KEY_RESULT_STATUS = "scan_result_status"
        const val KEY_RESULT_PACKAGE_NAME = "scan_result_package"
        const val KEY_RESULT_ERROR_TYPE = "scan_result_error_type"

        private fun terminalData(
            packageName: String,
            status: String,
            errors: Int = 0
        ): Data = Data.Builder()
            .putString(KEY_RESULT_STATUS, status)
            .putString(KEY_RESULT_PACKAGE_NAME, packageName)
            .putInt(KEY_PROGRESS_ERRORS, errors)
            .build()

        private suspend fun InstalledAppScanWorker.publishRetryProgress(
            packageName: String,
            error: Exception
        ) {
            setProgress(
                Data.Builder()
                    .putString(KEY_PROGRESS_PHASE, "RETRY_PENDING")
                    .putString(KEY_RESULT_PACKAGE_NAME, packageName)
                    .putString(KEY_RESULT_ERROR_TYPE, error.javaClass.simpleName)
                    .putInt("scan_retry_attempt", runAttemptCount + 1)
                    .build()
            )
        }

        private fun progressData(
            phase: String,
            completed: Int,
            total: Int,
            currentItem: String? = null,
            risk: String? = null,
            errors: Int = 0,
            detections: Int = 0
        ): Data = Data.Builder()
            .putString(KEY_PROGRESS_PHASE, phase)
            .putInt(KEY_PROGRESS_COMPLETED, completed)
            .putInt(KEY_PROGRESS_TOTAL, total)
            .putString(KEY_PROGRESS_CURRENT_ITEM, currentItem)
            .putString(KEY_PROGRESS_RISK, risk)
            .putInt(KEY_PROGRESS_ERRORS, errors)
            .putInt(KEY_PROGRESS_DETECTIONS, detections)
            .build()
    }
}

/** Allows the initial execution plus five retries; attempt count zero is the first execution. */
internal object InstalledAppScanRetryPolicy {
    private const val MAX_RETRIES = 5

    fun shouldRetry(runAttemptCount: Int): Boolean =
        runAttemptCount in 0..MAX_RETRIES
}
