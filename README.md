# Mirah AI — NayaGramPlatform

Mirah AI is a native Android voice-assistant project built with Kotlin and Jetpack Compose.

> **Brand migration status:** The Android app label, Gradle root project, Kotlin package, namespace, and application ID have been migrated to Mirah AI.

## Android project

- **Application ID:** `org.nayagram.mirahai`
- **Module:** `:app`
- **Toolchain:** JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.2, Kotlin 2.0.20
- **SDK:** compileSdk 36, minSdk 26, targetSdk 36
- **Voice:** Gemini Live network voice session and on-device Vosk wake-word model

## Build

Open the repository root in Android Studio, or run:

```bash
./gradlew --no-daemon :app:assembleDebug
```

Expected output:

`app/build/outputs/apk/debug/app-debug.apk`

GitHub Actions builds a debug APK and uploads it with a SHA-256 checksum as a temporary artifact. A debug APK is not a Play Store-signed release.

The signed release workflow is [android-release.yml](.github/workflows/android-release.yml). It expects the repository Actions secrets `KEYSTORE_BASE64`, `KEY_ALIAS`, `KEY_PASSWORD`, and `KEY_PASSWORD_2`. `KEY_PASSWORD` is the keystore password; `KEY_PASSWORD_2` is the private-key password. Never commit the keystore or secret values.

## Firebase AI Logic foundation

The repository includes the Firebase AI Logic Android SDK, a build-aware App Check initializer, and an initial text/streaming client. The Firebase Android client configuration is present at `app/google-services.json`; restrict its Android API key to the app package, signing fingerprints, and required APIs. The Firebase text client now exposes an in-memory multi-turn chat session with serialized streaming requests, but it is not yet connected to a chat UI or persistent history. The existing Gemini Live WebSocket voice path has not yet been migrated. See [Firebase AI Logic setup](docs/FIREBASE-AI-LOGIC-SETUP.md) for the required console configuration and current migration boundary.

## Agent safety foundation

The `agent/` package contains a typed tool registry, risk policy, one-shot approval gate, and reusable Compose confirmation dialog. These are foundational components; **they are not yet wired into the legacy Gemini Live `ToolDispatcher`**.

The legacy dispatcher no longer trusts model-supplied `user_confirmed` values: risky screen taps are blocked, and contact calling fails closed before requesting sensitive permissions. Trusted UI confirmation is not wired into the dispatcher, so these actions remain unavailable until exact-action approval and executable tests are complete.

See:
- [Agent architecture](docs/ANDROID-AGENT-ARCHITECTURE.md)
- [Consent boundary audit](docs/SECURITY-CONSENT-BOUNDARY-AUDIT.md)
- [Agent test plan](docs/AGENT-TOOL-REGISTRY-TEST-PLAN.md)

## Privacy and permissions

Gemini Live sends microphone audio to Google's Generative Language service. The Vosk wake-word model is on-device; the overall assistant is not fully offline. Review [Privacy and permissions](docs/PRIVACY-AND-PERMISSIONS.md) before enabling microphone, contacts, phone, or Accessibility features.

## Documentation

- [Build and setup](docs/BUILD-AND-SETUP.md)
- [Implementation status](docs/IMPLEMENTATION-STATUS.md)
- [Roadmap](docs/ROADMAP.md)
- [Security policy](SECURITY.md)
- [Contributing](CONTRIBUTING.md)

## Licensing

No project-wide licence has been selected. Do not assume the project or bundled third-party model assets are freely reusable. Review each dependency and asset's terms before redistribution.
