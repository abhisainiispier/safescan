# SafeScan

SafeScan is a local-first Android security scanner built with Kotlin and Jetpack Compose. It checks APK and user-selected file SHA-256 hashes against a locally stored, trusted signature database and provides a review of sensitive permissions requested by visible apps.

> **Important:** SafeScan is under active development. A scan with no known signature match does not prove that an app or file is safe. The current app does not provide real-time filesystem protection or a complete device-wide malware scan.

## Current capabilities

- **Quick scan:** hashes base and split APK files for launchable apps visible to the app under Android package-visibility rules.
- **File scan:** scans individual files or documents in a folder selected through Android's Storage Access Framework (SAF).
- **SHA-256 detection:** compares hashes locally against imported malware signatures. Confirmed signature matches are reported separately from items that could not be scanned.
- **Permission audit:** reviews sensitive permissions requested by visible apps. Permission flags are review indicators, not proof of malicious behaviour.
- **Scan history:** stores scan sessions and findings locally, including incomplete and cancelled scans.
- **Threat response:** offers a system uninstall confirmation for app findings and a document-provider delete request for file findings. These actions depend on Android and the selected document provider.
- **App change checks:** queues a best-effort scan when Android reports a new or updated package that SafeScan can inspect.
- **Signed signature updates:** includes HTTPS feed download, detached RSA signature verification, metadata expiry and anti-replay checks. A trusted feed URL, signature URL and public key must be configured before updates can run.

## Android and privacy

- Native Android application using Kotlin, Jetpack Compose and Material 3.
- Minimum Android SDK: 29.
- Target Android SDK: 37.
- Scanning and signature matching are designed to run locally.
- File access is limited to documents and folders explicitly selected by the user; SafeScan does not request broad storage access.
- Package visibility is intentionally limited. Android may hide non-launchable, preinstalled or otherwise non-visible apps, so the quick scan and permission audit cannot claim complete installed-app coverage.
- Newly installed or updated app checks are best-effort and are not continuous protection.

## Project structure

| Module | Responsibility |
| --- | --- |
| `:app` | Android entry point, dashboard, history and settings UI |
| `:core:database` | Room database, entities and DAOs |
| `:scanner:hash` | Streaming SHA-256 hashing and APK split handling |
| `:scanner:detection` | Signature lookup, feed parsing and signed updates |
| `:scanner:scan` | App/file scan coordination, SAF traversal and threat actions |
| `:scanner:permissions` | Sensitive permission classification and audit |

The app uses Hilt for dependency injection and WorkManager for scheduled signature updates and package-change scan work.

## Build and test

The repository's **Android CI** GitHub Actions workflow runs when changes are pushed to `develop` or a pull request targets `develop`. Changes to `README.md` also trigger the APK build and validation jobs. The workflow runs the unit tests, assembles the debug APK and minified release APK, checks the release APK against the 15 MiB size target, and uploads the APKs as downloadable workflow artifacts.

With Android SDK and JDK 17 installed, run:

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The debug APK is generated at:

```text
app/build/outputs/apk/debug/
```

To download an APK built from the latest `develop` commit:

1. Open **Actions → Android CI** in the GitHub repository.
2. Open the newest successful run for the `develop` branch.
3. Download `safescan-release-apk` for the minified release build, or `safescan-debug-apk` for the debug build, from the **Artifacts** section.
4. Extract the downloaded artifact ZIP to get the `.apk` file.

APK artifacts are retained by GitHub Actions for 14 days.

## Signature feed configuration

Signature updates remain disabled until a trusted feed is configured. Do not point the app at an unverified hash list or embed a private signing key in the Android application.

The feed is expected to use the parser's tab-separated format:

```text
sha256<TAB>threat-name<TAB>confidence<TAB>first-seen-epoch-millis
```

The downloaded feed must be accompanied by a valid detached signature and supported metadata. Configure the feed endpoint, signature endpoint and trusted RSA public key through the project's signature update configuration before enabling updates. Keep the corresponding private signing key outside this repository and outside the client app.

## Malware signature dataset

The signed definitions pipeline currently imports Android APK SHA-256 indicators from MalwareBazaar recent detections. It retrieves metadata only and never downloads malware samples. See [the dataset and feed documentation](docs/MALWARE_DATASET.md) for source details and required GitHub Actions secrets.

## Security limitations

- Hash-based detection only identifies files whose hashes are present in the configured signature database.
- A clean hash result is not a behavioural analysis and is not a safety guarantee.
- The app does not inspect every installed package because Android package visibility restricts enumeration.
- The app does not continuously monitor files or block execution.
- SAF providers control access and whether a selected document can be deleted.
- An uninstall request opens Android's system flow; it does not itself prove that uninstall completed.
- Permission audit results must be interpreted in app context.

## Development status

SafeScan is actively being developed. Malware dataset selection and production signature-feed integration are separate work and should not be treated as complete until a source, licence, provenance, signing and update process have been reviewed.
