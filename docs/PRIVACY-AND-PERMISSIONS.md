# Jarvis Privacy and Permissions Review

This document describes the permissions and data flows found in the supplied source snapshot. It is a review aid, not a claim that the app has completed a privacy or security audit.

## Declared Android permissions

| Permission | Purpose indicated by source | Required safeguard |
|---|---|---|
| INTERNET | Gemini Live network connection | Explain when audio and text are sent to Google's Generative Language service. |
| RECORD_AUDIO | Voice input and wake-word listening | Request at runtime; show a clear listening state and provide an obvious stop control. |
| MODIFY_AUDIO_SETTINGS | Audio routing and playback | Explain audio behavior in app settings. |
| WAKE_LOCK | Keep wake-word processing active | Use only while the user explicitly enables the feature; release reliably. |
| POST_NOTIFICATIONS | Foreground-service notification | Explain why the persistent notification is shown. |
| FOREGROUND_SERVICE / FOREGROUND_SERVICE_MICROPHONE | User-visible microphone foreground service | Start only through a user-initiated flow and follow Android restrictions. |
| READ_CONTACTS | Resolve a contact selected for a call | Request only when contact calling is invoked; do not upload contacts. |
| CALL_PHONE | Place a phone call | Require trusted, explicit confirmation immediately before calling. |

## Accessibility service

The manifest declares an AccessibilityService with window-content retrieval and gesture capability. This is highly sensitive access.

Before any public release:
- Explain exactly what screen content is read and which actions can be performed.
- Keep the service disabled until the user explicitly enables it in Android Settings.
- Provide a prominent in-app status and clear instructions to disable it.
- Do not inspect password, payment, banking, authentication, or other sensitive screens.
- Do not capture or transmit screen content unless the user has clearly initiated the relevant feature and understands the data flow.
- Require a trusted confirmation for consequential actions; a model prompt or model-generated argument is not user consent.
- Verify Google Play Accessibility API policy eligibility and disclosure requirements before publishing.

## API key handling

The supplied source stores the Gemini API key using AndroidX EncryptedSharedPreferences backed by Android Keystore. This is local at-rest protection; it does not make a client-side API key impossible to extract from a compromised device. Provide key deletion, avoid logging keys, and consider provider-side restrictions and quotas.

## Audio and AI data

The Gemini Live client sends microphone audio to the configured Google Generative Language endpoint. Document this plainly in the app and privacy policy, including provider processing and retention terms. Do not describe this as fully offline or local AI. The Vosk wake-word model is on-device, but that does not make Gemini Live processing offline.

## Open security issue

The current legacy dispatcher exposes a model-controlled `user_confirmed` argument for consequential screen taps and contact calls. Prompt instructions asking the model to request consent are not a security boundary. Until the app shows a trusted confirmation UI, binds approval to the exact action and target, consumes it once, and tests the flow, these actions must not be treated as safely authorized.

## Release gate

Do not publish until a complete data-flow review, permission review, privacy policy, trusted-action confirmation, dependency/model licence review, and device testing are complete.
