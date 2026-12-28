# Mirah AI Implementation Status

Last reviewed: 2026-12-28  
Active branch: `JMasterT`  
Current source version: `1.0.3` (`versionCode = 4`)  
Package: `org.nayagram.mirahai`

## Latest source and CI evidence

- Current source HEAD: `30796e69fd803e3f35e6343f07d0e37d4f53d37e` (branch `JMasterT`).
- Android Debug Build [run 52276060035](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52276060035) completed successfully for HEAD `30796e69fd803e3f35e6343f07d0e37d4f53d37e`. JVM tests, Debug APK build, checksum generation, and artifact upload passed.
- Mirah AI Release [run 52276060098](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52276060098): signed APK/AAB build, signature verification, artifact preparation, artifact upload, and temporary-keystore cleanup steps completed successfully. At last review, the workflow was still finishing its runner cleanup; final run conclusion had not yet been reported.
- GitHub Release publishing was skipped by the workflow; signed APK/AAB were uploaded as workflow artifacts, not published as a GitHub Release.
- Commit `30796e69fd803e3f35e6343f07d0e37d4f53d37e` also clears any pending approval when the voice session finishes, so the dispatcher does not wait until the approval TTL after session shutdown.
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
