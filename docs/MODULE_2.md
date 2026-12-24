# SafeScan — Module 2: Core Database

## Included

- Separate Android library module: `:core:database`.
- Room 2.8.5 with KSP code generation.
- Hilt singleton database provider and DAO bindings.
- Scan session and scan finding entities.
- Malware signature entity indexed by threat name.
- File fingerprint cache keyed by persisted document URI.
- Flow-based observation and suspend DAO operations.
- SHA-256 text-format validation helper.
- JVM unit tests and Android in-memory Room integration tests.
- Room schema export configured under `core/database/schemas`.

## Data model

- `scan_sessions`: scan type, timestamps, status and aggregate counters.
- `scan_findings`: item identity, package or document URI, digest, risk and explanation. Findings are deleted automatically when their parent scan is deleted.
- `malware_signatures`: SHA-256, threat label, source and update metadata.
- `file_fingerprints`: URI, size, modification time, digest and last known scan result.

Risk, status and item type values are stored as strings so the database module does not depend on scanner or domain enums. The domain layer will define the canonical values in a later module.

## Privacy and correctness

No file contents or APK contents are stored in Room. A document URI is useful only while the app retains the corresponding Storage Access Framework permission. A cached fingerprint must be revalidated against current file metadata before it is used to skip hashing.

No destructive migration fallback is configured. Future schema changes must include explicit migrations and migration tests.

## Tests

- JVM: `./gradlew :core:database:testDebugUnitTest`
- Device/emulator: `./gradlew :core:database:connectedDebugAndroidTest`

The Android integration tests use an in-memory database and do not write scan data to a real device database.

## Validation status

Source files and build configuration are committed. Gradle compilation and test execution still require an Android SDK/JDK build environment and have not been run by the GitHub file-writing integration.
