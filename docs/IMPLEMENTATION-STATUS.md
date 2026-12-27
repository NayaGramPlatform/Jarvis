# Jarvis Implementation Status

Last reviewed: 2026-12-27

This document distinguishes files present in the repository from features that are integrated, tested, or release-ready.

## Repository layout

The default branch `JMasterT` now contains the restored Android project in the standard Gradle structure:

- Root Gradle settings/build files and Gradle 8.9 wrapper.
- `:app` module with Android manifest and resources.
- Kotlin source under `app/src/main/java/org/nayagram/mirahai/`.
- Vosk US-English model under `app/src/main/assets/model-en-us/`.
- Android debug-build GitHub Actions workflow.

Machine-specific `local.properties` is excluded. The multipart source ZIP parts were removed from current branch trees to reduce repository weight. Historical Git objects may remain in earlier commits.

## Existing app source

The restored source includes:
- Jetpack Compose home/settings screens and animated orb.
- Gemini Live WebSocket client and function declarations.
- Microphone capture, PCM playback, audio routing, and chime.
- Vosk model loader and wake-word engine.
- Foreground microphone service and optional Accessibility service.
- Direct tools for device operations.

These source files have not yet been confirmed by a successful clean Android build on CI or a device test.

## Monochrome UI specification — implemented baseline

The current Compose UI includes the requested black/white palette, gray secondary text, theme-specific hairline dividers, Light system sans-serif body text, lowercase monospace status labels with 2.4sp tracking, five settings rows, a top-right text-only settings link, and a long-press debug row. The orb uses native Compose Canvas and a 700-point Fibonacci sphere, perspective projection, depth-based dot size/brightness, and frame-time damping for the four requested states. The API key is stored in EncryptedSharedPreferences using AES256_GCM master-key encryption, AES256_SIV key encryption, and AES256_GCM value encryption. Voice selection and live preview, wake-word toggle, theme switching, and Accessibility settings links are present.

New JVM tests cover the 700-point sphere invariant, configurable point counts, projection/perspective, and front/back depth ordering. CI now runs `:app:testDebugUnitTest` before building the debug APK. These tests are added but have not yet been observed passing on GitHub Actions.

Remaining UI checks: verify the exact five-row settings layout on small screens, confirm API-key test timeout and error paths on-device, verify status/navigation bar contrast on OEM devices, and inspect all remaining screens for any non-monochrome styling.

## Gemini Live, voice switching, and offline wake word — source integrated, device validation pending

The Phase 3–5 implementation is present in the Android source tree:

- **Gemini Live transport:** one model constant (models/gemini-3.1-flash-live-preview), the BidiGenerateContent WebSocket endpoint, AUDIO response setup, selected prebuilt voice, PromptBuilder system instruction, 600 ms automatic activity detection, input transcription, and function declarations.
- **WebSocket frames and errors:** both text and binary frames are parsed as UTF-8 JSON; closing codes and HTTP failure codes are surfaced through the transient status callback.
- **Microphone capture:** 16 kHz mono PCM, 640-byte/20 ms chunks, VOICE_COMMUNICATION with MIC fallback, RECORDSTATE_RECORDING validation, optional AEC/NS, and the initial 180 ms send mute.
- **Playback and routing:** 24 kHz mono streaming AudioTrack, low-latency mode, urgent-audio playback thread, generation-based interruption/queue flush, transient communication audio focus, and headset-aware speaker routing.
- **Session lifecycle:** connection chime, 10-second idle timeout, bounded transient reconnects, and a voice-switch reconnect path.
- **Voice preview and switching:** preview saves the selected voice, sends the requested sample turn, streams the response, and closes the preview session; set_voice validates against the eight supported voices and persists the selection.
- **Offline wake word:** the Vosk English model is bundled under assets/model-en-us/, model file extensions are configured as uncompressed Android assets, the model is copied recursively to app-private storage once, and the wake listener runs through a microphone foreground service.

Voice preview was also hardened: each preview now has a generation identity, callbacks from an older preview are ignored, and resources are detached before close/release. Preview replacement is serialized so a late close/failure from an earlier voice cannot stop the newly selected voice.

A reconnect race was found during review: callbacks from a socket being replaced could arrive after the new socket connected and incorrectly stop the active session. The session now ignores callbacks from stale socket instances, detaches the old socket before closing it, and applies a two-retry limit to transient close/goAway/failure reconnects.

**Verification boundary:** these are source-level findings, not proof of live API connectivity or device audio behavior. A successful clean Gradle build, Gemini API test with a real key, physical-device routing/AEC checks, background wake-word checks, and OEM-specific foreground-service checks are still pending.

## Agent safety foundation — present, not integrated

The following files have been brought into the Android source tree:

- `agent/AgentToolRegistry.kt`
- `agent/AgentAuthorizationPolicy.kt`
- `agent/OneShotApprovalGate.kt`
- `agent/AgentActionConfirmationDialog.kt`

They provide typed tool registration, risk classification, trusted one-shot approval primitives, and a reusable Compose confirmation dialog.

**Important:** The legacy dispatcher no longer trusts model-supplied `user_confirmed` values: risky screen taps are always denied, and contact calling fails closed before requesting Contacts/CALL_PHONE permissions. The trusted approval UI is still not connected to `JarvisController`, `LiveVoiceSession`, or the dispatcher. This is containment, not a completed confirmation workflow.

## CI and build status

- [x] Standard Gradle project layout restored and merged into the default branch `JMasterT`.
- [x] Debug-build workflow configured for pushes and pull requests targeting `JMasterT`, plus manual dispatch.
- [x] Workflow validates expected project files before attempting the build.
- [ ] Successful clean ` :app:assembleDebug ` run confirmed.
- [ ] APK installed and tested on physical Android devices.
- [x] JVM unit tests added for Fibonacci orb geometry and included in CI.
- [ ] Unit/instrumentation test suite observed passing on CI.

Earlier workflow attempts ended before any job step ran (`runner_id=0`, no runner name, no steps) because GitHub Actions blocked the private repository runner due to account billing/spending limit settings (`Settings -> Billing & plans`). In addition, `sha_pinning_required` is enabled on the repository; all actions in `android-build.yml` and `android-release.yml` are now pinned to full commit SHAs, the release workflow secret mismatch (`STORE_PASSWORD` -> `KEY_PASSWORD`) is fixed, and the `validate_source_zip.py` trailing-slash check bug is fixed (28/28 tests passing).

## Open release blockers

1. Integrate trusted confirmation into the actual tool-dispatch path. The approval must be bound to the exact action and target, expire, be consumed once, and be impossible for the model to self-assert.
2. Request contacts/phone permissions only after the user approves the exact operation.
3. Revalidate screen state and target immediately before consequential Accessibility gestures.
4. Add executable tests for authorization, replay/tamper/expiry rejection, cancellation, and dispatcher integration.
5. Review all network/data flows, API-key handling, logs, and user-visible recording/listening indicators.
6. Verify Vosk model redistribution terms and dependency licences/notices.
7. Add the six owner-supplied PDF prompt documents if they are still intended to be part of the repository.
8. Complete privacy policy, store disclosures, versioning, signing, and device compatibility tests.

## Repository size cleanup

The multipart source ZIP parts were removed from the current default branch tree. Historical Git objects may remain in earlier commits; rewriting history is a separate coordinated maintenance task.
