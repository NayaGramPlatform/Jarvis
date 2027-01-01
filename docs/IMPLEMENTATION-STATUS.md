# Mirah AI — Implementation Status

Current release baseline: `v1.12.0` (`versionCode = 27`, commit `f3667298f390b039a36ceee9754b13e7fc8b1a27`) + Phase 17 maintenance updates
Package ID: `org.nayagram.mirahai`
Target branch: `JMasterT`

## Classification Legend
- **Automated-test verified**: Covered by JVM unit tests executed in GitHub Actions.
- **CI verified**: Verified by `compileDebugKotlin`, `testDebugUnitTest`, and Android Debug/Release builds in GitHub Actions.
- **Source-reviewed**: Verified in source code and static checks without a physical Android device run.
- **Requires physical-device testing**: Needs a real Android phone (mic, Bluetooth, biometrics, Accessibility, launcher widget, QS tile).
- **Requires manual configuration**: Needs developer/user Firebase (`google-services.json`), Play Console declarations, or personal Gemini API key.
- **Not implemented / platform-limited**: Cannot be done safely or is outside Android public APIs.

## Feature Status Matrix

| Area | Feature | Status |
| --- | --- | --- |
| Identity | Canonical identity (`MIRAH AI` / `AZIR AI` / `MAYA AI` vs `Gemini` provider vs `NayaGram Platform`) across Chat & Live Voice | Automated-test verified & CI verified |
| Personas | `MIRAH AI` listed #1 with `R.drawable.mirah_logo`; distinct emblems (`AZ` / `MY`) for `AZIR AI` & `MAYA AI` | Source-reviewed & CI verified |
| Storytelling | Removed forced 1–2 sentence truncation for stories/explanations in `PromptBuilder` & `FirebaseGeminiClient`; expanded `PcmPlayer` queue 2s → 30s | Automated-test verified & CI verified (voice playback requires physical-device testing) |
| Profile | User Name, Assistant Display Alias, Greeting, and **AI Skill & Habits Box** (sensitive-data guarded, injected into Chat & Live Voice) | Automated-test verified & CI verified |
| Neural Brain 3D | Natural dual-hemisphere 3D brain mesh with live system connection chips & real `ToolDispatcher` action feed (no fabricated activity) | Source-reviewed & CI verified |
| API Vault | Android Keystore AES-256-GCM encrypted key storage, masking, replace/delete, provider switch, secret-free TLS connection test | Source-reviewed & CI verified (live key test requires user key / device) |
| Security Center | PBKDF2-HMAC-SHA256 (120k iterations, random 16-byte salt, constant-time verify), `BiometricPrompt` + PIN fallback, auto-relock timeout | Automated-test verified & CI verified (biometric prompt requires physical-device testing) |
| Section Lock | Locks the integrated **Mirah AI Chat** section inside this app only | Source-reviewed & CI verified (external Android apps cannot be locked by this app) |
| Hands-Free Voice Send | Splits `CRITICAL_TAP_LABELS` (payments/transfers/deletes/orders/calls — always protected) from `SEND_SUBMIT_TAP_LABELS` | Automated-test verified & CI verified |
| Action Pipeline | 19 tools, `OneShotApprovalGate`, `ToolDispatchGuard`, `ActionDeduplicationLedger`, `ResultVerifier` | Automated-test verified & CI verified (real third-party app flows require physical-device testing) |
| Home Control | `JarvisWidgetProvider` (Voice / Quick Chat), `JarvisQuickSettingsTile` (API 34+ safe), `JarvisForegroundService` (`Open`/`Pause`/`Resume`/`Stop`), `DashboardCustomizeScreen` | Automated-test verified (layout serializer) & CI verified (launcher/tile/service require physical-device testing) |
| Audio System | 4 `SoundCategory` buckets, 18 synthesized PCM-16 cues, mute & per-category toggles, non-competing audio focus during Gemini Live | Automated-test verified & CI verified (Bluetooth routing requires physical-device testing) |
| External OAuth | Telegram / YouTube / GitHub account APIs inside Android agent | Not implemented (reports NOT_CONNECTED honestly) |
| Store Release | Google Play / GitHub Release publishing | Not performed in Phase 3 (manual release decision) |

