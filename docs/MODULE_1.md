# SafeScan — Module 1: Project Foundation

## Included

- Android application module with Kotlin and Jetpack Compose.
- Material 3 theme with system dark mode and Android dynamic colors.
- Hilt application and Activity entry points.
- Home, History and Settings bottom navigation shell.
- API configuration: minSdk 29, compileSdk 37, targetSdk 37.
- Release R8 minification and resource shrinking.
- Initial unit tests for navigation destinations.

## Current UI behavior

The Scan button intentionally displays an explanatory message. The scanner is not implemented in Module 1, so the app does not claim that the device is protected or clean.

## Build requirements

- Android Studio version supporting API 37.
- JDK 17.
- Android SDK Platform 37 and corresponding build tools.
- Android Gradle Plugin 9.5.0 and Gradle 9.6.0.
- AGP 9.5 built-in Kotlin baseline (KGP 2.2.10); the Compose compiler plugin and KSP are aligned to that baseline.
- Compose BOM 2026.12.00.

Open the repository root in Android Studio and allow Gradle sync. If a Gradle wrapper has not yet been generated locally, run `gradle wrapper --gradle-version 9.6.0` with Gradle 9.6.0 installed, then use `./gradlew :app:testDebugUnitTest :app:assembleDebug`.

## Validation status

Files have been committed to GitHub. A Gradle build and unit-test run have not yet been executed in an Android SDK environment; do not treat this module as build-verified until those commands pass.

## Next module

Module 2 will add the core utilities and Room persistence layer. No scanning permissions or broad storage access are requested by this foundation module.
