# Mirah AI Implementation Status

Last reviewed: 2026-12-28  
Active branch: `JMasterT`  
Current source version: `1.0.3` (`versionCode = 4`)  
Package: `org.nayagram.mirahai`

## Latest source and CI evidence

- Current source HEAD before this audit: `811251d2cc96475fe215f549cb404e56a18790e2`.
- Debug workflow [52211498959](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52211498959) completed successfully for that HEAD. JVM unit tests, debug APK build, checksum generation, and artifact upload all passed.
- Release workflow [52211498913](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52211498913) completed successfully for that HEAD. Keystore decode/verification, signed release APK/AAB build, signature verification, and artifact upload passed. GitHub Release publishing was skipped because the workflow was not asked to publish a release.
- The release artifact is `mirah-ai-release-v1.0.3`; this is a workflow artifact, not a published GitHub Release.
- CI does not replace installation and real-device testing.

## Implemented capabilities

- Firebase AI Logic foundation and bilingual Bengali/English text chat.
- Local conversation history, attachment picker and validation for supported image, PDF and text formats.
- Gemini Live WebSocket voice, custom PCM capture/playback, eight selectable voices, voice preview, voice switching and reconnect handling.
- Local Vosk wake-word detection. The wake phrase is being aligned to the Mirah brand in this audit; physical-device recognition must still be tested.
- Three selectable assistant personas: MIRAH, MAYA and AZIR, with distinct personality prompts and default voices.
- Optional local memory with opt-in controls and deletion.
- Optional Android Phone Control using AccessibilityService, disabled until the user enables it in Android Settings. Consequential actions require trusted in-app approval and sensitive apps are blocked.
- GitHub Actions debug and signed-release build workflows.

## Not currently implemented as direct integrations

The current tool registry contains Android screen/device actions, app/URL opening, media and volume controls, flashlight, alarms, timers and voice selection. It does not contain dedicated Telegram message-sending, YouTube account/content-management, or GitHub repository-editing integrations. The app may open installed apps or URLs, but that is not the same as completing actions inside those services. Do not advertise direct integrations until implemented and verified.

## Remaining release work

1. Install the current release APK on physical devices and test onboarding, Bengali/English chat, attachments, all eight voices, wake-word behavior, Bluetooth/speaker routing, interruption and reconnect.
2. Verify Firebase App Check and Play Integrity with the Play-installed build and correct signing-certificate fingerprints.
3. Complete the Play Console Data safety, Content rating, target audience, Accessibility API declaration, and app access forms based on actual behavior.
4. Confirm privacy policy, data deletion instructions, support contact, third-party notices and listing text all match the shipped app.
5. Capture genuine phone screenshots and prepare the 512×512 app icon and 1024×500 feature graphic.
6. Keep the Firebase AI Logic Live API migration isolated until Preview limitations and end-to-end device parity are resolved.

## Safety and consent invariants

- Model output is never user consent.
- Consequential actions require trusted in-app approval for the exact action and target.
- Sensitive apps and high-risk account/payment flows remain blocked.
- Accessibility and microphone features remain permission-gated and user-controlled.
