package com.safescan.scanner.detection

import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignedFeedVerifierTest {
    @Test
    fun verifiesAuthenticFeedAndRejectsTampering() {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val feed = "sample\tThreat\thigh\t0".toByteArray()
        val signer = Signature.getInstance("SHA256withRSA").apply {
            initSign(pair.private)
            update(feed)
        }
        val signature = Base64.getEncoder().encodeToString(signer.sign())
        val publicKey = Base64.getEncoder().encodeToString(pair.public.encoded)
        val verifier = SignedFeedVerifier()

        assertTrue(verifier.verify(feed, signature, publicKey))
        assertFalse(verifier.verify("tampered".toByteArray(), signature, publicKey))
    }
}
