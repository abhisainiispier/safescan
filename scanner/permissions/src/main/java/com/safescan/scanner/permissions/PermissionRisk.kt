package com.safescan.scanner.permissions

enum class PermissionRisk { HIGH, MEDIUM, LOW }

data class PermissionFinding(
    val permission: String,
    val risk: PermissionRisk,
    val title: String,
    val explanation: String,
    val granted: Boolean
)

data class AppPermissionAudit(
    val packageName: String,
    val appName: String,
    val findings: List<PermissionFinding>,
    val requestedPermissionCount: Int,
    val grantedPermissionCount: Int
) {
    val highRiskCount: Int get() = findings.count { it.risk == PermissionRisk.HIGH }
    val mediumRiskCount: Int get() = findings.count { it.risk == PermissionRisk.MEDIUM }
}
