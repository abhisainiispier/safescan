package com.safescan.scanner.scan

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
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
        } catch (_: Exception) {
            return Result.retry()
        } ?: return Result.success()

        return try {
            var hadScanErrors = false
            scanCoordinator.quickScan(listOf(app)).collect { progress ->
                if (progress is ScanProgress.Finished && progress.errors > 0) {
                    // The scan history contains the NOT_SCANNED findings; don't report
                    // this background package scan as a clean successful work request.
                    hadScanErrors = true
                }
            }
            if (hadScanErrors) Result.failure() else Result.success()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val KEY_PACKAGE_NAME = "package_name"
        const val TAG = "installed-app-scan"
    }
}

/** Allows the initial execution plus five retries; attempt count zero is the first execution. */
internal object InstalledAppScanRetryPolicy {
    private const val MAX_RETRIES = 5

    fun shouldRetry(runAttemptCount: Int): Boolean =
        runAttemptCount in 0..MAX_RETRIES
}
