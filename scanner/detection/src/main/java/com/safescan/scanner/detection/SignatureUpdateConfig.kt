package com.safescan.scanner.detection

/**
 * Release configuration. Replace these placeholders with the publisher's HTTPS
 * endpoints and an independently verified RSA X.509 public key before enabling updates.
 */
object SignatureUpdateConfig {
    const val SOURCE_ID = "trusted-signature-feed"
    const val FEED_URL = ""
    const val SIGNATURE_URL = ""
    const val RSA_PUBLIC_KEY_X509_BASE64 = ""
    const val MAX_FEED_BYTES = 8 * 1024 * 1024
    const val MAX_SIGNATURE_BYTES = 16 * 1024
}
