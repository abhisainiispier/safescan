package com.safescan

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import com.safescan.scanner.detection.SignatureUpdateConfig
import com.safescan.scanner.detection.SignatureUpdateScheduler
import com.safescan.scanner.scan.InstalledAppReconciliationScheduler
import javax.inject.Inject

@HiltAndroidApp
class SafeScanApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override fun onCreate() {
        super.onCreate()
        InstalledAppReconciliationScheduler.schedule(this)
        if (SignatureUpdateConfig.FEED_URL.isNotBlank() &&
            SignatureUpdateConfig.SIGNATURE_URL.isNotBlank() &&
            SignatureUpdateConfig.RSA_PUBLIC_KEY_X509_BASE64.isNotBlank()
        ) {
            SignatureUpdateScheduler.schedule(this)
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
