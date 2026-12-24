package com.safescan.scanner.scan

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class InstalledAppSource @Inject constructor(
    @ApplicationContext private val context: Context
) {
    @Suppress("DEPRECATION")
    fun getInstalledApps(): List<InstalledApk> {
        val manager = context.packageManager
        val applications = if (android.os.Build.VERSION.SDK_INT >= 33) {
            manager.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
        } else {
            manager.getInstalledApplications(0)
        }
        return applications
            .filterNot { it.packageName == context.packageName }
            .map { info ->
                val paths = buildList {
                    info.sourceDir?.takeIf(String::isNotBlank)?.let(::add)
                    info.splitSourceDirs?.filter(String::isNotBlank)?.let(::addAll)
                }.distinct()
                InstalledApk(
                    packageName = info.packageName,
                    displayName = runCatching {
                        manager.getApplicationLabel(info).toString()
                    }.getOrDefault(info.packageName),
                    apkPaths = paths
                )
            }
    }
}
