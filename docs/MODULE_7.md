# Module 7 – Automatic Installed-App Scan Scheduling

## Included
- A manifest-declared receiver listens for Android package-added and package-replaced events.
- The receiver extracts the package name and schedules work; it does not hash files on the broadcast thread.
- WorkManager executes the scan outside the short-lived broadcast callback.
- Unique work is keyed by package name so a newer install/update event replaces stale queued work for that package.
- The worker reuses the Module 5 installed-app source and scan coordinator.
- WorkManager retries transient execution failures with exponential backoff.

## Android behaviour and limitations
- This is best-effort automatic scanning, not an instantaneous guarantee. Android controls broadcast delivery and WorkManager execution timing.
- The package visibility rules still apply. If SafeScan cannot query the package or access its APK paths, no clean result is produced.
- Full inventory scanning may require QUERY_ALL_PACKAGES and Google Play policy approval. This module does not add that permission.
- A package removed while work is pending is treated as no longer installed and the worker exits without scanning.
- This receiver does not monitor every file written by other apps and does not provide real-time filesystem protection.

## Validation
Source and worker scheduling tests still need device/instrumented validation. Gradle build and tests have not been run in this environment.

## Integration details
- WorkManager is configured with HiltWorkerFactory from SafeScanApplication.
- Its default AndroidX Startup initializer is removed so the Hilt-aware configuration is used.
- The package receiver is declared in the scanner module manifest for PACKAGE_ADDED and PACKAGE_REPLACED with the package data scheme.
- Work is scheduled with exponential backoff and a per-package unique-work name.
