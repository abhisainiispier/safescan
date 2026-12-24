package com.safescan.scanner.scan

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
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

        if (runAttemptCount >= MAX_ATTEMPTS) return Result.failure()

        val app = runCatching {
            installedAppSource.getInstalledApps().firstOrNull { it.packageName == packageName }
        }.getOrElse { return Result.retry() } ?: return Result.success()

        return try {
            scanCoordinator.quickScan(listOf(app)).collect { progress ->
                if (progress is ScanProgress.Finished && progress.errors > 0) {
                    // The scan completed but some APK paths could not be analysed.
                    // The coordinator persists NOT_SCANNED findings for these cases.
                }
            }
            Result.success()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val KEY_PACKAGE_NAME = "package_name"
        const val TAG = "installed-app-scan"
        private const val MAX_ATTEMPTS = 5
    }
}
