# Mirah AI — Integration Readiness

This document separates locally observable capabilities from external-service integrations. An app launch, permission grant, or successful Android intent is not proof that a remote operation completed.

## Local capability signals

| Capability | Observable state | Does not prove |
| --- | --- | --- |
| Microphone | Android runtime permission | Microphone availability, speech input, or provider reachability |
| Notifications | Runtime permission on Android 13+ | A notification was delivered or seen |
| Accessibility | Mirah Accessibility service enabled in Android Settings | Every app exposes usable controls or permits the requested action |
| Contacts | Contacts permission state | Contact search is implemented or a contact was identified |
| Calls | Call permission state | Calling is enabled; trusted call confirmation remains unavailable |
| AI credential | Local key configured or Firebase Live selected | Provider authentication, App Check, network access, or successful response |
| Firebase Live | User-selected transport | Firebase configuration or live-session health |

## External services

### Telegram — not connected
No dedicated authenticated Telegram integration is wired into the Android agent. Opening Telegram or a URL is not equivalent to reading chats, sending messages, or managing a bot. Future work must use supported APIs, explicit account authorization, least-privilege scopes, and exact confirmation before sending or publishing.

### YouTube — not connected
No dedicated YouTube account or channel-management integration is wired. Opening YouTube does not prove a video was uploaded, a comment posted, or channel settings changed. Future work must use supported APIs and OAuth consent, with previews and confirmation for publishing or account changes.

### GitHub — not connected in the Android agent
The developer may work with the source repository through separate development tooling, but the installed Android agent has no GitHub repository-editing tool. Future in-app integration needs scoped authorization, an exact repository/change preview, and confirmation before creating commits, issues, pull requests, or changing settings.

## Safety and authorization requirements
- Never request passwords, PINs, OTPs, recovery codes, or authenticator secrets in chat.
- Do not automate banking, payments, wallets, password managers, or sensitive account flows.
- Treat login, CAPTCHA, OTP, and consent screens as user-intervention gates.
- Require visible one-time confirmation before sending, publishing, deleting, purchasing, or changing account/security settings.
- Tool acknowledgement, screen changes, and task-loop closure are not proof of success.
- Verify using an authoritative visible result or service response; otherwise report VERIFICATION_REQUIRED.
- If an integration is absent, report NOT_CONNECTED instead of imitating it with generic taps.

## Next stages
1. Define provider adapters and supported operations.
2. Add official OAuth/account connection flows.
3. Store tokens only in platform-protected storage and request minimum scopes.
4. Add typed outcomes and provider-backed verification.
5. Test authorization, cancellation, expiry, denied permissions, network failures, and duplicate-action prevention.

No Telegram, YouTube, or GitHub API integration is claimed by the current Android app.

## Local activity history

The app exposes a read-only recent activity view backed by the dispatcher's bounded 50-entry in-memory audit log. It records tool name, timestamp, and the tool-level ok flag only; it does not store typed text or key values. Entries are temporary and disappear when the app process restarts. An acknowledged tool response is not proof that the requested task succeeded.

## Final release-readiness notes (2026-12-28)
- `ExternalIntegrationCatalog`, `ExternalIntegrationManager`, and `IntegrationManagerScreen` provide truthful status views without claiming unimplemented direct OAuth/API execution.
- Firebase project config (`app/google-services.json`) is present for `org.nayagram.mirahai` (values not printed or documented); **Firebase Console setup required:** verify Play App Signing & upload SHA-1/SHA-256 fingerprints, confirm Firebase AI Logic API enablement, and verify App Check Play Integrity enforcement before production launch.
- Direct Telegram, YouTube, WhatsApp Business, and GitHub API integrations remain **not connected** until official OAuth flows, scoped tokens, previews, and explicit per-action confirmation are implemented and tested on physical devices.
- Physical-device matrix still required before public release: onboarding, permission denials, Bangla/English/Banglish chat & attachments, all 8 voices + previews, wake word (`hey mirah`), interruption/stop-speaking, mid-session Bluetooth/wired headset switching, background/foreground transitions, network drop recovery, and Accessibility confirmation dialog timing.
