package com.safescan.scanner.permissions

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class PermissionAuditEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    @Suppress("DEPRECATION")
    fun audit(packageName: String, appName: String): AppPermissionAudit {
        require(packageName.isNotBlank()) { "packageName must not be blank" }
        val manager = context.packageManager
        val packageInfo: PackageInfo = if (Build.VERSION.SDK_INT >= 33) {
            manager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
            )
        } else {
            manager.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
        }

        val requested = packageInfo.requestedPermissions?.toList() ?: emptyList()
        // Android API stubs can expose the flags array with differing numeric wrappers.
        // Convert each value explicitly before applying PackageInfo's bit mask.
        val flags = packageInfo.requestedPermissionsFlags
            ?.map { it.toString().toIntOrNull() ?: 0 }
            ?: emptyList()
        val findings = requested.mapIndexedNotNull { index, permission ->
            PermissionRiskClassifier.classify(permission)?.let { finding ->
                finding.copy(
                    granted = ((flags.getOrNull(index) ?: 0) and
                        PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
                )
            }
        }

        return AppPermissionAudit(
            packageName = packageName,
            appName = appName,
            findings = findings,
            requestedPermissionCount = requested.size,
            // Count only flags corresponding to permissions in requestedPermissions.
            grantedPermissionCount = requested.indices.count { index ->
                ((flags.getOrNull(index) ?: 0) and
                    PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
            }
        )
    }
}