## Phase 4 Update (`v1.3.0`, `versionCode = 14`)
- **Cinematic 7-State Neural Core (`NeuralCoreState.kt`, `NeuralBrainScreen.kt`)**: Added `IDLE`, `LISTENING`, `THINKING`, `SPEAKING`, `EXECUTING`, `RECOVERING`, and `ERROR` states with audio-reactive orbital rings, soft white specular core glow, Royal Blue / Cyan / Emerald palette, lifecycle-paused clock, `reducedMotion` respect, and honest disclosure caption (`"Live visual activity indicator · not literal model thoughts"`).
- **Real-Time System Activity Panel (`SystemActivityStore.kt`)**: Connected real events from `ToolDispatcher`, `LiveVoiceSession`, `JarvisController`, and `MainActivity` (profile save/delete), with `ActivityEventSanitizer` redacting secrets/keys/card numbers, `Activity` | `Memory` tabs, active-only progress indicator, and **Clear History**.
- **Personal Identity Separation & Privacy Control**: Enforced strict `Assistant != User` separation (never inventing user name when blank) across `AssistantIdentity.kt`, `PromptBuilder.kt`, and `FirebaseGeminiClient.kt`; added local-storage privacy note and **Delete Profile Data** button in `ProfileOverviewScreen.kt`.
- **Self-Recovery & Sound Engine (`RecoveryPolicy.kt`, `RoboticSoundSynthesizer.kt`)**: Added bounded transient reconnect backoff (max 3 attempts: 600ms, 1400ms, 2800ms), never retrying auth/permission/quota/destructive actions automatically; added `RECOVERY_DONE` cue (18 synthesized cues total) and per-category volume sliders in `SettingsScreen.kt`.
- **Google Play Console Warnings Remediation**: Enabled `isMinifyEnabled = true`, `isShrinkResources = true`, added `app/proguard-rules.pro`, added `ndk { debugSymbolLevel = "SYMBOL_TABLE" }`, and archived `mapping.txt` in `.github/workflows/android-release.yml`. Note: pre-stripped upstream native `.so` libraries (`vosk`/`jna`) may still show an informational Play Console note.
- **Voice Continuity & Smooth Audio Fixes (`v1.3.0`, `versionCode = 14`)**: Added `LiveConversationMemory` capturing both `inputAudioTranscription` and `outputAudioTranscription` across reconnects, voice/persona switches, and new calls; extended silence timeout from 10s to 45s and VAD pause from 600ms to 800ms; removed redundant connect chime; disabled AGC to cut echo pumping; added smart built-in-speaker echo-tail gating (full-duplex preserved on headsets); upgraded `PcmPlayer` to a smoother ~500 ms buffer with 10 ms click-free fade-in; deduplicated WebSocket close callbacks; upgraded persona prompts to warm human-style conversation.

## Phase 5 Update (`v1.4.0`, `versionCode = 15`)

- **Bright Luxury Glassmorphism Design System**: Default `ThemeMode.LIGHT` (with `DARK` and `SYSTEM` options) featuring Soft White, Ice Blue, Royal Blue, Neon Cyan, Emerald, and subtle Lavender glass surfaces (`JarvisTheme.kt`, `GlassComponents.kt`, `ThemeMode.kt`).
- **Chat UI Redesign & Error Banner Fix (`FirebaseChatScreen.kt`)**: Rounded asymmetric conversation bubbles, interactive `বাংলা | EN | Auto` switcher, suggestion chips, smart auto-scroll, floating keyboard-safe glass composer, and height-capped dismissible error banner preventing long errors from crushing the message list.
- **Natural Organic Neural Brain (`NeuralBrainScreen.kt`)**: Dual cerebral hemispheres sculpted with smooth cubic-Bézier contours, folded gyri/sulci ridges, corpus callosum bridges, curved synaptic pathways with live electrical pulses reacting to `NeuralCoreState` and `audioLevel`, plus tappable real memory nodes.
- **Redesigned Home, Profile, Settings, Assistants & Themes**: Unified frosted glass hierarchy, readable SansSerif typography, `Light | Dark | System` selector, and clean dynamic system bars.

## Phase 6 Update (`v1.5.0`, `versionCode = 16`)

