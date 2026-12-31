package com.safescan.scanner.scan

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Receives package add/replace notifications and quickly hands work to
 * WorkManager. The receiver does not hash APKs on the broadcast thread.
 */
class AppPackageChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_PACKAGE_ADDED &&
            action != Intent.ACTION_PACKAGE_REPLACED
        ) return

        // Android can send PACKAGE_ADDED with EXTRA_REPLACING as well as
        // PACKAGE_REPLACED for an update. Handle the replacement only once.
        if (action == Intent.ACTION_PACKAGE_ADDED &&
            intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
        ) return

        val packageName = intent.data?.schemeSpecificPart
            ?.takeIf { it.isNotBlank() } ?: return

        if (packageName == context.packageName) return

        val request = OneTimeWorkRequestBuilder<InstalledAppScanWorker>()
            .setInputData(Data.Builder().putString(InstalledAppScanWorker.KEY_PACKAGE_NAME, packageName).build())
            .setBackoffCriteria(
                androidx.work.BackoffPolicy.EXPONENTIAL,
                30,
                TimeUnit.SECONDS
            )
            .addTag(InstalledAppScanWorker.TAG)
            .build()

        // Keep only the newest request for this package. REPLACE avoids building a
        // backlog of duplicate hash passes and ensures an install/update received while
        // a scan is running is not silently discarded. Cancelling the old worker lets
        // ScanCoordinator persist its session as CANCELLED before the new request runs.
        WorkManager.getInstance(context).enqueueUniqueWork(
            "installed-app-scan:$packageName",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
