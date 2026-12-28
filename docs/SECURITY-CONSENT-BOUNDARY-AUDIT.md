# Consent boundary audit — recovered Android source

## Finding

The recovered Android source archive contains a consent-boundary defect:

- `ToolDeclarations.kt` exposes a model-controlled `user_confirmed` Boolean for `tap` and `call_contact`.
- `ToolDispatcher.kt` forwards that Boolean directly to `ScreenInspector.tap(...)` and `DirectTools.callContact(...)`.
- `PromptBuilder.kt` tells the model to ask first, but prompt wording is not an authorization control.
- Therefore a model-generated function call can claim consent without a trusted user-interface confirmation.

Relevant source paths in the recovered archive:

- `app/src/main/java/org/nayagram/mirahai/live/ToolDeclarations.kt`
- `app/src/main/java/org/nayagram/mirahai/live/PromptBuilder.kt`
- `app/src/main/java/org/nayagram/mirahai/tools/ToolDispatcher.kt`
- `app/src/main/java/org/nayagram/mirahai/tools/ScreenInspector.kt`
- `app/src/main/java/org/nayagram/mirahai/tools/DirectTools.kt`

## Required remediation before enabling phone actions

1. Remove `user_confirmed` from every model-visible function schema.
2. Do not accept equivalent consent claims from any model arguments, prompt text, screen text, or tool response.
3. Route consequential actions through a trusted, visible Android confirmation surface that identifies the exact action and target.
4. Bind approval to one pending action, expire it, and consume it once. A confirmation for one contact or tap must not authorize another.
5. Re-check the current screen/target immediately before execution; reject stale targets.
6. Request runtime permissions only after the user has approved the exact action.
7. Until the confirmation UI is integrated and tested, fail closed for risky taps and outbound calls rather than trusting the model Boolean.

## New approval-gate foundation

`OneShotApprovalGate.kt` has now been added to the feature branch. It:

- snapshots the exact tool ID and argument map;
- permits only the trusted app/UI layer to mark a pending approval as approved;
- expires approvals after 30 seconds by default (maximum two minutes);
- consumes an approval once and rejects replay, expiry, or argument/tool mismatch;
- keeps approval IDs out of model arguments by contract.

This is still a standalone foundation. Its trusted UI callback is not yet wired into `MainActivity`, `JarvisController`, `LiveVoiceSession`, or the legacy `ToolDispatcher`.

## Current branch status

`AgentAuthorizationPolicy.kt` and `OneShotApprovalGate.kt` are model-independent security foundations. They do **not** yet replace the legacy dispatch path in the recovered app archive. The recovered app source is not currently present as a complete Android project tree on this branch, so the legacy call sites have not been patched or build-verified here.

Do not describe the legacy consent vulnerability as fixed until the trusted Android confirmation UI is wired into the dispatcher and tests prove that model-supplied consent fields cannot authorize an action.


## Visible confirmation UI component

`AgentActionConfirmationDialog.kt` adds a reusable Compose dialog with explicit Approve and Cancel actions. It displays the exact human-readable action description supplied by the app layer and dismisses through the cancellation callback.

The dialog is committed as a standalone component. It is **not yet connected** to the live tool-dispatch path; the app-level state holder must stage the request, show the dialog, call `approveFromTrustedUi` only from the Approve button callback, then consume the one-shot approval before executing. The Cancel and system-dismiss callbacks must clear the pending request. No risky action should execute while this wiring is incomplete.


## One-shot gate hardening update

The gate now copies staged and consumed argument maps into unmodifiable snapshots and uses overflow-checked expiry arithmetic. A blank approval ID is rejected. This reduces accidental mutation and invalid-expiry edge cases in the standalone approval primitive.

Verification status: source committed; GitHub file read-back and content review are the available checks in this environment. No Kotlin unit test or Android build has been executed. The gate is still not wired into the legacy dispatcher, so this does not close the original model-controlled-consent issue.


## Local standalone Kotlin smoke check (2026-12-27)

A standalone Kotlin/JVM smoke harness was compiled with the locally available Kotlin compiler and exercised the current approval-gate behavior: exact-action approval, replay rejection, missing-approval rejection, argument-tampering rejection, expiry, invalid TTL, overflow-safe expiry, and unmodifiable returned arguments. The harness passed.