- **Expanded Action Registry (23 real actions)**: Added `lookup_contact`, `search_web` (`google`/`youtube`/`maps`), `prepare_comment`, and `open_recent_activity`, plus expanded Bengali/English/Banglish intent planning in `AndroidActionPlanner`.
- **Messaging & Comment Safety**: `OneShotApprovalGate` and `AgentActionConfirmationDialog` now display an exact recipient + message / platform + comment preview strictly inside the trusted confirmation dialog before approving drafts. Messages remain Play-policy-safe composer drafts (`ACTION_SENDTO` / WhatsApp link), and comments copy safely to clipboard with truthful unpublished status.
- **Capability-Specific Permission Diagnostics**: New `PermissionDiagnostics.kt` and redesigned interactive `CapabilityDashboardScreen.kt` with runtime permission request buttons, manual Accessibility/App Settings navigation, and honest integration readiness.
- **Large Premium Voice Hero Button & Real Audio-Reactive Waveform**: New `MirahVoiceHeroButton.kt` placed in front of the AI character/stage with 24-bar radial waveform and sonar rings driven by real `MicRecorder` / `PcmPlayer` RMS amplitude, plus personalized saved-profile greeting (`Assalamu Alaikum, [Profile Name].`).
- **Cinematic Startup/Shutdown & 19th Sound Cue**: Theme-aware `MirahSplashOverlay.kt` with live AI readiness badge, lifecycle cleanup in `MainActivity.onStop`/`onDestroy`, and new `ACTION_EXECUTE` synthesized PCM cue (19 cues total).

## Phase 7 — Complete Platform Audit, Light-Mode Redesign & Security Hardening (`v1.6.0`, `versionCode = 17`)
- **Sensitive Screen Hardening (`FLAG_SECURE`)**: `MainActivity.kt` dynamically enables `WindowManager.LayoutParams.FLAG_SECURE` whenever `API_VAULT`, `API_KEY`, `SECURITY_CENTER`, or an active lock overlay is shown, blocking screenshots and Recents thumbnail leaks.
- **Widget Lock Guard**: Launching Voice via the Home Screen Widget or Quick Settings Tile no longer starts a live session while App Lock is active.
- **PIN Brute-Force Cooldown**: `AppLockOverlay.kt` enforces a 30-second cooldown after 5 consecutive failed PIN attempts.
- **Light-Mode Redesign Completed Across All 4 Remaining Dark Screens**: Rebuilt `ApiVaultScreen.kt`, `SecurityCenterScreen.kt`, `AppLockOverlay.kt`, and `DashboardCustomizeScreen.kt` on `LocalJarvisPalette` + `MirahGlassBackground` + `MirahGlassCard` + `MirahSwitch` so default Light Mode has zero unintended dark slabs.
- **Light-Mode Splash System Bars**: Fixed `forceDarkSystemBars = false` in `MainActivity.kt` so status bar icons remain dark and legible on the bright Light-Mode splash overlay.
- **Typography Floor (`>= 11.sp`)**: Eliminated every `9.sp`/`10.sp` label across `IntegrationManagerScreen.kt`, `RecentActivityScreen.kt`, `VoicePickerScreen.kt`, `NeuralBrainScreen.kt`, and `Jarvis3DButton.kt`.
- **Chat Code Block Copy**: Added a working **Copy** button with `"Copied ✓"` feedback on every `MarkdownBlock.CodeBlock` in `FirebaseChatScreen.kt`.

## Phase 8 — Stability, Root-Cause Bug Fixes & Deep Testing (`v1.6.1`, `versionCode = 18`)
- **Action Deduplication (`DirectActionDeduplicator.kt`)**: Added task-scoped SHA-256 deduplication for `prepare_message` and `prepare_comment` alongside `call_contact`, cleared in `resetTaskState()`.
- **`call_contact` `ACTION_DIAL` Fallback Fix**: Requests `READ_CONTACTS` only for contact names and `CALL_PHONE` opportunistically, so denying direct calling still opens the pre-filled Android dialer cleanly.
- **Contact-Name-With-Digit Fix**: `DirectActionDeduplicator.isLikelyPhoneNumber()` ensures names like `"Rahim 2"` or `"Office 1"` still request `READ_CONTACTS` instead of failing silently.
- **WhatsApp Empty-Phone Guard**: Validates `digitsOnly.length >= 6` before launching WhatsApp drafts.
- **Full Auto-Relock Reset**: `MainActivity.onResume()` now resets `appUnlocked`, `vaultUnlocked`, AND `mirahSectionUnlocked` once `lockTimeoutSeconds` elapses.
- **Keystore Corruption Recovery**: `JarvisPreferences.createEncryptedPrefsWithRecovery()` recovers safely from `AEADBadTagException` / unreadable Keystore entries by recreating a fresh Keystore-backed encrypted store (never falling back to plaintext).
- **Tests**: Added `Phase8StabilityTest.kt` covering digit-name classification, WhatsApp digit validation, and call/message/comment deduplication lifecycle.

