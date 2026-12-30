package com.safescan.scanner.hash

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkHashingTest {
    @Test
    fun hashesReadableApksWhenAnotherSplitIsMissing() = runBlocking {
        val readable = File.createTempFile("safescan-readable", ".apk")
        readable.writeText("test apk content")
        val missing = File(readable.parentFile, "missing-split-${System.nanoTime()}.apk")

        try {
            val report = ApkHashing(Sha256Hasher()).hashApkSet(
                packageName = "com.example.test",
                apkPaths = listOf(readable.absolutePath, missing.absolutePath)
            )

            assertEquals(1, report.files.size)
            assertEquals(1, report.failures.size)
            assertFalse(report.allFilesHashed)
            assertTrue(report.files.single().sha256.matches(Regex("[a-f0-9]{64}")))
            assertEquals(missing, report.failures.single().file)
        } finally {
            readable.delete()
        }
    }

    @Test
    fun duplicatePathsAreHashedOnlyOnce() = runBlocking {
        val readable = File.createTempFile("safescan-duplicate", ".apk")
        readable.writeText("test apk content")

        try {
            val report = ApkHashing(Sha256Hasher()).hashApkSet(
                packageName = "com.example.test",
                apkPaths = listOf(readable.absolutePath, readable.absolutePath)
            )

            assertEquals(1, report.files.size)
            assertTrue(report.failures.isEmpty())
            assertTrue(report.allFilesHashed)
        } finally {
            readable.delete()
        }
    }

    @Test
    fun reportsIncompleteWhenEveryApkIsUnreadable() = runBlocking {
        val missingBase = File.createTempFile("safescan-missing-base", ".apk")
        missingBase.delete()
        val missingSplit = File(missingBase.parentFile, "missing-split-${System.nanoTime()}.apk")

        val report = ApkHashing(Sha256Hasher()).hashApkSet(
            packageName = "com.example.unreadable",
            apkPaths = listOf(missingBase.absolutePath, missingSplit.absolutePath)
        )

        assertEquals("com.example.unreadable", report.packageName)
        assertTrue(report.files.isEmpty())
        assertEquals(2, report.failures.size)
        assertFalse(report.allFilesHashed)
    }
}
