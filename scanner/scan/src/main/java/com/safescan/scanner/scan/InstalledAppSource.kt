package com.safescan.scanner.scan

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class InstalledAppSource @Inject constructor(
    @ApplicationContext private val context: Context
) {
    @Suppress("DEPRECATION")
    fun getInstalledApps(): List<InstalledApk> {
        val manager = context.packageManager
        val applications = if (Build.VERSION.SDK_INT >= 33) {
            manager.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
        } else {
            manager.getInstalledApplications(0)
        }
        return applications
            .filterNot { it.packageName == context.packageName }
            .map(::toInstalledApk)
    }

    /**
     * Resolves one known package directly. This is used for package-change
     * broadcasts, where enumerating the visible-app list can omit the package
     * that triggered the broadcast because of Android package-visibility rules.
     */
    @Suppress("DEPRECATION")
    fun getInstalledApp(packageName: String): InstalledApk? {
        require(packageName.isNotBlank()) { "packageName must not be blank" }
        if (packageName == context.packageName) return null
        val manager = context.packageManager
        val info = try {
            if (Build.VERSION.SDK_INT >= 33) {
                manager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(0)
                )
            } else {
                manager.getApplicationInfo(packageName, 0)
            }
        } catch (_: PackageManager.NameNotFoundException) {
            return null
        }
        return toInstalledApk(info)
    }

    @Suppress("DEPRECATION")
    fun getInstalledAppLastUpdateTime(packageName: String): Long? {
        if (packageName.isBlank() || packageName == context.packageName) return null
        val manager = context.packageManager
        return try {
            val info = if (Build.VERSION.SDK_INT >= 33) {
                manager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                manager.getPackageInfo(packageName, 0)
            }
            info.lastUpdateTime
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    private fun toInstalledApk(info: ApplicationInfo): InstalledApk {
        val paths = buildList {
            info.sourceDir?.takeIf(String::isNotBlank)?.let(::add)
            info.splitSourceDirs?.filter(String::isNotBlank)?.let(::addAll)
        }.distinct()
        val label = runCatching {
            context.packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(info.packageName)
        return InstalledApk(
            packageName = info.packageName,
            displayName = label,
            apkPaths = paths
        )
    }
}
