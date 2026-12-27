# Jarvis Implementation Status

Last reviewed: 2026-12-27

This document distinguishes files present in the repository from features that are integrated, tested, or release-ready.

## Repository layout

The `fix/android-project-layout` branch restores the Android project to the standard Gradle structure:

- Root Gradle settings/build files and Gradle 8.9 wrapper.
- `:app` module with Android manifest and resources.
- Kotlin source under `app/src/main/java/com/jarvis/assistant/`.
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

## Agent safety foundation — present, not integrated

The following files have been brought into the Android source tree:

- `agent/AgentToolRegistry.kt`
- `agent/AgentAuthorizationPolicy.kt`
- `agent/OneShotApprovalGate.kt`
- `agent/AgentActionConfirmationDialog.kt`

They provide typed tool registration, risk classification, trusted one-shot approval primitives, and a reusable Compose confirmation dialog.

**Important:** The legacy dispatcher no longer trusts model-supplied `user_confirmed` values: risky screen taps are always denied, and contact calling fails closed before requesting Contacts/CALL_PHONE permissions. The trusted approval UI is still not connected to `JarvisController`, `LiveVoiceSession`, or the dispatcher. This is containment, not a completed confirmation workflow.

## CI and build status

- [x] Standard Gradle project layout restored on the feature branch.
- [x] Debug-build workflow added for pushes, pull requests, and manual dispatch.
- [x] Workflow validates expected project files before attempting the build.
- [ ] Successful clean ` :app:assembleDebug ` run confirmed.
- [ ] APK installed and tested on physical Android devices.
- [x] JVM unit tests added for Fibonacci orb geometry and included in CI.
- [ ] Unit/instrumentation test suite observed passing on CI.

The first PR workflow attempt ended before any job step ran (`runner_id=0`, no runner name, no steps). It did not provide a Gradle compilation result.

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

The multipart source ZIP parts were removed from current branch trees. Historical Git objects may remain in earlier commits; rewriting history is a separate coordinated maintenance task.