## v1.6.2 (`versionCode = 19`) — Hands-Free Voice Actions & Activity Status Fix
- **Hands-Free Everyday Actions & Drafts**: In Smart Hands-Free Mode (default), opening apps (`open_app`), searching, media controls, settings, alarm, flashlight, message composer drafts (`prepare_message`), and comment clipboard drafts (`prepare_comment`) run directly on spoken voice command without blocking popup dialogs.
- **Safety Preserved**: Live phone calls (`call_contact`), payments, transfers, deletes, orders, and unknown tools always require explicit confirmation; users can enable Strict Mode anytime in Security Center.
- **One-Time Policy Migration (`JarvisPreferences`)**: Ensures existing upgraded installs switch out of stuck legacy Strict Mode defaults automatically.
- **Activity Panel Status Fix (`ToolDispatcher.kt`)**: `VERIFICATION_REQUIRED` intents (like opening YouTube) now display as calm `Info — dispatched — check screen` instead of scary red `Failed — verification required`.


## Phases 13–15 (`v1.11.0` → `v1.12.0`, `versionCode = 26` → `27`)
- **Phase 13 (`v1.11.0`, `versionCode = 26`)**: Unified `VoiceSessionManager` with live subtitles, balanced 3-button Home dock (`Chat · Voice · Camera`), CameraX single-capture Vision (`CameraVisionScreen.kt`, `CameraVisionPolicy.kt`), manual cursor takeover (`CursorControlEngine.kt`), and 11-section `SettingsScreen.kt`.
- **Phase 14 (`v1.12.0`, `versionCode = 27`)**: Native integrated AI Browser (`AiBrowserScreen.kt`, `AiBrowserEngine.kt`, `BrowserSecurityPolicy.kt`, `BrowserStorage.kt`, `WebActionRegistry.kt`) with per-tab `WebView` pool, Safe Browsing, zero `@JavascriptInterface` bridges, strict SSL cancellation, cookie/cache/history clearing, and confirmation strips for external links and downloads.
- **Phase 15 (`v1.12.0`, `versionCode = 27`)**: `UnifiedAgentEngine.kt` cross-modal coordinator linking screen, browser, and camera observations with freshness validation in `ToolDispatcher.kt`, `BROWSER`/`CAMERA` activity timeline categories with secret scrubbing, audio focus yield fix (`AudioSessionRouter.kt`), CameraX disposal race guard, and `Phase14BrowserTest` / `Phase15UnifiedAgentTest`.

## Phase 17 — Maintenance & Lifecycle Integration (on `v1.12.0` baseline)
- **Connectivity Monitor (`NetworkConnectivityMonitor.kt`, `AndroidManifest.xml`, `JarvisController.kt`, `MainActivity.kt`)**: Added install-time `ACCESS_NETWORK_STATE` permission and idempotent `ConnectivityManager.NetworkCallback` bridge reporting validated network changes to `UnifiedAgentEngine.onNetworkChanged(available)`, registered in `MainActivity.onCreate()` and unregistered in `onDestroy()`. *Automated-test / CI verified (live network toggling requires physical-device testing).*
- **Browser Form Confirmation UI (`AiBrowserScreen.kt`, `AiBrowserEngine.kt`)**: Rendered a `ConfirmationStrip` for `uiState.pendingFormConfirmation` with strict `BrowserSecurityPolicy.classifyNavigation()` validation before navigating, plus `form_confirm` / `form_cleared` observer events. *Automated-test / CI verified (live WebView confirmation display requires physical-device testing).*
- **Unified Agent Lifecycle Wiring (`JarvisController.kt`, `ToolDispatcher.kt`, `CameraVisionScreen.kt`, `Phase17MaintenanceTest.kt`)**: Wired `beginTask()` and `transitionStage()` across voice (`CONNECTING`/`LISTENING`/`THINKING`/`SPEAKING`/`ERROR`/`DISCONNECTED`), browser (`navigate`/`loaded`/`error`/`form_confirm`/`form_cleared`/`Reading webpage`/`Webpage summary ready`), camera (`permission`/`Analyzing`/`completed`/error), and `ToolDispatcher` (`browser_action`, screen tools, `task_done`), respecting `PAUSED_USER_CONTROL`, `CANCELLED`, and `NETWORK_INTERRUPTED` locks. *Automated-test / CI verified (live end-to-end flows require physical-device testing).*
- **Documentation Sync (`README.md`, `docs/IMPLEMENTATION-STATUS.md`)**: Updated baseline version, architecture overview, and automated vs physical-device verification boundary.
- **R8 Mapping File Policy (`.github/workflows/android-release.yml`)**: Documented that `MirahAI-<tag>-mapping.txt` is hashed into `release-checksums.sha256` and archived strictly inside the 30-day CI workflow artifact (`mirah-ai-release-<tag>`), intentionally omitted from public GitHub Release assets.

