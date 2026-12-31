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

        // Coalesce bursts of PACKAGE_ADDED/PACKAGE_REPLACED broadcasts for the same
        // package. APPEND_OR_REPLACE would queue another full APK hash pass behind an
        // active scan; KEEP lets the in-flight request finish without duplicate work.
        WorkManager.getInstance(context).enqueueUniqueWork(
            "installed-app-scan:$packageName",
            ExistingWorkPolicy.KEEP,
            request
        )
    }
}
