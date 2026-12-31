package com.safescan.scanner.detection

/** Prevents a higher-numbered feed from rolling the signed generation clock backwards. */
internal object SignatureReleasePolicy {
    fun evaluate(
        candidateVersion: Long,
        candidateGeneratedAt: Long,
        installedVersion: Long,
        installedGeneratedAt: Long,
        installedSourceValid: Boolean = true
    ): SignatureReleaseDecision = when {
        candidateVersion < installedVersion -> SignatureReleaseDecision.UP_TO_DATE
        candidateVersion == installedVersion && installedSourceValid -> SignatureReleaseDecision.UP_TO_DATE
        candidateGeneratedAt < installedGeneratedAt -> SignatureReleaseDecision.REJECT_GENERATION_ROLLBACK
        else -> SignatureReleaseDecision.ACCEPT
    }
}

internal enum class SignatureReleaseDecision {
    UP_TO_DATE,
    REJECT_GENERATION_ROLLBACK,
    ACCEPT
}
