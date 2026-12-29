# Mirah AI Implementation Status

Last reviewed: 2026-12-28  
Active branch: `JMasterT`  
Current source version: `1.0.8` (`versionCode = 10`)  
Package: `org.nayagram.mirahai`

## Latest source and CI evidence

- Base HEAD before final audit: `1a5ab583befefb084cbf5654a012fe0344009504` (source commit `30796e69fd803e3f35e6343f07d0e37d4f53d37e`).
- Previous Android Debug Build [run 52276060035](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52276060035) passed for `30796e69fd803e3f35e6343f07d0e37d4f53d37e`.
- Previous Mirah AI Release [run 52276060098](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52276060098) built and verified signed APK/AAB as workflow artifacts (no GitHub Release published).
- Final engineering audit adds: fail-closed main-thread guard in `JarvisController.requestAndConsumeTrustedApproval()`, non-outside-dismissable `AgentActionConfirmationDialog`, aligned `Hey Mirah` / `Mirah AI` wake-word and Accessibility disclosure copy, initial foreground notification task-state preservation, direct `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` intent, 48dp minimum touch targets on `BatteryExemptionOverlay`, improved `VoicePickerScreen` touch target/error contrast/TalkBack labels, and expanded `ApprovalWaiterRegistryTest` concurrency/idempotency tests.
- Local source checks run in audit environment: `.github/scripts` Python validator tests (`28/28 OK`) and Android project layout check (`OK`). Gradle JVM tests and Debug/Release APK builds run via GitHub Actions CI for the new commit.
- CI does not replace physical-device testing, Firebase Console verification, or Play Console review.

## Implemented capabilities

- Firebase AI Logic foundation and bilingual Bengali/English text chat.
- Local conversation history, attachment picker and validation for supported image, PDF and text formats.
- Gemini Live WebSocket voice, custom PCM capture/playback, eight selectable voices, voice preview, voice switching and reconnect handling.
- Local Vosk wake-word detection aligned to Mirah (`hey mirah`, `ok mirah`, `mirah`) across grammar, foreground notification, and battery prompt copy; physical-device recognition must still be tested.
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

## Verification matrix

| Area | Status |
| --- | --- |
| Trusted approval gate, waiter registry, main-thread guard | Implemented · Automated-test verified (pure JVM tests) · CI verified |
| Bangla / English / Banglish chat & prompt language matching | Implemented · Automated-test verified (`ChatConversationLogicTest`, `PromptBuilderTest`) · CI verified |
| Live Voice states (`DISCONNECTED`, `CONNECTING`, `LISTENING`, `THINKING`, `SPEAKING`, `ERROR`) & `stopSpeaking()` | Implemented · Automated-test verified (`LiveVoiceStatePolicyTest`) · CI verified · Physical-device audio testing pending |
| `AudioSessionRouter` Bluetooth / wired headset mid-session switch | Source-reviewed (routes on `acquire()`; dynamic `AudioDeviceCallback` not added yet) · Requires physical-device testing |
| Firebase App Check (`Debug` vs `Play Integrity` build-type separation) | Implemented in `src/debug` & `src/release` · Source-reviewed · Requires Firebase Console verification with release SHA fingerprints |
| External Integration Manager (`WhatsApp`, `Telegram`, `YouTube`, `GitHub`) | Catalog & manager UI implemented · Automated-test verified · Direct external APIs remain not connected |
| Google Play Store release readiness | Requires physical-device testing + Firebase Console verification + Play Console declarations & review |

## Sensitive Android permissions review (`AndroidManifest.xml`)

| Permission | Why required | Feature using it | Avoidable? | When denied | Play Console declaration / disclosure |
| --- | --- | --- | --- | --- | --- |
| `INTERNET` | Connect to Gemini Live / Firebase AI Logic | Live Voice & AI Chat | No | Requests fail with network/auth error message | Data safety disclosures required |
| `RECORD_AUDIO` | Capture microphone audio for Live Voice & on-device Vosk wake word | Live Voice, Wake Word | No (for voice) | Voice session & wake word refused with clear prompt; text chat remains usable | Data safety + in-app runtime rationale |
| `MODIFY_AUDIO_SETTINGS` | Configure communication mode & speaker/headset routing for AEC | Live Voice (`AudioSessionRouter`) | No (for duplex AEC) | Not a runtime prompt; normal permission | Standard declaration |
| `WAKE_LOCK` | Keep CPU active while screen-off wake word is enabled | `JarvisForegroundService` | Avoidable if wake word disabled | Only acquired when wake-word service is running | Monitor battery/vitals impact |
| `POST_NOTIFICATIONS` | Display ongoing foreground-service notification (Android 13+) | `JarvisForegroundService` | Avoidable if wake word disabled | Service runs without visible notification on Android 13+ restrictions | Runtime prompt |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MICROPHONE` | Run microphone wake-word service visibly in background | `JarvisForegroundService` | Avoidable if wake word disabled | Cannot keep background mic active | Play Console Foreground Service (Microphone) declaration required |
| `READ_CONTACTS` | Resolve contact names when user asks to place a call | `DirectTools.callContact` | Optional | Call-by-name fails gracefully and requests permission | Data safety (local lookup only; no contact upload) |
| `CALL_PHONE` | Place confirmed phone call | `DirectTools.callContact` | Optional (alternative: `ACTION_DIAL`) | Call is blocked; user informed | Play Console permission justification required; review `ACTION_DIAL` option if restricted |
| `BIND_ACCESSIBILITY_SERVICE` (`JarvisAccessibilityService`) | Optional screen reading & gestures for phone control | Phone Control | Optional (disabled by default) | Phone-control tools fail closed | **High-sensitivity:** Prominent disclosure + Accessibility API declaration video required |
