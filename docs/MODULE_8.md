# Module 8 – Permission Audit

## Included
- Reads each app's declared requested permissions through PackageManager.
- Reports selected privacy- and security-sensitive permissions.
- Shows whether each reported permission is currently granted according to PackageManager's requested-permission flags.
- Classifies selected permissions into HIGH and MEDIUM review levels with plain-language explanations.
- Reports total requested and granted permission counts.

## Interpretation
- Risk labels are heuristic review indicators, not a malware verdict.
- A permission declaration alone does not prove that an app used the permission.
- A granted permission does not prove that data was collected or transmitted.
- Permissions not in the curated review list are not displayed as suspicious. This does not mean they are universally harmless.
- Android version, target SDK, role, and runtime permission rules affect actual access.

## Privacy and platform limits
- The audit reads package metadata only and does not request the sensitive permissions being audited.
- Package visibility restrictions still apply. An app can only be audited if PackageManager makes its package metadata visible.
- Some special app capabilities are not fully represented by requested runtime permissions and may need separate checks in a later module.

## Validation
Unit tests cover representative high/medium classifications and ensure unlisted permissions are not incorrectly labelled. Android package metadata integration and Gradle execution remain pending.
