# SafeScan — Module 3: SHA-256 Hash Engine

## Included

- Separate Android library module: `:scanner:hash`.
- Streaming SHA-256 hashing using a 64 KiB buffer by default.
- File hashing and Storage Access Framework content-URI hashing.
- Coroutine I/O dispatching and cancellation checks between reads.
- Base APK and split APK hashing, with one digest per APK file.
- File fingerprint cache policy using URI, size and modification time.
- Known-vector tests for empty input and `abc`.
- Multi-buffer streaming and cache policy tests.

## Security and correctness notes

- SHA-256 is calculated over the exact bytes read. Files are never loaded entirely into memory.
- APK base and split files are hashed separately. The caller must pass the base APK path plus all split APK paths returned by Android package metadata.
- If any APK path is inaccessible, hashing throws and the caller must report the package as partially scanned or not scanned, not clean.
- A SAF file fingerprint is reused only when the persisted URI, size and modification timestamp match and the cached digest is valid. If the provider does not expose a modification time, the file is rehashed.
- A matching digest is only as trustworthy as the signature feed and does not prove that a non-matching file is safe.

## Tests

- `./gradlew :scanner:hash:testDebugUnitTest`

## Validation status

Files are committed to GitHub. Android Gradle compilation and unit tests have not been executed in this environment.
