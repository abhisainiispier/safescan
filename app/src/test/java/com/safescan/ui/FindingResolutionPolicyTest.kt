package com.safescan.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FindingResolutionPolicyTest {
    @Test fun uninstallRequestAloneDoesNotResolveFinding() {
        assertFalse(FindingResolutionPolicy.shouldResolveAppUninstall(false, 42L))
    }
    @Test fun confirmedPackageAbsenceResolvesFinding() {
        assertTrue(FindingResolutionPolicy.shouldResolveAppUninstall(true, 42L))
    }
    @Test fun missingFindingIdCannotBeResolved() {
        assertFalse(FindingResolutionPolicy.shouldResolveAppUninstall(true, -1L))
    }
    @Test fun acceptedDeleteWithoutProviderConfirmationDoesNotResolveFinding() {
        assertFalse(FindingResolutionPolicy.shouldResolveFileDeletion(true, false))
    }
    @Test fun onlyConfirmedDeletionResolvesFinding() {
        assertTrue(FindingResolutionPolicy.shouldResolveFileDeletion(true, true))
    }
}
