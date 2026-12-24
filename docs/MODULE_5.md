# Module 5 – Quick Scan and File Scan

## Included
- Installed application enumeration through PackageManager.
- Base APK and split APK SHA-256 hashing.
- User-selected file URI hashing through ContentResolver (single documents; callers can supply multiple selected documents).
- Hash verdict lookup through the local signature database.
- Scan session and confirmed threat finding persistence.
- Flow progress events for start, each item, and completion.
- Failed or inaccessible inputs are recorded as NOT_SCANNED, never as clean.

## Android package visibility
Android 11+ filters package visibility. To enumerate all installed apps, the app manifest must declare QUERY_ALL_PACKAGES and the app's primary purpose and Play Console declaration must qualify under Google Play policy. This module does not silently add that broad permission; app integration must make the policy decision and complete the required declaration before relying on full-device enumeration. Without it, PackageManager results can be incomplete.

## File access
The file scan API accepts URIs selected by the user through Android's Storage Access Framework. It does not request broad storage access. The caller is responsible for launching the picker and retaining URI permission when needed. This module scans a list of individual documents; recursive folder traversal and background scheduling are separate follow-up work.

## Safety semantics
- MALICIOUS means a SHA-256 matched a locally installed signature.
- NO_KNOWN_MATCH means only that the local signature database had no matching entry.
- NOT_SCANNED means the input could not be completely analysed.
- The scanner does not uninstall apps or delete files. Destructive actions require a separate explicit user confirmation and implementation.

## Validation
Unit tests are included for stable scan-kind and risk-state semantics. Gradle build and tests have not been executed in this environment.