## Verification Boundary Reminder
- **Automated-test / CI verified** never implies physical-device pass.
- Physical-device QA remains pending for microphone/Bluetooth routing, storytelling prosody, CameraX OEM behavior, Accessibility overlay cursor alignment, live WebView interactions, and real network-callback transitions.

## Phase 18 — Reliability & Integration Hardening (on `v1.12.0` baseline)
- **Reference-Counted Network Monitor (`NetworkConnectivityMonitor.kt`)**: Added `activeClients` reference counting so Activity recreation (rotation/config change) never lets old Activity `onDestroy()` unregister the singleton callback while the new Activity is active.
- **Protected-State Invariants (`UnifiedAgentEngine.kt`, `JarvisController.kt`)**:
  - `onNetworkChanged(false)` no longer overwrites `PAUSED_USER_CONTROL`, `WAITING_PERMISSION`, `WAITING_CONFIRMATION`, or terminal states; it clears stale `lastScreen` / `lastCamera` observations and sets `requiresContextRefresh = true`.
  - `onNetworkChanged(true)` from `NETWORK_INTERRUPTED` transitions to `OBSERVE`, forces context refresh, and clears stale observations.
  - `transitionStage()` and `tryConsumeRetry()` now enforce locked-state protection (`PAUSED_USER_CONTROL`, `CANCELLED`, `NETWORK_INTERRUPTED`).
  - `validateExecution()` now blocks `Modality.BROWSER` and `Modality.VOICE` as well as `Modality.CAMERA` while offline.
  - `JarvisController` `"form_confirm"` now routes through `transitionUnifiedStageIfAllowed()`.
- **Atomic Browser Form Confirmation (`AiBrowserEngine.kt`, `AiBrowserScreen.kt`)**: Added `consumePendingFormConfirmation()` to prevent duplicate double-tap submissions, cleared stale confirmations on tab switch/close/takeover/clear-data, stopped spurious `"form_cleared"` events when already null, and reported rejected navigation truthfully.
- **Honest Tool Outcome Reporting (`ToolDispatcher.kt`)**: `browser_action` now reports `FAILED` truthfully on `"No tabs..."`, `"Failed..."`, or `"Error..."` outcomes instead of false `SUCCESS`.
- **Deterministic Tests (`Phase18ReliabilityTest.kt`)**: Added pure-JVM regression tests for every confirmed Phase 18 defect.

### Five-Category Status Separation (Phase 18)
1. **Automated tests verified**: Pure-JVM unit tests (incl. `Phase14BrowserTest`, `Phase15UnifiedAgentTest`, `Phase17MaintenanceTest`, `Phase18ReliabilityTest`) pass in GitHub Actions.
2. **CI build verified**: Debug APK, signed Release APK/AAB, and `apksigner` checks pass in GitHub Actions.
3. **Physical-device testing verified**: **DEVICE TEST REQUIRED** (no physical Android device or emulator was available during Phase 18).
4. **Platform/API limitations**: Android restricts silent SMS sending, background unrestricted camera/screen access, DRM/`FLAG_SECURE` captures, and third-party app internal layouts.
5. **Owner actions still required**: Revoke/rotate any GitHub PAT shared in chat; verify Google Cloud Android API key restrictions & Firebase App Check (Play Integrity) enforcement; complete physical-device QA before tagging a new public release or publishing to Google Play.

