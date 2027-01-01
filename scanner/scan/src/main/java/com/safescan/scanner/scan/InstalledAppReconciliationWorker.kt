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

/** Periodic fallback: compare lastUpdateTime and scan changed packages in one session. */
@HiltWorker
class InstalledAppReconciliationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val installedAppSource: InstalledAppSource,
    private val scanCoordinator: ScanCoordinator
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        if (!InstalledAppReconciliationRetryPolicy.shouldRetry(runAttemptCount)) {
            return Result.failure()
        }
        val apps = try {
            installedAppSource.getInstalledApps()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return Result.retry()
        }
        val current = try {
            apps.mapNotNull { app ->
                installedAppSource.getInstalledAppLastUpdateTime(app.packageName)
                    ?.let { app.packageName to it }
            }.toMap()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return Result.retry()
        }
        val prefs = applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val previous = prefs.all.filterKeys { it.startsWith(PREFIX) }.mapNotNull { (key, value) ->
            (value as? Long)?.let { key.removePrefix(PREFIX) to it }
        }.toMap()
        val changed = PackageUpdateSelectionPolicy.changedPackages(current, previous)
        if (changed.isEmpty()) {
            persist(prefs, current)
            return Result.success(Data.Builder().putInt(KEY_APP_COUNT, 0).build())
        }
        val selected = apps.filter { it.packageName in changed }
        if (selected.isEmpty()) {
            persist(prefs, current)
            return Result.success(Data.Builder().putInt(KEY_APP_COUNT, 0).build())
        }
        val successful = mutableSetOf<String>()
        var scanned = 0
        var detections = 0
        var errors = 0
        return try {
            scanCoordinator.quickScan(selected).collect { progress ->
                when (progress) {
                    is ScanProgress.Started -> setProgress(Data.Builder().putInt(KEY_APP_COUNT, progress.totalItems).putInt(KEY_COMPLETED, 0).build())
                    is ScanProgress.ItemCompleted -> {
                        scanned = progress.completed
                        val packageName = selected.getOrNull(progress.completed - 1)?.packageName
                        if (packageName != null && progress.risk != ScanRisk.NOT_SCANNED) successful += packageName
                        setProgress(Data.Builder().putInt(KEY_APP_COUNT, progress.total).putInt(KEY_COMPLETED, progress.completed).putString(KEY_CURRENT_PACKAGE, packageName).build())
                    }
                    is ScanProgress.Finished -> {
                        scanned = progress.scanned
                        detections = progress.detections
                        errors = progress.errors
                    }
                }
            }
            val next = previous.filterKeys { it in current }.toMutableMap()
            successful.forEach { packageName -> current[packageName]?.let { next[packageName] = it } }
            persist(prefs, next)
            Result.success(Data.Builder().putInt(KEY_APP_COUNT, selected.size).putInt(KEY_SCANNED, scanned).putInt(KEY_DETECTIONS, detections).putInt(KEY_ERRORS, errors).build())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun persist(prefs: android.content.SharedPreferences, values: Map<String, Long>) {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(PREFIX) }.forEach { editor.remove(it) }
        values.forEach { (name, time) -> editor.putLong(PREFIX + name, time) }
        editor.apply()
    }

    companion object {
        const val KEY_APP_COUNT = "reconciled_app_count"
        const val KEY_COMPLETED = "reconciled_completed"
        const val KEY_CURRENT_PACKAGE = "reconciled_current_package"
        const val KEY_SCANNED = "reconciled_scanned"
        const val KEY_DETECTIONS = "reconciled_detections"
        const val KEY_ERRORS = "reconciled_errors"
        const val UNIQUE_WORK_NAME = "safescan-installed-app-reconciliation"
        const val TAG = "installed-app-reconciliation"
        private const val PREFERENCES = "safescan_package_reconciliation"
        private const val PREFIX = "last_update:"
    }
}

internal object InstalledAppReconciliationRetryPolicy {
    private const val MAX_RETRIES = 5

    fun shouldRetry(runAttemptCount: Int): Boolean =
        runAttemptCount in 0..MAX_RETRIES
}

internal object PackageUpdateSelectionPolicy {
    fun changedPackages(current: Map<String, Long>, previous: Map<String, Long>): Set<String> =
        current.filter { (packageName, updateTime) -> previous[packageName] != updateTime }.keys
}
