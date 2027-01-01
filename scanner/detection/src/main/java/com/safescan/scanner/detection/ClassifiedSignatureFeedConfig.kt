package com.safescan.scanner.detection

object ClassifiedSignatureFeedConfig {
    const val MALICIOUS_SOURCE = "research-labelled-malicious"
    const val BENIGN_SOURCE = "research-labelled-benign"
    const val MALICIOUS_URL = "https://github.com/abhisainiispier/safescan-malware-db/releases/download/research-latest/research-malicious-signatures.tsv"
    const val MALICIOUS_SIGNATURE_URL = "https://github.com/abhisainiispier/safescan-malware-db/releases/download/research-latest/research-malicious-signatures.sig.b64"
    const val BENIGN_URL = "https://github.com/abhisainiispier/safescan-malware-db/releases/download/research-latest/research-benign-signatures.tsv"
    const val BENIGN_SIGNATURE_URL = "https://github.com/abhisainiispier/safescan-malware-db/releases/download/research-latest/research-benign-signatures.sig.b64"
    const val MAX_FEED_BYTES = 32 * 1024 * 1024
    const val MAX_SIGNATURE_BYTES = 16 * 1024
    const val MAX_AGE_MILLIS = 14L * 24 * 60 * 60 * 1000
}
