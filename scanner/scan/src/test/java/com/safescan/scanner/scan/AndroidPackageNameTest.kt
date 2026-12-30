package com.safescan.scanner.scan

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidPackageNameTest {
    @Test
    fun acceptsValidApplicationIds() {
        assertTrue(AndroidPackageName.isValid("com.example.app"))
        assertTrue(AndroidPackageName.isValid("com.example.app_2"))
        assertTrue(AndroidPackageName.isValid("org.safe_scan.client"))
    }

    @Test
    fun rejectsMalformedOrUriLikeValues() {
        listOf(
            "",
            " ",
            "com",
            ".com.example",
            "com..example",
            "com.example.",
            "com.example/app",
            "com.example?delete=true",
            "package:com.example.app",
            "com.example;other",
            "com.2example.app"
        ).forEach { value ->
            assertFalse("Expected invalid package name: $value", AndroidPackageName.isValid(value))
        }
    }

    @Test
    fun rejectsApplicationIdsLongerThanAndroidLimit() {
        val value = "a".repeat(250) + ".app"
        assertFalse(AndroidPackageName.isValid(value))
    }
}
