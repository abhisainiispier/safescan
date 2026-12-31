package com.safescan.scanner.scan

import org.junit.Assert.assertEquals
import org.junit.Test

class PackageUpdateSelectionPolicyTest {
    @Test fun selectsOnlyNewAndUpdatedPackages() {
        val current = mapOf("new.app" to 100L, "updated.app" to 300L, "same.app" to 200L)
        val previous = mapOf("same.app" to 200L, "updated.app" to 250L, "removed.app" to 50L)
        assertEquals(setOf("new.app", "updated.app"), PackageUpdateSelectionPolicy.changedPackages(current, previous))
    }
    @Test fun noChangeProducesNoScanCandidates() {
        val current = mapOf("one.app" to 100L, "two.app" to 200L)
        assertEquals(emptySet<String>(), PackageUpdateSelectionPolicy.changedPackages(current, current))
    }
    @Test fun firstRunTreatsVisibleAppsAsNew() {
        val current = mapOf("one.app" to 100L, "two.app" to 200L)
        assertEquals(current.keys, PackageUpdateSelectionPolicy.changedPackages(current, emptyMap()))
    }
}
