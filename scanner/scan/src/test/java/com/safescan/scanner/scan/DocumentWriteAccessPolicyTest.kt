package com.safescan.scanner.scan

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentWriteAccessPolicyTest {
    @Test fun deniesDeleteWithoutWriteGrant() {
        assertFalse(DocumentWriteAccessPolicy.canDelete(false, false))
    }
    @Test fun allowsPersistedWriteGrant() {
        assertTrue(DocumentWriteAccessPolicy.canDelete(true, false))
    }
    @Test fun allowsCurrentSessionWriteGrant() {
        assertTrue(DocumentWriteAccessPolicy.canDelete(false, true))
    }
}
