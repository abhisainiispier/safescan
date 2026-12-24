# Module 10 – Dashboard scan integration

## Delivered
- Connected the Home screen's Quick Scan action to the installed-app source and scan coordinator.
- Added a Storage Access Framework folder picker. The user selects a folder; SafeScan enumerates regular files beneath it and scans the resulting document URIs.
- Added live scan progress, latest item, confirmed detection count, and not-fully-scanned count to the dashboard.
- Connected the permission audit action and displayed high/medium heuristic flags for apps visible to the package manager.
- Kept the History tab reactive through the scan history repository.

## Android privacy and platform limits
- File access is limited to the folder explicitly selected by the user. No broad storage permission is added.
- Installed-app enumeration and permission auditing are limited by Android package visibility. This build does not request QUERY_ALL_PACKAGES, so it may not see every installed app. A Play-distributed app must justify and obtain approval for that permission if full app inventory is essential.
- The scan checks APK SHA-256 values against the locally installed signature database. No known match is not proof that an app or file is safe.
- Permission risk labels are heuristics for user review, not malware verdicts.
- File scanning is foreground work and can take time for large folders; the walker currently caps traversal at 20,000 documents and depth 32.

## Validation status
The changes have been committed, but a Gradle build, unit tests, and on-device validation have not yet been run. Verify the Android 17 SDK/toolchain and dependency versions before release.
