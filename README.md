# Mirah AI — NayaGramPlatform

Mirah AI is a native Android multimodal personal AI assistant built with Kotlin and Jetpack Compose.

> **Current baseline:** `v1.12.0` (`versionCode = 27`, commit `f3667298f390b039a36ceee9754b13e7fc8b1a27`) on branch `JMasterT`, plus **Phase 17–18** maintenance & reliability hardening (reference-counted `NetworkConnectivityMonitor`, atomic `pendingFormConfirmation` UI confirmation, protected-state `UnifiedAgentEngine` invariants, honest `browser_action` error reporting, and documentation sync).

## Android project

- **Application ID:** `org.nayagram.mirahai`
- **Module:** `:app`
- **Toolchain:** JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.2, Kotlin 2.0.20
- **SDK:** compileSdk 36, minSdk 26, targetSdk 36
- **Personas:** Equal-capability multi-persona engine shared across **Mirah AI** (`Kore`), **Maya AI** (`Aoede`), and **Azir AI** (`Fenrir`)
- **Voice:** Gemini Live network voice session, unified `VoiceSessionManager` with live subtitles, audio focus handling, 0.95× natural default speech speed, storytelling delivery mode, and on-device Vosk wake-word model
- **Integrated AI Browser (Phase 14):** Native in-app browser with isolated per-tab `WebView` pool, Safe Browsing, zero `@JavascriptInterface` bridges, disabled file/content/mixed-content/geolocation access, third-party cookies blocked, strict SSL cancellation, cookie/cache/history clearing, and confirmation strips for external links, downloads, and sensitive form actions (`pendingFormConfirmation`)
- **Camera Vision (Phase 13):** CameraX single-capture snapshot vision with explicit runtime `CAMERA` permission, torch reset, and clean lifecycle disposal
- **Screen Intelligence & Action Cursor (Phases 10–13):** `ScreenIntelligenceEngine`, `TaskOrchestrator`, and non-touch-blocking `TYPE_ACCESSIBILITY_OVERLAY` cursor with instant manual user takeover
- **Unified Multimodal Agent Engine (Phases 15 & 17):** `UnifiedAgentEngine` coordinates voice, screen, browser, and camera observations with freshness checks, `NetworkConnectivityMonitor` (`ConnectivityManager.NetworkCallback`), and `beginTask()`/`transitionStage()` lifecycle wiring across entry points

## Verification boundary

- **Automated-test / CI verified:** Kotlin compilation, JVM unit tests (including `Phase14BrowserTest`, `Phase15UnifiedAgentTest`, `Phase17MaintenanceTest`, and `Phase18ReliabilityTest`), debug APK build, and signed release APK/AAB builds with `apksigner` verification in GitHub Actions.
- **Physical-device testing pending:** Live microphone/Bluetooth routing, storytelling prosody, CameraX sensors across OEMs, Accessibility cursor alignment, live WebView browsing/form confirmation UI, and real `ConnectivityManager` transitions require testing on a physical Android phone.
- **Platform limitations:** Android restricts silent SMS sending, unrestricted background camera/screen capture, DRM/`FLAG_SECURE` screenshots, and third-party app internal layouts.

## Build

Open the repository root in Android Studio, or run:

```bash
./gradlew --no-daemon :app:assembleDebug
```

Expected output:

`app/build/outputs/apk/debug/app-debug.apk`

GitHub Actions builds a debug APK and uploads it with a SHA-256 checksum as a temporary artifact. A debug APK is not a Play Store-signed release.

The signed release workflow is [android-release.yml](.github/workflows/android-release.yml). It expects the repository Actions secrets `KEYSTORE_BASE64`, `KEY_ALIAS`, `KEY_PASSWORD`, and `KEY_PASSWORD_2`. `KEY_PASSWORD` is the keystore password; `KEY_PASSWORD_2` is the private-key password. Never commit the keystore or secret values.

