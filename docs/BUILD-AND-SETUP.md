# Android Build and Setup

## Project layout

The Android project lives at the repository root and uses a standard Gradle multi-module layout:

- `settings.gradle.kts` — declares the `:app` module.
- `build.gradle.kts` — pins Android Gradle Plugin and Kotlin plugin versions.
- `app/build.gradle.kts` — Android application configuration and dependencies.
- `app/src/main/AndroidManifest.xml` — application components and permissions.
- `app/src/main/java/com/jarvis/assistant/` — Kotlin source.
- `app/src/main/res/` — Android resources.
- `app/src/main/assets/model-en-us/` — Vosk US-English model.
- `gradle/wrapper/` — Gradle wrapper files.

## Toolchain

- Android Gradle Plugin: 8.7.2
- Kotlin: 2.0.20
- Gradle wrapper: 8.9
- JDK: 17
- compileSdk: 35
- minSdk: 26
- targetSdk: 34
- Application ID: `com.jarvis.assistant`

## Local build

1. Install Android Studio with Android SDK Platform 35 and JDK 17.
2. Open the repository root (the folder containing `settings.gradle.kts`).
3. Let Android Studio create a local `local.properties`; never commit that machine-specific file.
4. Confirm there are no local SDK paths or credentials in Gradle properties.
5. Run:

```bash
./gradlew --no-daemon :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

The `Android Debug Build` workflow runs on pushes to `main`, pull requests targeting `main`, and manual dispatch. It validates the expected project layout, builds `:app:assembleDebug`, and uploads the debug APK plus its SHA-256 checksum as a 14-day artifact.

The workflow does not sign a Play Store release. No successful CI build has yet been confirmed for the restored layout.

## Offline wake-word model

The Vosk US-English model is bundled under `app/src/main/assets/model-en-us/`. The wake-word feature depends on these assets. Do not remove or replace them without validating runtime behavior.

The model files are third-party assets attributed in the included model README to Alpha Cephei Inc. Confirm the upstream model licence and redistribution requirements before distributing the app or model binaries.

## Recovery archive

The three `Jarvis-source-clean.zip.part-*` files remain temporarily as a recovery backup. They are not used by the normal build workflow. Remove them only after a clean build and a separate verified backup exist.
