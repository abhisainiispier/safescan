package com.safescan.scanner.detection

import com.safescan.core.database.dao.MalwareSignatureDao
import javax.inject.Inject

class SignatureFeedImporter @Inject constructor(
    private val parser: SignatureFeedParser,
    private val signatureDao: MalwareSignatureDao
) {
    suspend fun import(text: String, source: String, updatedAtEpochMillis: Long): Int {
        val signatures = parser.parse(text, source, updatedAtEpochMillis)
        signatureDao.replaceSource(source, signatures)
        return signatures.size
    }
}
