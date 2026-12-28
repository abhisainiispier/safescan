package com.safescan.scanner.detection

/**
 * Public endpoints for the signed SafeScan definitions published by the
 * repository's signature-feed workflow. The private signing key stays in
 * GitHub Actions secrets and is never shipped in the app.
 */
object SignatureUpdateConfig {
    const val SOURCE_ID = "trusted-signature-feed"
    const val FEED_URL = "https://abhisainiispier.github.io/safescan/signatures.tsv"
    const val SIGNATURE_URL = "https://abhisainiispier.github.io/safescan/signatures.sig.b64"
    const val RSA_PUBLIC_KEY_X509_BASE64 = "MIIBojANBgkqhkiG9w0BAQEFAAOCAY8AMIIBigKCAYEA3nDO5aRuQHeUsyagNyq8P9Dx//WPr80kZfhsc8bkbTStF/fcSus+ohX2Pf+aLArnzVBHhvtt63fyCWOM6L2ul0R7CW9/gg66Bo9abjZgc92xj+Sxb9ZPVsK3+UTnu6izVfzQqU/f2nxbzqLx78KgqDuNjWOoc/rO2WqeR11erDNNWGwZOJ15JkdDuz2zv1tutA9TUjSO8wHIPqPvy+elDMtb6TSgB1npORJQ11q1Y3QwMJoFJ3rfmfopiPzx58ynifz5Rl4BfLMGiGreQW8YNknumvcuRKmLYan/NNoCcPpAM6/lbLPIYO/3lWzTRrsYnYnmRg3KxquwIc9eTpMLoodm3kR0B/wYLMGl/qpAG10cvn+uvKj1D7ft24cIWVe5t/PiTUUpqD9aPucGmtDP67QncWeNS0U0M9UU21Bd0iivD2ZBrezbEuZBtNZnaQVOGCzhDyq8Of3R1dSr9tbLxPhz5Sb61b4fUMBb3U/LLbIBeYNhye02dEpkjtFgjOGzAgMBAAE="
    const val MAX_FEED_BYTES = 32 * 1024 * 1024
    const val MAX_SIGNATURE_BYTES = 16 * 1024
}
