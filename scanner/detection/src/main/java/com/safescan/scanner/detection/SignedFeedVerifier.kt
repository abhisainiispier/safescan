package com.safescan.scanner.detection

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** Verifies detached RSA/SHA-256 signatures over the exact UTF-8 feed bytes. */
class SignedFeedVerifier {
    fun verify(feedBytes: ByteArray, signatureBase64: String, publicKeyX509Base64: String): Boolean {
        require(feedBytes.isNotEmpty()) { "Feed is empty." }
        require(publicKeyX509Base64.isNotBlank()) { "Pinned signing public key is not configured." }
        val keyBytes = Base64.getDecoder().decode(publicKeyX509Base64)
        val signatureBytes = Base64.getDecoder().decode(signatureBase64.trim())
        val publicKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(keyBytes))
        return Signature.getInstance("SHA256withRSA").run {
            initVerify(publicKey)
            update(feedBytes)
            verify(signatureBytes)
        }
    }
}
