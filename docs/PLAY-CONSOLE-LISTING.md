# Mirah AI — Google Play Console Upload Guide

**Package:** `org.nayagram.mirahai`
**Current source version:** `1.5.0` (`versionCode = 16`)
**Target SDK:** `36`
**Minimum SDK:** `26`

## Store listing details

- **App name:** Mirah AI
- **Category:** Productivity
- **Contains ads:** No
- **Privacy Policy:** https://nayagramplatform.github.io/Jarvis/privacy-policy.html
- **Data Deletion:** https://nayagramplatform.github.io/Jarvis/data-deletion.html
- **Support email:** support.nayagram@gmail.com

## Feature claims that match the current source

- Bengali and English AI text chat.
- Image, screenshot, PDF and text-file attachment analysis, subject to file validation and model support.
- Gemini Live voice conversations with eight selectable voices and voice preview.
- Three assistant personas: MIRAH, MAYA and AZIR.
- Local chat history and opt-in local memory.
- Optional user-enabled Android Phone Control with trusted confirmation for consequential actions.
- Local wake-word detection using the bundled Vosk English model. The Mirah-branded phrase update must pass real-device testing before claiming reliable wake-word support.

## Do not claim as available yet

The current source does not implement direct Telegram message sending, YouTube account/content management, or GitHub repository editing. Opening an installed app or URL is not a completed integration. Add these claims only after the relevant integration exists, has appropriate permissions, and passes end-to-end tests.

## Data safety preparation

The app sends user-submitted chat prompts and selected attachments to Google AI services to generate responses. Live Voice sends microphone audio to Google's Live endpoint when the user starts a live voice session. Disclose the relevant data types, purposes, and service providers accurately in the Data safety form. Confirm the exact Firebase App Check/Play Integrity telemetry behavior against the current Firebase configuration before final submission.

Do not state that no data is transmitted: AI functionality requires sending the content the user submits to the AI provider. Explain that local chat history and optional memory notes are stored on-device.

## Accessibility declaration

If Play Console asks about AccessibilityService, disclose that Phone Control is optional and requires the user to enable it manually in Android Settings. Describe the exact screen-reading and device-control behavior, the user benefit, the confirmation step for consequential actions, and the blocked sensitive-app categories. Do not imply that the feature is enabled by default.

## Release verification

- Debug workflow for source HEAD `811251d`: [run 52211498959](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52211498959) — successful, including unit tests and debug APK artifact.
- Signed release workflow for source HEAD `811251d`: [run 52211498913](https://github.com/NayaGramPlatform/Jarvis/actions/runs/52211498913) — signed APK/AAB build and signature checks successful.
- Release artifact: `mirah-ai-release-v1.5.0` (workflow artifact; not a published GitHub Release).

Before uploading, download the artifact from the release workflow and inspect the AAB and APK locally. Then install from an internal testing track and complete physical-device tests. Add the Play App Signing certificate fingerprints to Firebase App Check only after Play Console provides them.

## Visual assets still required

- [x] 512×512 PNG app icon (`docs/assets/mirah-ai-icon-512.png`).
- 1024×500 PNG feature graphic.
- At least two genuine phone screenshots, ideally Home, Chat and Settings/Privacy.

## v1.6.2 (`versionCode = 19`) — Hands-Free Voice Actions & Activity Status Fix
- **Hands-Free Everyday Actions & Drafts**: In Smart Hands-Free Mode (default), opening apps (`open_app`), searching, media controls, settings, alarm, flashlight, message composer drafts (`prepare_message`), and comment clipboard drafts (`prepare_comment`) run directly on spoken voice command without blocking popup dialogs.
- **Safety Preserved**: Live phone calls (`call_contact`), payments, transfers, deletes, orders, and unknown tools always require explicit confirmation; users can enable Strict Mode anytime in Security Center.
- **One-Time Policy Migration (`JarvisPreferences`)**: Ensures existing upgraded installs switch out of stuck legacy Strict Mode defaults automatically.
- **Activity Panel Status Fix (`ToolDispatcher.kt`)**: `VERIFICATION_REQUIRED` intents (like opening YouTube) now display as calm `Info — dispatched — check screen` instead of scary red `Failed — verification required`.
