# Mirah AI — WhatsApp Integration Plan

## Current status

**WhatsApp is not currently integrated as an authenticated service in the Android agent.** The current app can only use ordinary Android app launching and screen inspection where Android and WhatsApp expose accessible UI. Opening WhatsApp is not proof that a message was sent, a chat was read, or an account action completed.

Do not describe generic taps as a WhatsApp API integration.

## Supported integration boundary

| Capability | Planned support | Requirements |
| --- | --- | --- |
| Open WhatsApp | Local app launch when installed | Android launcher availability |
| Navigate visible UI | Best-effort accessibility assistance | User-enabled accessibility service; current screen inspection |
| Read private chats automatically | Not promised | No unsupported scraping or hidden data extraction |
| Send personal WhatsApp messages through an official API | Not generally available as a personal-account operation | Do not claim this capability |
| Business messaging | Potential future provider adapter | Official WhatsApp Business Platform eligibility, business setup, approved authorization, applicable recipient consent and policy requirements |
| Verify delivery/read status | Only when the authorized provider exposes a trustworthy status | Provider response/webhook; otherwise report VERIFICATION_REQUIRED |

## Design requirements before implementation

1. Create a WhatsAppProvider adapter only after an eligible official provider and supported use case are confirmed.
2. Keep personal WhatsApp app navigation separate from WhatsApp Business Platform messaging.
3. Never request or store a user's WhatsApp password, PIN, OTP, recovery code, or session cookie.
4. Let the user complete authentication and consent in the official provider flow.
5. Request the minimum provider permissions and store tokens only in platform-protected storage.
6. Show recipient, destination, and complete message content in a confirmation preview before any external message is sent.
7. Require a fresh, one-time user confirmation for each send or other consequential action. A prior login or earlier approval is not blanket permission.
8. Prevent duplicate sends with a task-scoped idempotency key. Never blindly retry a send after an ambiguous network timeout.
9. Use provider response/webhook evidence to distinguish SUCCESS, FAILED, NEEDS_USER_INPUT, and VERIFICATION_REQUIRED.
10. If the integration is unavailable, say NOT_CONNECTED; do not pretend the action happened.

## Proposed provider contract

The future adapter should expose only explicit, typed operations, for example:

- connectionStatus()
- listSupportedCapabilities()
- previewBusinessMessage(recipient, message)
- sendBusinessMessage(approvedPreviewId, oneTimeApproval)
- getMessageStatus(providerMessageId)

The provider implementation must validate authorization server-side. The Android client must not contain long-lived provider secrets.

## Acceptance tests

- Not connected: every provider operation returns NOT_CONNECTED without opening a fake success path.
- Missing or expired authorization: return NEEDS_USER_INPUT; do not ask for credentials in chat.
- User cancels confirmation: no provider request is sent.
- Recipient or message changes after preview: invalidate the preview and require a new confirmation.
- Timeout after dispatch: return VERIFICATION_REQUIRED; do not automatically resend.
- Provider rejects request: return FAILED with a safe, user-readable reason.
- Provider confirms acceptance: report only the exact state supported by the provider; do not equate acceptance with delivery or read.
- Duplicate tool call: do not send the same consequential action twice.

## Wider assistant direction

The same adapter pattern should be used for Telegram, YouTube, GitHub, and other external services: official authorization, least privilege, explicit capability discovery, preview, one-time confirmation, provider-backed verification, and honest unavailable states. Local Android controls remain separate from external account integrations.