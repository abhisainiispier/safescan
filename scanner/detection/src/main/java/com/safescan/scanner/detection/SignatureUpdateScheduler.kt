package com.safescan.scanner.detection

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object SignatureUpdateScheduler {
    private const val UNIQUE_WORK_NAME = "safescan-signature-update"

    fun updateNow(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SignatureUpdateWorker>()
            .setConstraints(constraints)
            .build()
        val manager = WorkManager.getInstance(context)
        manager.enqueueUniqueWork(
            "safescan-signature-update-now",
            ExistingWorkPolicy.KEEP,
            request
        )
        val classifiedRequest = OneTimeWorkRequestBuilder<ClassifiedSignatureUpdateWorker>()
            .setConstraints(constraints)
            .build()
        manager.enqueueUniqueWork(
            "safescan-classified-signature-update-now",
            ExistingWorkPolicy.KEEP,
            classifiedRequest
        )
    }

    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<SignatureUpdateWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        val manager = WorkManager.getInstance(context)
        manager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
        val classifiedRequest = PeriodicWorkRequestBuilder<ClassifiedSignatureUpdateWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        manager.enqueueUniquePeriodicWork(
            "safescan-classified-signature-update",
            ExistingPeriodicWorkPolicy.KEEP,
            classifiedRequest
        )
    }
}
