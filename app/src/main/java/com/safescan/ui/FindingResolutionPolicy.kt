package com.safescan.ui

/** Resolution is recorded only after the underlying item is confirmed absent. */
internal object FindingResolutionPolicy {
    fun shouldResolveAppUninstall(packageConfirmedAbsent: Boolean, findingId: Long): Boolean =
        packageConfirmedAbsent && findingId > 0L

    fun shouldResolveFileDeletion(deleteAccepted: Boolean, providerConfirmedGone: Boolean): Boolean =
        deleteAccepted && providerConfirmedGone
}
