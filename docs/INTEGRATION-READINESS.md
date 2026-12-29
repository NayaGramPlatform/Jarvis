# Mirah AI — Integration Readiness (v1.3.0)

This document distinguishes locally verified capabilities from components requiring physical-device validation or manual external configuration.

## Component Readiness Matrix

| Component | State | Verification / Notes |
| --- | --- | --- |
| Android Debug & Release Build | Ready | Compiled & tested via GitHub Actions (`compileDebugKotlin`, `testDebugUnitTest`, Debug/Release APKs) |
| Canonical Identity & Storytelling | Automated-test verified | Shared across `PromptBuilder` (Live Voice) and `FirebaseGeminiClient` (Chat); `PcmPlayer` queue expanded to 30s |
| Profile & AI Skills/Habits Box | Automated-test verified | Persisted locally; guarded against sensitive secrets; injected into both Voice and Chat prompts |
| 3D Neural Brain + Live Feed | Source-reviewed & CI verified | Displays real `LiveVoiceState`, memory count, skills status, and `ToolDispatcher` audit log |
| API Vault & Keystore | Source-reviewed & CI verified | Requires user's Gemini key or configured `google-services.json` to test live provider responses |
| PIN / Biometric / Auto-Relock | Automated-test verified (PIN) | `BiometricPrompt` & timeout lifecycle require physical-device testing |
| Home Widget & Quick Settings Tile | Source-reviewed & CI verified | Registered in `AndroidManifest.xml`; API 34+ `PendingIntent` safe; launcher placement requires physical-device testing |
| Notification Controls | Source-reviewed & CI verified | `Open`, `Pause`, `Resume`, `Stop` actions wired to `JarvisForegroundService` |
| Robotic Sound Engine | Automated-test verified | 18 cues across 4 categories; live-voice audio-focus guard prevents disrupting Gemini Live / Bluetooth |
| Accessibility Action Execution | Automated-test verified (guards) | Live third-party app automation (YouTube, WhatsApp, Settings) depends on device UI and requires physical-device testing |

## External Service Accounts (Not Connected)
- **Telegram / YouTube / GitHub in-app OAuth**: Not connected; no fake success responses are emitted.
- **Firebase AI Logic**: Requires project `google-services.json` and App Check setup before live calls succeed.
- **Release Publishing**: No Play Store rollout or GitHub Release is triggered by Phase 3.
