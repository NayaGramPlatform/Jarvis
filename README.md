# Jarvis — NayaGramPlatform

Jarvis is a native Android voice-assistant project built with Kotlin and Jetpack Compose.

## Android project

- **Application ID:** `com.jarvis.assistant`
- **Module:** `:app`
- **Toolchain:** JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.2, Kotlin 2.0.20
- **SDK:** compileSdk 35, minSdk 26, targetSdk 34
- **Voice:** Gemini Live network voice session and on-device Vosk wake-word model

## Build

Open the repository root in Android Studio, or run:

```bash
./gradlew --no-daemon :app:assembleDebug
```

Expected output:

`app/build/outputs/apk/debug/app-debug.apk`

GitHub Actions builds a debug APK and uploads it with a SHA-256 checksum as a temporary artifact. A debug APK is not a Play Store-signed release.

## Agent safety foundation

The `agent/` package contains a typed tool registry, risk policy, one-shot approval gate, and reusable Compose confirmation dialog. These are foundational components; **they are not yet wired into the legacy Gemini Live `ToolDispatcher`**.

The legacy dispatcher still accepts model-supplied `user_confirmed` Boolean arguments for consequential screen taps and contact calls. Do not treat those actions as safely authorized until the app uses trusted UI confirmation bound to the exact action and target, consumes approval once, and has executable tests.

See:
- [Agent architecture](docs/ANDROID-AGENT-ARCHITECTURE.md)
- [Consent boundary audit](docs/SECURITY-CONSENT-BOUNDARY-AUDIT.md)
- [Agent test plan](docs/AGENT-TOOL-REGISTRY-TEST-PLAN.md)

## Privacy and permissions

Gemini Live sends microphone audio to Google's Generative Language service. The Vosk wake-word model is on-device; the overall assistant is not fully offline. Review [Privacy and permissions](docs/PRIVACY-AND-PERMISSIONS.md) before enabling microphone, contacts, phone, or Accessibility features.

## Recovery backup

The multipart `Jarvis-source-clean.zip.part-*` archive is retained temporarily as a recovery backup. It is not used by the normal build workflow. Keep it until a clean build and a separate backup have both been verified.

## Documentation

- [Build and setup](docs/BUILD-AND-SETUP.md)
- [Implementation status](docs/IMPLEMENTATION-STATUS.md)
- [Roadmap](docs/ROADMAP.md)
- [Security policy](SECURITY.md)
- [Contributing](CONTRIBUTING.md)

## Licensing

No project-wide licence has been selected. Do not assume the project or bundled third-party model assets are freely reusable. Review each dependency and asset's terms before redistribution.
