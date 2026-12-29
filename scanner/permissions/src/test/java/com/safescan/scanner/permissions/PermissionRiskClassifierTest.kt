package com.safescan.scanner.permissions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PermissionRiskClassifierTest {
    @Test
    fun classifiesSensitivePermissions() {
        assertEquals(
            PermissionRisk.HIGH,
            PermissionRiskClassifier.classify("android.permission.READ_SMS")?.risk
        )
        assertEquals(
            PermissionRisk.MEDIUM,
            PermissionRiskClassifier.classify("android.permission.POST_NOTIFICATIONS")?.risk
        )
    }

    @Test
    fun classifiesAdditionalSensitivePermissions() {
        assertEquals(PermissionRisk.HIGH, PermissionRiskClassifier.classify("android.permission.MANAGE_EXTERNAL_STORAGE")?.risk)
        assertEquals(PermissionRisk.HIGH, PermissionRiskClassifier.classify("android.permission.ACCESS_BACKGROUND_LOCATION")?.risk)
        assertEquals(PermissionRisk.HIGH, PermissionRiskClassifier.classify("android.permission.CALL_PHONE")?.risk)
        assertEquals(PermissionRisk.MEDIUM, PermissionRiskClassifier.classify("android.permission.READ_PHONE_NUMBERS")?.risk)
    }

    @Test
    fun ignoresUnlistedPermissionsRatherThanCallingThemDangerous() {
        assertNull(PermissionRiskClassifier.classify("android.permission.INTERNET"))
    }
}