Scope limitation: this was an isolated JVM smoke check, not the Android/Gradle project build and not an executable test committed to the Android test source set. It does not establish UI/dispatcher integration. The complete Android project is still absent from the feature branch, and no APK has been built.


## Current branch correction (2026-12-28)

The historical findings above describe an earlier recovered-source state and are superseded by the current `JMasterT` implementation. The trusted approval path is now wired through the app:

- `JarvisController` owns the `OneShotApprovalGate`, publishes the pending request as a `StateFlow`, and exposes approve/cancel callbacks.
- `MainActivity` observes the pending request and displays `AgentActionConfirmationDialog`; the dialog's Approve, Cancel, and dismiss callbacks route to the controller.
- `ToolDispatcher` receives a trusted verifier from `JarvisController`. `ToolDispatchGuard` fails closed if the verifier is absent, throws, or denies.
- The controller waits for the trusted UI decision, then consumes the one-shot approval against the exact tool call. Timeout, interruption, cancellation, and task shutdown cancel the pending approval.
- Approval state transitions and consumption/cancellation are serialized by the controller's shared lock. The gate itself synchronizes its entry operations and rejects replay or mismatched tool/arguments.

Recent verification:
- `9767035` added concurrent gate tests; Android Debug Build #259 and Release #144 passed for that commit.
- `8d86780` and `245c522` added controller lifecycle synchronization fixes.
- Current HEAD `245c522`: Android Debug Build #261 and signed Mirah AI Release #146 both passed, including signed APK/AAB signature verification and artifact upload.

Remaining limitation: the gate has dedicated JVM tests, but the Android-context-bound controller lifecycle does not yet have a focused controller-level unit test suite. Physical-device testing of the confirmation dialog and cancellation timing remains outstanding. The approval UI is integrated in source and CI-verified; this does not mean the full phone-control experience has been validated on hardware.


## Voice-session shutdown cleanup (2026-12-28)

Commit `30796e69fd803e3f35e6343f07d0e37d4f53d37e` calls `clearActionApproval()` when the voice session finishes. This releases a pending approval waiter instead of leaving the dispatcher blocked until the approval TTL expires. The existing `ApprovalWaiterRegistry` clear behavior is covered by its JVM tests, and the Debug workflow for this commit passed. The Android-bound controller lifecycle and actual dialog/session timing still require physical-device validation; no controller-level test suite or device test is claimed here.

## Final Engineering & Lifecycle Audit (2026-12-28)

Base HEAD inspected: `1a5ab583befefb084cbf5654a012fe0344009504` (branch `JMasterT`).

### Verified invariants (source-reviewed & JVM-tested where noted)
- **No main-thread deadlock:** Added an explicit fail-closed `Looper.myLooper() == Looper.getMainLooper()` check in `JarvisController.requestAndConsumeTrustedApproval()` before invoking `CountDownLatch.await()`.
- **Dialog accidental-dismiss protection:** `AgentActionConfirmationDialog` now sets `DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false)` so accidental taps outside the dialog cannot silently cancel or lose context.
- **No stale approval replay / blocked waiters:** `ApprovalWaiterRegistryTest` expanded with blank-ID rejection, repeated `complete`/`clearIfCurrent` idempotency, and 40-iteration concurrent `replace`/`complete`/`clear` stress verification.
- **Accessibility disclosure accuracy:** Updated `AccessibilityExplainerView` from stale `"Jarvis"` text to `"Mirah AI"` so the prominent disclosure matches `@string/app_name` shown in Android Settings.
- **Wake-word notification consistency:** Updated `JarvisForegroundService` and `MainActivity` battery prompt copy from `"Hey Jarvis"` to `"Hey Mirah"`, and avoided `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (permission is intentionally omitted from `AndroidManifest.xml`).
- **Build-type App Check separation:** Confirmed `src/debug/.../MirahAppCheck.kt` installs `DebugAppCheckProviderFactory` (asserts `isDebuggable`) and `src/release/.../MirahAppCheck.kt` installs `PlayIntegrityAppCheckProviderFactory` (asserts `!isDebuggable`).
- **Remaining manual/external requirements:** Firebase Console SHA-256 fingerprint registration & App Check enforcement, Play Console declarations (`AccessibilityService`, `FOREGROUND_SERVICE_MICROPHONE`, `CALL_PHONE`, Data Safety), and physical-device end-to-end validation.
