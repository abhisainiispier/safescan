package com.safescan.scanner.scan

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object InstalledAppReconciliationScheduler {
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<InstalledAppReconciliationWorker>(
            12, TimeUnit.HOURS
        ).addTag(InstalledAppReconciliationWorker.TAG).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            InstalledAppReconciliationWorker.UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