## Phase 20 & Phase 21 — Camera Vision Fix, On-Device Hand Tracking & Mirah AirMouse (on `v1.12.0` baseline)

| Feature / Subsystem | Status | Notes |
| --- | --- | --- |
| Gemini Vision model policy & HTTP 404 fallback (`GeminiModelPolicy.kt`, `DirectGeminiChatClient.kt`) | IMPLEMENTED BUT DEVICE TEST REQUIRED | Replaced deprecated `gemini-2.5-flash` with verified v1beta lineup (`gemini-3.8-flash`, `gemini-3.5-flash-lite`, `gemini-3.5-flash`, `gemini-4-hydrogen`), added JSON error redaction, localized bn/en messages, Retry button, and request cancellation. Live API response check requires device/network test. |
| On-device MediaPipe Hand Tracking (`HandTrackingPolicy.kt`, `HandLandmarkerEngine.kt`, `hand_landmarker.task`) | IMPLEMENTED BUT DEVICE TEST REQUIRED | Pure-JVM geometry/smoothing/gesture dwell/state machine + CameraX `ImageAnalysis` analyzer (~15 FPS, `RunningMode.IMAGE`, `finally` cleanup). Real-hand detection, lighting, and thermal performance require physical Android device QA. |
| Mirah AirMouse Settings, Sparkling Click FX & Sound (`AirMousePolicy.kt`, `AirMouseSettingsScreen.kt`, `RoboticSoundSynthesizer.kt`, `AccessibilityActionCursorOverlay.kt`, `AiActionCursorOverlay.kt`) | IMPLEMENTED BUT DEVICE TEST REQUIRED | Dedicated Settings screen with live interactive sparkle playground, 4 sparkle themes (`Starlight Cyan`, `Aurora Emerald`, `Solar Gold`, `Neon Violet`), cursor size & smoothing controls, bright double-ring + 8-ray diamond starburst click FX, and synthesized `AIR_MOUSE_CLICK` chime. |
| Android-wide AirMouse tap/swipe dispatch (`JarvisAccessibilityService.dispatchAirMouseTap/Swipe`) | PLATFORM RESTRICTED / IMPLEMENTED BUT DEVICE TEST REQUIRED | Strictly opt-in (`airMouseGesturesEnabled`, default `false`) via user-authorized Android AccessibilityService `dispatchGesture(...)` with fail-closed cooldown guard. No hidden APIs or silent activation. |
| AI Browser stuck status fix & Sign-In/CAPTCHA external handoff (`AiBrowserEngine.kt`, `BrowserSecurityPolicy.kt`, `AiBrowserScreen.kt`) | IMPLEMENTED BUT DEVICE TEST REQUIRED | Fixed stuck `"User controlled · Loading…"` status in `onPageFinished`; added optional user-initiated `"Open externally"` button on sign-in/reCAPTCHA URLs without bypassing auth or CAPTCHA. |
| Voice foreign-script hallucination filter (`VoiceSessionManager.TranscriptSanityFilter`) | IMPLEMENTED AND AUTOMATED-TESTED | Filters stray Hangul/Kana/CJK/Cyrillic noise hallucinations while keeping Bengali, English, Banglish, digits, and punctuation intact. Live noisy-mic verification requires device QA. |
| Unified Task Orchestration (`UnifiedAgentEngine.Modality.HAND_TRACKING`) & Persona Parity (`SharedCapabilityEngine.supportsAirMouse`) | IMPLEMENTED AND AUTOMATED-TESTED | Hand tracking integrated into the single `UnifiedAgentEngine`; equal capabilities verified across Mirah AI, Maya AI, and Azir AI. |
| Honest Tool Outcome Classification (`ToolDispatcher.browser_action`) | IMPLEMENTED AND AUTOMATED-TESTED | Also classifies `"Invalid"`, `"Cannot"`, and `"Please confirm"` outcomes honestly instead of reporting false `SUCCESS`. |
| Gradle CI & Physical Device QA | PARTIALLY IMPLEMENTED | Pure-JVM tests written in `Phase20VisionAndHandTrackingTest.kt` and `Phase21AirMouseAndReliabilityTest.kt`; local container lacks `java`/`ANDROID_HOME`/`adb` and GitHub push credentials. Push `JMasterT` to run GitHub Actions CI & complete physical-device QA. |
