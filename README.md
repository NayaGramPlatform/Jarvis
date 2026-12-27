# Mirah AI — NayaGramPlatform

Mirah AI is a native Android voice-assistant project built with Kotlin and Jetpack Compose.

> **Brand migration status:** The user-facing app label and Gradle root project are now Mirah AI. The Android namespace and application ID are intentionally still `com.jarvis.assistant` until the Kotlin package, manifest references, resources, and build checks can be migrated together safely. The planned Play Store application ID is `org.nayagram.mirahai`.

## Android project

- **Current application ID:** `com.jarvis.assistant`
- **Planned application ID:** `org.nayagram.mirahai` (not applied yet)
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

The signed release workflow is [android-release.yml](.github/workflows/android-release.yml). It expects the repository Actions secrets `KEYSTORE_BASE64`, `KEY_ALIAS`, `STORE_PASSWORD`, and `KEY_PASSWORD_2`. Never commit the keystore or secret values.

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
