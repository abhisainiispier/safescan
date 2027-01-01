package com.safescan.scanner.detection

/**
 * Public endpoints for the signed SafeScan definitions published by the
 * repository's signature-feed workflow. The private signing key stays in
 * GitHub Actions secrets and is never shipped in the app.
 */
object SignatureUpdateConfig {
    const val SOURCE_ID = "trusted-signature-feed"
    const val MANIFEST_URL = "https://github.com/abhisainiispier/safescan-malware-db/releases/download/runtime-latest/manifest.json"
    const val MANIFEST_SIGNATURE_URL = "https://github.com/abhisainiispier/safescan-malware-db/releases/download/runtime-latest/manifest.sig.b64"
    const val FEED_URL = "https://github.com/abhisainiispier/safescan-malware-db/releases/download/runtime-latest/signatures.tsv"
    const val SIGNATURE_URL = "https://github.com/abhisainiispier/safescan-malware-db/releases/download/runtime-latest/signatures.sig.b64"
    const val RSA_PUBLIC_KEY_X509_BASE64 = "MIICIjANBgkqhkiG9w0BAQEFAAOCAg8AMIICCgKCAgEAiq8OISNll2hV2TFXNdbrinIekaXP4P9L5SBEMHZlch5nb4Ur5SJ3KVOU3AS+2okWL+TiwkMfJORgZJUsL8Ndx+S1WoVoaFXoJC6NffSYYhpU1+whM5cM3q1XitffAwd3/NSHHJGhdLqueBrP5Hxx9ptFYAGrWR+ubUQFcptTp+ZMrhUSIB+dDgwSDEpOLVEzJJhrUrv3vQOyw77cMV1ng9vQU4G7aYHgWjq8ENV18UQ6wghk6GUFe0X27f32DcAFxImFB3eY3r+KzTMEpLfriaaGy+Yo9JquSeNFP0QUzbqpovf/aQhjPLPtmxpW09CH5BWo/1mzuGhQoW4edkd5cfLaPJtOlCaMtOUoMswjFPXGAROJjkzBIm0De1AnTbmyPdDcDvVJNs6FssF+XPF8DF2D4kUJyUpxY4h3FLPs/m1XLvSDsk9pRlzWdhH2vSqa/xszkpkidE+rs/rnwV/e+mQuiNkz0J7QBi037d4cFKugs3qddHZyvU1/1ghIUwM6e+82AWFDoeibCLjEeKm6v+EuhiqZd5xt8syAEL3n+QPK0Qn058XgHtK5sNC4oTjfdO0jjlSJ+8TbJY9+SXbNDqedS4SsYImz8//C2IcXk3SqcSqYLtw+g2+epZR5X57V9w/vPUBp/0CM0ChkuL9Z4gh8WAvchNvgBaqD0srQwAkCAwEAAQ=="
    const val MAX_FEED_BYTES = 32 * 1024 * 1024
    const val MAX_SIGNATURE_BYTES = 16 * 1024
}
