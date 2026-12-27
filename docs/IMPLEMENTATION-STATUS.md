# Mirah AI Implementation Status

Last reviewed: 2026-12-27 (branch `JMasterT`, version `1.0.1`, `versionCode = 2`)

## Verified on GitHub Actions CI
- **Standard Gradle layout** with Android Gradle Plugin 8.7.2, Kotlin 2.0.20, Compose BOM 2024.10.00, Firebase BoM 35.3.0, and `androidx.fragment:fragment-ktx:1.8.5`.
- **Debug CI (`android-build.yml`):** validates Python source ZIP tests (28/28), Android layout, JVM unit tests (`:app:testDebugUnitTest`), debug APK build (`:app:assembleDebug`), SHA-256 checksum, and artifact upload.
- **Release CI (`android-release.yml`):** verifies signing secrets (`KEYSTORE_BASE64`, `KEY_ALIAS`, `KEY_PASSWORD`, `KEY_PASSWORD_2`), decodes keystore to `$RUNNER_TEMP/mirah-ai-release.jks`, runs `:app:testDebugUnitTest :app:assembleRelease :app:bundleRelease` (including `:app:lintVitalRelease`), verifies APK with `apksigner` (Scheme v2) and AAB with `jarsigner`, writes `release-checksums.sha256`, uploads artifacts, publishes GitHub Releases on tags or `publish_release=true`, and always deletes the temporary keystore.

## Implemented App Features
- **Firebase AI Logic & App Check:** Connected via `app/google-services.json` (`project_id: mirah-ai`, package `org.nayagram.mirahai`). Build-specific App Check uses `DebugAppCheckProviderFactory` in debug and `PlayIntegrityAppCheckProviderFactory` in release.
- **Advanced Bilingual Chat (`FirebaseChatScreen`):** Streaming responses via `FirebaseGeminiClient` (`gemini-4-hydrogen`), `ChatContextTranscript`-bounded restored context, SQLite v1->v2 persistence (`ChatHistoryStore`) with New Chat / History / Rename / Delete, Copy, Share (with missing-target guard), Retry (preserving attachments), Regenerate, Stop/Cancel, and lightweight Markdown & code-block rendering.
- **Multimodal Attachments:** `OpenDocument` picker for JPG/PNG/WEBP (<= 4 MB), PDF/TXT (<= 8 MB) with bounded OOM-safe stream reading and `AttachmentValidator` checks.
- **Bilingual Voice:** Existing Vosk offline wake-word (`Hey Mirah`) + Gemini Live WebSocket voice system preserved intact; chat screen adds Android `SpeechRecognizer` input and `TextToSpeech` output with auto `bn-BD`/`en-US` detection, `<queries>` visibility for Android 11+, initialization checks, and `UtteranceProgressListener` reset.
- **Memory & Privacy:** Opt-in on-device `MirahMemoryStore`, `MemoryPolicy` sensitive-data blocking (including Bengali keywords), user name, language preference (`auto`/`bn`/`en`), clear-all-memory, and delete-all-conversations controls in `MemoryPrivacyScreen`.
- **Android Action Safety:** `ToolDispatcher` delegates to fail-closed `ToolDispatchGuard` and `JarvisController`'s `OneShotApprovalGate` + `AgentActionConfirmationDialog`. Consequential actions wait for explicit in-app Approve/Cancel (30s TTL), verify SHA-256 argument fingerprints, consume approval once, ignore model-supplied consent arguments, and never expose raw `type_text` contents in the confirmation dialog (`ToolApprovalFormatter`).
- **UI/UX:** Mirah AI purple, white, and subtle cyan palette across dark (`#0D0917`) and light (`#FFFFFF`) themes with accessible controls and matching splash window background.

## Remaining On-Device / Console Checklist Before Public Play Launch
1. Register the release signing certificate **SHA-256** (and debug SHA-256 for local testing) in **Firebase Console -> Project Settings -> Android app (`org.nayagram.mirahai`)** and enable **Play Integrity App Check** enforcement.
2. For debug builds, add the Logcat App Check debug token to Firebase Console's debug token allowlist.
3. Install and test on a physical Android phone: live Firebase AI Logic responses, Bengali `SpeechRecognizer` & `TextToSpeech` voice pack availability, image/PDF analysis, and live Accessibility confirmation dialogs.
4. Confirm Vosk model redistribution notices and Play Console privacy policy URL before submitting to Google Play.
5. Rotate any GitHub tokens or keystore passwords that were ever pasted in external chats.
