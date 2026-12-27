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

Machine-specific `local.properties` is excluded. The multipart source ZIP is retained as a temporary recovery backup and is not consumed by the normal build workflow.

## Existing app source

The restored source includes:
- Jetpack Compose home/settings screens and animated orb.
- Gemini Live WebSocket client and function declarations.
- Microphone capture, PCM playback, audio routing, and chime.
- Vosk model loader and wake-word engine.
- Foreground microphone service and optional Accessibility service.
- Direct tools for device operations.

These source files have not yet been confirmed by a successful clean Android build on CI or a device test.

## Agent safety foundation — present, not integrated

The following files have been brought into the Android source tree:

- `agent/AgentToolRegistry.kt`
- `agent/AgentAuthorizationPolicy.kt`
- `agent/OneShotApprovalGate.kt`
- `agent/AgentActionConfirmationDialog.kt`

They provide typed tool registration, risk classification, trusted one-shot approval primitives, and a reusable Compose confirmation dialog.

**Important:** The legacy `tools/ToolDispatcher.kt` still reads model-supplied `user_confirmed` values for `tap` and `call_contact`. The new foundation is not connected to `JarvisController`, `LiveVoiceSession`, or the legacy dispatcher. This is an open security issue, not a completed fix.

## CI and build status

- [x] Standard Gradle project layout restored on the feature branch.
- [x] Debug-build workflow added for pushes, pull requests, and manual dispatch.
- [x] Workflow validates expected project files before attempting the build.
- [ ] Successful clean ` :app:assembleDebug ` run confirmed.
- [ ] APK installed and tested on physical Android devices.
- [ ] Unit/instrumentation tests integrated into the Android project.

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

## Backup deletion policy

Do not remove the multipart source archive until:
- a clean build from a fresh checkout succeeds;
- the resulting APK is verified;
- a second independent backup is confirmed.

The archive is a recovery asset, not a runtime dependency.
