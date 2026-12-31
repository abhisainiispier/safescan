package com.safescan.scanner.scan

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/**
 * Periodic reconciliation fallback for Android versions that restrict manifest
 * delivery of package broadcasts. Package-specific workers perform APK hashing.
 */
@HiltWorker
class InstalledAppReconciliationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val installedAppSource: InstalledAppSource
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val apps = try {
            installedAppSource.getInstalledApps()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return Result.retry()
        }

        val manager = WorkManager.getInstance(applicationContext)
        apps.forEach { app ->
            val request = OneTimeWorkRequestBuilder<InstalledAppScanWorker>()
                .setInputData(Data.Builder()
                    .putString(InstalledAppScanWorker.KEY_PACKAGE_NAME, app.packageName)
                    .build())
                .setBackoffCriteria(
                    androidx.work.BackoffPolicy.EXPONENTIAL,
                    30,
                    TimeUnit.SECONDS
                )
                .addTag(InstalledAppScanWorker.TAG)
                .build()
            manager.enqueueUniqueWork(
                "installed-app-scan:${app.packageName}",
                ExistingWorkPolicy.KEEP,
                request
            )
        }
        return Result.success(
            Data.Builder().putInt(KEY_APP_COUNT, apps.size).build()
        )
    }

    companion object {
        const val KEY_APP_COUNT = "reconciled_app_count"
        const val UNIQUE_WORK_NAME = "safescan-installed-app-reconciliation"
    }
}
