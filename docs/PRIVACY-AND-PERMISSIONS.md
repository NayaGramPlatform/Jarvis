# Jarvis Privacy and Permissions Review

This document describes permissions declared in the supplied source snapshot. It is a review aid, not a claim that every permission is currently required or that the app has completed a privacy/security audit.

## Declared Android permissions

| Permission | Purpose indicated by source | User-facing safeguard required |
|---|---|---|
| INTERNET | Gemini Live network connection | Explain when audio/text is sent to the selected AI provider. |
| RECORD_AUDIO | Voice input and wake-word listening | Request at runtime; show a clear listening state and provide an obvious stop control. |
| MODIFY_AUDIO_SETTINGS | Audio routing and playback | Explain audio behavior in app settings. |
| WAKE_LOCK | Keep wake-word processing active | Use only while the user explicitly enables the feature; release reliably. |
| POST_NOTIFICATIONS | Foreground-service notification | Explain why the persistent notification is shown. |
| FOREGROUND_SERVICE / FOREGROUND_SERVICE_MICROPHONE | User-visible microphone foreground service | Start only from a user-initiated flow and follow current Android restrictions. |
| READ_CONTACTS | Resolve a contact selected for a call | Request only when the user invokes contact calling; do not upload contacts. |
| CALL_PHONE | Place a call after confirmation | Require explicit confirmation immediately before calling. |

## Accessibility service

The manifest declares an AccessibilityService with window-content retrieval and gesture capability. This is highly sensitive access.

Before any public release:
- Explain exactly what screen content is read and which actions can be performed.
- Keep the service disabled until the user explicitly enables it in Android Settings.
- Provide a prominent in-app status and one-tap instructions to disable it.
- Do not inspect password, payment, banking, authentication, or other sensitive screens.
- Do not capture or transmit screen content unless the user has clearly initiated the relevant feature and understands the data flow.
- Ensure every consequential action is confirmed by the user.
- Verify Google Play Accessibility API policy eligibility and disclosure requirements before publishing.

## API key handling

The supplied source stores the Gemini API key using AndroidX EncryptedSharedPreferences backed by Android Keystore. This is local at-rest protection; it does not make a client-side API key impossible to extract from a compromised device. Provide key deletion, avoid logging keys, and consider provider-side restrictions and quotas.

## Audio and AI data

The Gemini Live client sends microphone audio to the configured Google Generative Language endpoint. Document this plainly in the app and privacy policy, including provider processing and retention terms. Do not describe this as fully offline or local AI.

## Release gate

Do not publish until a complete data-flow review, permission review, privacy policy, dependency/license review, and device testing are complete.
