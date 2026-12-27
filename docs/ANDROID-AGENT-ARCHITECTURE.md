# Android Agent Architecture

This document defines how Jarvis can adopt useful ideas from Open Skydive and ITACHI while remaining a native, permission-based Android application. It is an implementation plan, not a claim that these modules are already present.

## Design principles

- Keep the Android app native: Kotlin, Jetpack Compose, Android services and platform APIs.
- Treat the referenced desktop projects as design/architecture inspiration, not drop-in Android dependencies.
- Make every device action visible, user-initiated and permission-scoped.
- Ask for confirmation before consequential actions (calls, sending messages, deleting or sharing data, changing device settings).
- Never silently monitor screens or microphone input. Show persistent listening/capture status and an immediate stop control.
- Keep provider credentials out of source control and logs. Explain when audio, text or images leave the device.

## Capability map

| Capability | Inspiration | Android implementation direction |
|---|---|---|
| Voice-first assistant | Open Skydive, ITACHI | Existing Gemini Live client; explicit listening state, push-to-talk and clear stop control |
| Screen understanding | Open Skydive | User-started MediaProjection capture with Android consent prompt; process only the selected capture session |
| Tool/agent orchestration | Open Skydive MCP concepts | A small typed Kotlin tool registry with allow-listed tools, argument validation and per-tool permission checks |
| Personal task workspace | ITACHI | Compose task/reminder UI with local storage and explicit user-created items |
| App/device actions | Both desktop agents | Android intents and supported APIs first; optional Accessibility only for a clearly disclosed, user-enabled feature |
| Conversation continuity | ITACHI | User-controlled conversation history with clear, export and delete controls |
| Provider flexibility | ITACHI | Provider interface so Gemini can remain the initial implementation and other compatible providers can be added later |

## Suggested module boundaries

- `assistant-core`: conversation state, tool contracts, routing and confirmation policy; no Android UI dependencies.
- `assistant-voice`: microphone lifecycle, audio routing, speech session state and foreground-service integration.
- `assistant-tools`: allow-listed Android actions (open app via intent, create reminder, start a user-approved capture session).
- `assistant-screen`: MediaProjection consent flow, capture lifecycle and on-device image preparation.
- `assistant-data`: encrypted preferences, conversation/task persistence and user-controlled deletion.
- `app`: Compose screens, onboarding, settings, permission explanations and status indicators.

These are proposed boundaries. Before creating modules, inspect the supplied source tree and preserve working code rather than duplicating existing classes.

## Tool execution contract

Each tool should declare:
1. A stable tool ID and human-readable purpose.
2. A typed argument schema and strict validation.
3. Required Android permission or platform capability.
4. Whether the action is reversible or consequential.
5. A user confirmation requirement. Confirmation may be omitted only for strictly read-only, local, non-consequential operations; changes to data, communications, sharing, purchases, deletion, and external-service actions always require confirmation.
6. A visible result/error message.

The model may propose a tool call, but the app—not the model—must enforce the allow-list, validate arguments, check permission state and obtain confirmation. Reject unknown tools and malformed arguments.

## Android platform constraints

- Use Android intents and public APIs wherever possible.
- Microphone use in the background must follow foreground-service and current Android version restrictions; show the required persistent notification.
- Screen capture must begin through the system MediaProjection consent flow and stop when the user ends the session.
- Accessibility is optional and sensitive. Do not use it as a general-purpose hidden automation channel. Avoid password, payment, banking and authentication screens; disclose exact behavior and provide a clear disable path.
- Do not promise desktop-level control of other apps: Android sandboxing and platform policy limit what an ordinary app can do.

## Privacy and safety gates

- No hidden recording, screen scraping or remote control.
- No transmission of screen/audio content without a clear user-started session and disclosure of the destination provider.
- Confirm calls, messages, file changes, purchases, deletion and external sharing before execution.
- Never log API keys, raw microphone audio, private screen text or contact data.
- Provide controls to pause listening, stop capture, revoke integrations and delete stored history.

## Reference projects and licensing

- Open Skydive: https://github.com/Anil-matcha/open-skydive
- ITACHI: https://github.com/techgptoffical/ITACHI

Both repositories describe MIT-licensed code, but licensing must be checked at the exact file/dependency level before copying code. ITACHI's README separately notes that its project name and eye design are not covered by the MIT license. Prefer independent Jarvis branding and original UI assets. Preserve required copyright and license notices for any code that is actually reused.

## Implementation order

1. Restore and inspect the complete Jarvis Android source tree.
2. Map current classes to the module boundaries above; document what already works.
3. Add a typed tool registry and confirmation layer without changing the existing voice path.
4. Add user-controlled task/history storage.
5. Add an explicit MediaProjection screen-understanding flow.
6. Add optional, tightly scoped Accessibility integration only after policy and disclosure review.
7. Build, test on multiple Android versions/devices, and complete privacy/license review.
