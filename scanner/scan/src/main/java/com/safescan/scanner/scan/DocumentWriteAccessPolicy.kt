package com.safescan.scanner.scan

/** Keeps provider permission checks explicit and unit-testable. */
internal object DocumentWriteAccessPolicy {
    fun canDelete(hasPersistedWriteGrant: Boolean, hasTransientWriteGrant: Boolean): Boolean =
        hasPersistedWriteGrant || hasTransientWriteGrant
}
