# Module 13 – Signed malware signature updates

## Delivered
- Added detached RSA/SHA-256 verification over the exact feed bytes.
- Added HTTPS-only downloads with redirect following disabled, connect/read timeouts, and hard response-size limits.
- Added strict parsing before any database change and transactional replacement of the configured feed source.
- Added a 24-hour unique WorkManager schedule requiring network connectivity.
- Added a unit test for valid signature verification and tampered-feed rejection.

## Release configuration required
The updater is intentionally fail-closed until these constants are configured in `SignatureUpdateConfig.kt`:
- HTTPS URL for the TSV feed.
- HTTPS URL for the detached Base64 signature.
- RSA public key in X.509 SubjectPublicKeyInfo DER, Base64 encoded.

The public key must be obtained and independently verified from the feed publisher through a trusted channel. Do not embed a key copied from the same download host. The publisher must sign the exact UTF-8 bytes of the TSV feed using RSA/SHA-256. The feed format remains the parser's four-column TSV format.

## Rollback and feed trust
The updater rejects updates whose local clock timestamp is not newer than the newest signature timestamp in the database. This is a basic local rollback guard, not a signed feed-version protocol; a production feed should include a signed monotonically increasing version and expiry metadata. Keep the prior source data intact on all verification or parsing failures.

## Scheduling
Call `SignatureUpdateScheduler.schedule(applicationContext)` after WorkManager/Hilt initialization. It is not enabled automatically in this commit because publisher endpoints and a trusted public key have not yet been supplied.

## Validation
The module is committed. Gradle tests and Android device validation have not been run.
