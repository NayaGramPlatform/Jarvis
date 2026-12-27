# Jarvis — NayaGramPlatform

Native Android voice assistant built with Kotlin and Jetpack Compose.

## Android project

The repository uses the standard Gradle multi-module layout:

- `app/` — Android application module.
- `app/src/main/java/com/jarvis/assistant/` — Kotlin source.
- `app/src/main/res/` — Android resources.
- `app/src/main/assets/model-en-us/` — bundled Vosk US-English model.
- `gradle/wrapper/` — pinned Gradle wrapper.

**Application ID:** `com.jarvis.assistant`

**Toolchain:** JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.2, Kotlin 2.0.20, compileSdk 35, minSdk 26, targetSdk 34.

## Build a debug APK

Open the repository root in Android Studio, or run:

```bash
./gradlew --no-daemon :app:assembleDebug
```

The APK is generated at:

`app/build/outputs/apk/debug/app-debug.apk`

GitHub Actions runs the same build for pushes to `main`, pull requests, and manual dispatch. The APK is uploaded as a temporary workflow artifact; it is not a Play Store-signed release.

## Voice and network behavior

Jarvis includes Gemini Live connectivity and an on-device Vosk wake-word model. Live voice requests send audio to Google's Generative Language service. Review the privacy and permission documentation before enabling network voice, microphone, contacts, calling, or optional Accessibility features.

## Security status

This repository is under active development. Device-changing and externally consequential actions must be gated by a trusted, visible in-app confirmation—not by a model-supplied Boolean or prompt instruction. The legacy tool-dispatch consent path still requires remediation and verification before distributing the app.

## Source archive backup

The multipart `Jarvis-source-clean.zip.part-*` files are retained temporarily as a recovery backup. They are not used by the normal build workflow and should only be removed after a clean build and a separate backup have been verified.

## Documentation

- [Build and setup](docs/BUILD-AND-SETUP.md)
- [Privacy and permissions](docs/PRIVACY-AND-PERMISSIONS.md)
- [Roadmap](docs/ROADMAP.md)
- [Contributing](CONTRIBUTING.md)
- [Security](SECURITY.md)

## Licence

No project-wide licence has been selected. Do not assume the project or bundled model assets are freely reusable. Third-party libraries and model files may have separate terms.
