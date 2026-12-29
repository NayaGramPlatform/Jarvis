# Mirah AI Roadmap and Verified Status

Last reviewed: 2026-12-28  
Active branch: `JMasterT`  
Current app version: `1.0.8` (`versionCode = 10`)

Base source HEAD before final audit: `1a5ab583befefb084cbf5654a012fe0344009504` (previous source `30796e69fd803e3f35e6343f07d0e37d4f53d37e`)

This document separates source implementation, CI evidence, and real-device verification. A green workflow is not proof of a signed release or a working physical-device experience.

## Completed source/repository work

- [x] Android Gradle project, app module, wrapper, manifest, resources, and Vosk model assets.
- [x] Firebase AI Logic Android foundation and build-specific App Check providers.
- [x] Firebase-backed chat client and bilingual chat UI integration, conversation archive, attachment validation, and bounded context restoration.
- [x] Gemini Live WebSocket voice session, offline wake phrase, custom PCM capture/playback, persona voice selection, reconnect handling, Settings voice preview, and allow-listed `set_voice` tool.
- [x] Voice-name validation centralized against the eight built-in voices, with JVM unit tests.
- [x] Voice-switch reconnection waits up to six seconds for the confirmation audio queue to drain, then interrupts remaining queued audio before reconnecting.
- [x] Live Voice tool-call responses are sent only to the originating WebSocket; stale tool coroutines cannot mutate the replacement session's busy indicator.
- [x] Fail-closed device-action dispatcher and trusted confirmation primitives; model-supplied consent is not authorization.
- [x] Local opt-in memory and user-controlled deletion controls.
- [x] Debug and signed-release GitHub Actions workflows.
- [x] PCM worker-safe AudioTrack shutdown in commit `bdaae6295c9769acc66796c5ea049aee470c0a17`.

## Latest CI evidence

- [x] Android Debug Build [run 52276060035](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52276060035) passed for HEAD `30796e69fd803e3f35e6343f07d0e37d4f53d37e`, including JVM tests, APK build, checksum, and artifact upload.
- [x] Mirah AI Release [run 52276060098](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52276060098): signed APK/AAB build, signature verification, and artifact upload steps passed. Workflow runner cleanup was still in progress at last review.
- [ ] GitHub Release publishing was skipped by the workflow; the signed outputs are workflow artifacts, not a published GitHub Release.
- [ ] Install and test the latest APK on physical Android devices.
- [x] Clear pending trusted approvals when the voice session finishes (commit `30796e69fd803e3f35e6343f07d0e37d4f53d37e`); Debug CI passed, but hardware behavior still needs device testing.

- [x] Final engineering audit fixes: fail-closed main-thread guard on approval waiter, non-outside-dismissable confirmation dialog, aligned `Hey Mirah` / `Mirah AI` wake-word and Accessibility disclosure copy, initial foreground-service notification state fix, direct Battery Optimization settings intent, 48dp minimum touch targets on `BatteryExemptionOverlay`, improved `VoicePickerScreen` touch targets/error contrast/TalkBack labels, and expanded `ApprovalWaiterRegistryTest` concurrency tests.
- [ ] Add dynamic `AudioDeviceCallback` routing in `AudioSessionRouter` for mid-session Bluetooth/wired headset plug/unplug events (verified on physical hardware).
- [ ] Verify Firebase App Check Play Integrity tokens using Play App Signing SHA-256 fingerprints in Firebase Console.
- [ ] Complete Play Console Accessibility API, Foreground Service (Microphone), `CALL_PHONE`, Data Safety, and release listing reviews before production rollout.

## Next engineering priorities

1. Complete and verify Debug CI for the current source HEAD.
2. Prototype Firebase AI Logic Live API in a separate adapter; verify current Preview/API support and keep the existing WebSocket fallback until end-to-end parity is demonstrated.
3. Verify microphone ownership and audio routing across wake-word, live conversation, interruptions, Bluetooth, speaker, and session shutdown.
4. Expand tests for approval replay, expiry, tampering, cancellation, and dispatcher integration.
5. Test Firebase App Check / Play Integrity on real debug and Play-installed release builds.
6. Audit privacy disclosures, data deletion, logs, third-party model/dependency notices, and Play Console declarations.

## Safety and consent invariants

- Model proposals, tool arguments, spoken acknowledgements, and generated summaries are never trusted user authorization.
- Consequential device actions remain blocked unless the trusted in-app confirmation path explicitly approves the exact action and target.
- Never automate banking, payment, wallet, authenticator, or password-manager flows; never enter passwords, PINs, card security codes, or identity numbers.
- Accessibility and screen capture remain optional, disclosed, and permission-gated.

## Release blockers

- Current-HEAD debug build and artifact verification.
- Firebase Live Voice migration decision and full device-level test coverage (or an explicit decision to retain the legacy voice path).
- End-to-end security tests for trusted approval.
- Physical-device validation across supported Android versions and audio routes.
- Firebase App Check / Play Integrity production verification.
- Privacy, licensing, and Play Console compliance review.
