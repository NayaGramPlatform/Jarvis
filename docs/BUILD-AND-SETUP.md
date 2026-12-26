# Android Build and Setup

The supplied source snapshot uses:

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
3. Remove any machine-specific `local.properties`; Android Studio can recreate it locally.
4. Ensure `gradle.properties` contains no hard-coded SDK or AAPT2 paths from another device.
5. Run:

```bash
./gradlew --no-daemon :app:assembleDebug
```

The debug APK is normally written to `app/build/outputs/apk/debug/`.

## Offline wake-word model

The supplied bundle includes a Vosk US-English model under `app/src/main/assets/model-en-us/`. It is large and should be handled separately from normal source commits if repository size limits are a concern. The app's wake-word feature needs this model at runtime. A build without it may compile, but offline wake-word detection will not be functional.

Only redistribute the model after checking its upstream license and attribution requirements. Do not replace it with an unverified download.

## CI

The repository includes a GitHub Actions debug-build workflow. It can run after the Android source tree is uploaded to the repository. The workflow produces a temporary APK artifact; it does not sign a Play Store release.