### R8 mapping file policy

In [android-release.yml](.github/workflows/android-release.yml), `MirahAI-<tag>-mapping.txt` is generated during the signed release build, hashed into `release-checksums.sha256`, and archived **only inside the 30-day CI workflow artifact** (`mirah-ai-release-<tag>`). It is intentionally omitted from public GitHub Release downloads so R8 deobfuscation symbols stay accessible to repository maintainers (for crash analysis and Play Console upload) without exposing internal symbol maps publicly.

## Firebase AI Logic foundation

The repository includes the Firebase AI Logic Android SDK, a build-aware App Check initializer (`MirahFirebase.kt`), and a text/streaming client (`FirebaseGeminiClient.kt`, default `gemini-4-hydrogen`) alongside the fallback direct REST client (`DirectGeminiChatClient.kt`). The public Firebase Android client configuration is stored at `app/google-services.json`; restrict its Android API key in Google Cloud Console to package `org.nayagram.mirahai`, your debug/release signing SHA-1/SHA-256 fingerprints, and required APIs only, with App Check (Play Integrity) enforced. See [Firebase AI Logic setup](docs/FIREBASE-AI-LOGIC-SETUP.md).

## Agent safety & security

- API keys and salted PBKDF2-HMAC-SHA256 PIN hashes (120,000 iterations, random 16-byte salt, constant-time verification) are stored exclusively in Keystore-backed `EncryptedSharedPreferences` (`AES256_SIV` keys, `AES256_GCM` values) — never falling back to plaintext preferences.
- `android:allowBackup="false"`, dynamic `FLAG_SECURE` protection on sensitive screens and lock overlays, and a banking/payment app blocklist (`BlockedApps.kt`).
- `OneShotApprovalGate` and `AgentAuthorizationPolicy` block model-supplied `user_confirmed` bypasses: live calls and strict-mode actions require explicit trusted in-app confirmation, and messages/comments stay draft-only (no `SEND_SMS` permission requested).
- No `SYSTEM_ALERT_WINDOW` permission requested (cursor uses `TYPE_ACCESSIBILITY_OVERLAY`).

See:
- [Agent architecture](docs/ANDROID-AGENT-ARCHITECTURE.md)
- [Consent boundary audit](docs/SECURITY-CONSENT-BOUNDARY-AUDIT.md)
- [Agent test plan](docs/AGENT-TOOL-REGISTRY-TEST-PLAN.md)

## Privacy and permissions

Gemini Live sends microphone audio to Google's Generative Language service. Camera Vision sends a single compressed JPEG only when the user explicitly taps capture. The Vosk wake-word model is on-device; the overall assistant is not fully offline. Review [Privacy and permissions](docs/PRIVACY-AND-PERMISSIONS.md) before enabling microphone, camera, contacts, phone, or Accessibility features.

## Documentation

- [Build and setup](docs/BUILD-AND-SETUP.md)
- [Implementation status](docs/IMPLEMENTATION-STATUS.md)
- [Roadmap](docs/ROADMAP.md)
- [Security policy](SECURITY.md)
- [Contributing](CONTRIBUTING.md)

## Licensing

No project-wide licence has been selected. Do not assume the project or bundled third-party model assets are freely reusable. Review each dependency and asset's terms before redistribution.

## Mirah AirMouse & Hand Tracking (Phases 20–21)

Mirah AI includes **Mirah AirMouse** inside Settings with an interactive sparkle playground, four luminous click-effect themes (*Starlight Cyan*, *Aurora Emerald*, *Solar Gold*, *Neon Violet*), cursor size and smoothing controls, a synthesized sparkling click sound, and optional on-device MediaPipe hand tracking inside Camera Vision. System-wide cursor display and touch dispatch run strictly through the user-authorized Android Accessibility Service (`dispatchGesture`) with explicit opt-in defaults (`OFF`) and instant manual pause/stop controls.
