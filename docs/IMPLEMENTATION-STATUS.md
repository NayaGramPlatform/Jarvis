# Mirah AI Implementation Status

Last reviewed: 2026-12-28 (branch `JMasterT`, version `1.0.2`, `versionCode = 3`)

## Latest repository and CI state

- Latest source commit: `c9605e14e9407b046a85ddae562feec902a92bd6` — binds Live Voice tool-call responses to the WebSocket session that issued them, preventing stale tool results from being sent to a replacement session.
- Voice-name validation and preview drain-timeout handling are implemented in the immediately preceding commits; focused JVM tests cover the built-in voice allow-list.
- **Debug CI:** the latest observed debug run for commit `a1ec9d95b5e2f1c616df3922bc66db3d5d044d31` was still pending and had not exposed job results. A new source commit has since been pushed, so verify the run for the current HEAD before treating the code as build-verified.
- **Release workflow:** run [52205326726](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52205326726) reported workflow success for `a1ec9d95`, but the keystore decode, APK/AAB build, signature verification, and artifact upload steps were skipped because this was not a release-tag run. This is not evidence of a signed release build.
- **Pages:** run [52205325461](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52205325461) completed successfully for `a1ec9d95`.

## Implemented app capabilities

- **Firebase foundation and chat:** Firebase AI Logic client, Firebase App Check initialization, bilingual streaming chat, bounded restored transcript context, local conversation history controls, attachments with bounded file reading and validation.
- **Voice:** Vosk offline wake phrase, Gemini Live WebSocket voice session, custom PCM capture/playback, eight selectable voices, Settings voice preview, `set_voice` tool with allow-list validation and preference persistence. Mid-conversation switching waits for the confirmation turn and PCM drain; if the drain deadline expires, queued audio is interrupted before reconnecting. Tool-call results are now bound to their originating Live socket. Live Voice still uses the legacy user-provided Gemini API key and has not migrated to Firebase AI Logic Live API.
- **Wake-word assets:** bundled Vosk English model files under `app/src/main/assets/model-en-us/`; model loader copies them to app-private storage once, and Gradle keeps native model asset extensions uncompressed.
- **Audio lifecycle:** PCM playback queue, interruption handling, drain tracking, and worker-safe AudioTrack release on shutdown.
- **Privacy and safety:** opt-in local memory, sensitive-data filtering, clear/delete controls, fail-closed device-action dispatch, trusted in-app confirmation primitives, one-shot approval and argument-fingerprint checks. Do not weaken these boundaries.
- **Android packaging:** Gradle Android application module, debug and signed-release workflows, APK/AAB checksum and artifact steps.

## Remaining work — ordered by release risk

1. Verify Debug CI for the current source HEAD; inspect logs and artifact/checksum output before claiming a successful build.
2. **Firebase Live Voice migration:** prototype against Firebase AI Logic Live API in an isolated adapter. Preserve the current WebSocket path until reconnect, interruption, voice selection, tool-call response, App Check, and device compatibility tests pass. Confirm current SDK/model availability and Preview limitations before migration.
3. **Security tests:** add executable tests for approval expiry, replay, argument tampering, cancellation, and dispatcher integration. Model-generated text or arguments must never count as trusted approval.
4. **Audio robustness:** add tests for start/stop races, interrupted writes, repeated stop, and rapid restart; test on physical devices and different Android audio implementations.
5. **Device validation:** test wake-word/microphone ownership, Bengali/English speech recognition and TTS, Firebase responses, attachment analysis, Bluetooth/speaker routing, background service notification, and low-memory behavior on physical devices.
6. **Release readiness:** verify App Check debug-token allow-listing and Play Integrity enforcement, signing-certificate fingerprints, data deletion, privacy disclosures, Vosk/dependency notices, target-SDK policy, and Play Console declarations.

## Important verification boundary

CI success proves only that the reported jobs and build tasks ran successfully. It does not prove the app has been installed or that microphones, speakers, Firebase production enforcement, Bluetooth routing, speech packs, or Android OEM behavior work on a physical phone. A release workflow can be green while tag-only signing/build steps are skipped; inspect step-level results.
