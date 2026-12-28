# Mirah AI Implementation Status

Last reviewed: 2026-12-28 (branch `JMasterT`, version `1.0.2`, `versionCode = 3`)

## Latest verified repository / CI state

- Latest source commit: `bdaae6295c9769acc66796c5ea049aee470c0a17` — protects native `AudioTrack` lifetime during shutdown by detaching the track, asking a pending blocking write to unblock, and releasing the track only after its worker exits.
- **Release CI:** run [52202003615](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52202003615) completed successfully. The signed release APK/AAB workflow passed.
- **Debug CI:** run [52202003622](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52202003622) passed source ZIP validation, Android layout validation, and JVM unit tests; the debug APK build was still running at the time of this review. Do not treat the debug APK as verified until the run completes and its artifact/checksum steps pass.
- The previous commit's debug, release, and Pages workflows passed; this does not replace verification of the latest commit.

## Implemented app capabilities

- **Firebase foundation and chat:** Firebase AI Logic client, Firebase App Check initialization, bilingual streaming chat, bounded restored transcript context, local conversation history controls, attachments with bounded file reading and validation.
- **Voice:** Vosk offline wake phrase, Gemini Live WebSocket voice session, custom PCM capture/playback, eight selectable voices, Settings voice preview (short Live session with a sample line), `set_voice` tool with allow-list validation and preference persistence, chat speech input/output. Mid-conversation switching waits for the confirmation turn and PCM drain; if the drain deadline expires, queued audio is interrupted before reconnecting. Live Voice still uses the legacy user-provided Gemini API key and has not yet migrated to Firebase AI Logic Live API.
- **Wake-word assets:** bundled Vosk English model files under `app/src/main/assets/model-en-us/`; model loader copies them to app-private storage once, and Gradle keeps native model asset extensions uncompressed.
- **Audio lifecycle:** PCM playback queue, interruption handling, drain tracking, and worker-safe AudioTrack release on shutdown.
- **Privacy and safety:** opt-in local memory, sensitive-data filtering, clear/delete controls, fail-closed device-action dispatch, trusted in-app confirmation primitives, one-shot approval and argument-fingerprint checks. Do not weaken these boundaries.
- **Android packaging:** Gradle Android application module, debug and signed release workflows, APK/AAB checksums and artifacts.

## Remaining work — ordered by release risk

1. **Latest baseline CI:** run 52202003622 completed successfully for commit `bdaae6295c9769acc66796c5ea049aee470c0a17`; the follow-up voice-switch drain fix is in commit `e4967d137add533fc975590ef1d3ce307e5d3adb` and its own CI must be checked before treating it as verified.
2. **Firebase Live Voice migration:** prototype against the Firebase AI Logic Live API SDK in an isolated adapter. Preserve current custom audio UI only if SDK audio ownership can be coordinated safely; otherwise explicitly select the SDK-managed audio path. Do not remove the legacy WebSocket path until reconnect, interruption, voice selection, tool-call response, App Check, and device compatibility tests pass. The Firebase Live API SDK is Preview; track SDK/API changes.
3. **Security tests:** add executable tests for approval expiry, replay, argument tampering, cancellation, and dispatcher integration. Model-generated text or arguments must never count as trusted approval.
4. **Audio robustness:** add tests for start/stop races, interrupted writes, repeated stop, and rapid restart; test on physical devices and different Android audio implementations.
5. **Device validation:** test wake-word/microphone ownership, Bengali/English speech recognition and TTS, Firebase responses, attachment analysis, Bluetooth/speaker routing, background service notification, and low-memory behavior on physical devices.
6. **Release readiness:** verify App Check debug-token allow-listing and Play Integrity enforcement, signing-certificate fingerprints, data deletion, privacy disclosures, Vosk/dependency notices, target-SDK policy, and Play Console declarations.

## Important verification boundary

CI success proves the jobs and build tasks ran successfully; it does not prove the app has been installed or that microphones, speakers, Firebase production enforcement, Bluetooth routing, speech packs, or Android OEM behavior work on a physical phone. Those require device/console testing.
