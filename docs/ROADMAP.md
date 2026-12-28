# Mirah AI Roadmap and Verified Status

Last reviewed: 2026-12-28  
Active branch: `JMasterT`  
Current app version: `1.0.2` (`versionCode = 3`)

This document separates source implementation, CI evidence, and real-device verification. A green build is not proof of a working physical-device experience.

## Completed source/repository work

- [x] Android Gradle project, app module, wrapper, manifest, resources, and Vosk model assets.
- [x] Firebase AI Logic Android foundation and build-specific App Check providers.
- [x] Firebase-backed chat client and bilingual chat UI integration, conversation archive, attachment validation, and bounded context restoration.
- [x] Gemini Live WebSocket voice session, offline wake phrase, custom PCM capture/playback, persona voice selection, reconnect handling, Settings voice preview, and allow-listed `set_voice` tool.
- [x] Voice-switch reconnection now waits up to six seconds for the confirmation audio queue to drain, then interrupts remaining queued audio before reconnecting.
- [x] Fail-closed device-action dispatcher and trusted confirmation primitives; model-supplied consent is not authorization.
- [x] Local opt-in memory and user-controlled deletion controls.
- [x] Debug and signed release GitHub Actions workflows.
- [x] PCM worker-safe AudioTrack shutdown in commit `bdaae6295c9769acc66796c5ea049aee470c0a17`.

## Latest CI evidence

- [x] Release workflow run [52202003615](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52202003615) completed successfully for the latest commit.
- [ ] Debug workflow run [52202003622](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52202003622): source ZIP validation, Android layout validation, and JVM unit tests passed; debug APK build was still in progress at review time. Confirm final build, checksum, and artifact upload before marking complete.
- [ ] Install and test the latest APK on physical Android devices.

## Next engineering priorities

1. Complete and verify the latest debug APK CI run and artifact.
2. Prototype Firebase AI Logic Live API in a separate adapter; it is Preview. Keep the existing WebSocket fallback until end-to-end parity is demonstrated.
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

- Latest debug build and artifact verification.
- Firebase Live Voice migration decision and full device-level test coverage (or an explicit decision to retain the legacy voice path).
- End-to-end security tests for trusted approval.
- Physical-device validation across supported Android versions and audio routes.
- Firebase App Check / Play Integrity production verification.
- Privacy, licensing, and Play Console compliance review.
