# Consent boundary audit — recovered Android source

## Finding

The recovered Android source archive contains a consent-boundary defect:

- `ToolDeclarations.kt` exposes a model-controlled `user_confirmed` Boolean for `tap` and `call_contact`.
- `ToolDispatcher.kt` forwards that Boolean directly to `ScreenInspector.tap(...)` and `DirectTools.callContact(...)`.
- `PromptBuilder.kt` tells the model to ask first, but prompt wording is not an authorization control.
- Therefore a model-generated function call can claim consent without a trusted user-interface confirmation.

Relevant source paths in the recovered archive:

- `app/src/main/java/com/jarvis/assistant/live/ToolDeclarations.kt`
- `app/src/main/java/com/jarvis/assistant/live/PromptBuilder.kt`
- `app/src/main/java/com/jarvis/assistant/tools/ToolDispatcher.kt`
- `app/src/main/java/com/jarvis/assistant/tools/ScreenInspector.kt`
- `app/src/main/java/com/jarvis/assistant/tools/DirectTools.kt`

## Required remediation before enabling phone actions

1. Remove `user_confirmed` from every model-visible function schema.
2. Do not accept equivalent consent claims from any model arguments, prompt text, screen text, or tool response.
3. Route consequential actions through a trusted, visible Android confirmation surface that identifies the exact action and target.
4. Bind approval to one pending action, expire it, and consume it once. A confirmation for one contact or tap must not authorize another.
5. Re-check the current screen/target immediately before execution; reject stale targets.
6. Request runtime permissions only after the user has approved the exact action.
7. Until the confirmation UI is integrated and tested, fail closed for risky taps and outbound calls rather than trusting the model Boolean.

## Current branch status

`AgentAuthorizationPolicy.kt` adds a model-independent policy contract. It is a foundation only; it does **not** yet replace the legacy dispatch path in the recovered app archive. The recovered app source is not currently present as a complete Android project tree on this branch, so the legacy call sites have not been patched or build-verified here.

Do not describe the legacy consent vulnerability as fixed until the trusted Android confirmation UI is wired into the dispatcher and tests prove that model-supplied consent fields cannot authorize an action.
