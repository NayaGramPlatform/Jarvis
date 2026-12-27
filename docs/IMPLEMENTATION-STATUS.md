# Jarvis Implementation Status

Last reviewed: 2026-12-27

This document is the project status ledger. A source file being committed is not proof that the feature runs on Android. Status labels below distinguish code present, local checks, and work still blocked by source recovery.

## Current snapshot

| Area | Status | Evidence / next gate |
|---|---|---|
| Android source archive | Present on `main` as three numbered ZIP parts | Must join and restore the original project; the three tracked pieces are 18,874,368 bytes, 18,874,368 bytes, and 3,545,040 bytes respectively. The workflow verifies each part against its pinned Git blob object ID before joining. A local recovered copy of the inner archive passed ZIP CRC validation; its Gradle/AGP/Kotlin configuration was inspected. This local inspection does not restore the tree to this branch or prove a build. Do not delete the only recovery copy until a verified build and backup exist. |
| Android project tree | Not restored on the feature branch | Restore Gradle wrapper, app module, manifest, Kotlin sources, resources, and assets from the archive. |
| Build workflow | Committed; manual-only; read-only token | Checkout credentials are disabled and restored source remains in runner workspace. YAML/workflow has not completed a successful GitHub Actions run. Runner/quota availability is unresolved. |
| ZIP restoration guard | Reusable validator and 28 unit tests committed | A dedicated `validator-tests` job runs independently; `workflow_dispatch` supports `validation_only=true` to run tests without starting the Android build. The build job depends on that test job. Tests have not yet been executed by a provisioned runner; local archive CRC validation has passed, but workflow-based restore/build remains unverified. |
| Agent tool registry | Standalone Kotlin source committed | Not yet compiled in the original Android project and not connected to the UI or Gemini Live. |
| Registry tests | Test plan documented only | A standalone Kotlin/JVM smoke harness passed for the one-shot gate; no executable Kotlin tests are yet integrated into the Android project's test source set. |
| Gemini Live / voice | Existing implementation not yet mapped | Restore source, inspect the real client/session/service classes, then integrate without replacing working voice behavior. |
| Android actions | Architecture only | No production Android tool implementations are verified. Use explicit permissions, allow-lists, and confirmation for consequential actions. |
| Screen understanding | Architecture only | MediaProjection consent, visible capture state, stop control, and lifecycle handling remain unimplemented/unverified. |
| Accessibility | Architecture only | Optional, clearly disclosed, user-enabled, narrowly scoped, and policy-reviewed; not implemented. |
| Conversation/task history | Planned | Define local storage, retention, export, and user-controlled deletion after source review. |
| APK / release | Not verified | No successful debug APK, checksum artifact, signed release, or Play-ready AAB has been verified. |
| Device compatibility | Not tested | Requires physical-device tests across supported Android versions and audio/permission states. |

## Work already committed

- Android-first architecture and platform/privacy boundaries.
- Kotlin allow-list registry with validation, confirmation, cancellation propagation, fail-closed exception handling, frozen tool metadata, and unmodifiable argument snapshots.
- Registry test plan with rejection, confirmation, cancellation, exception, and argument immutability cases.
- Manual Android build workflow with multipart ordering checks, a reusable Python ZIP validator, 28 unit tests in a dedicated prerequisite job with a validation-only dispatch mode, read-only repository permissions, disabled persisted checkout credentials, and APK checksum/build metadata steps.
- Roadmap and pull request updated to distinguish committed source from unverified runtime behavior.
- Added a reusable Compose Approve/Cancel dialog component and hardened the one-shot approval gate with unmodifiable argument snapshots and overflow-checked expiry arithmetic. These remain standalone and are not wired to the recovered app's live dispatcher.
- A standalone Kotlin/JVM smoke harness passed checks for exact-action approval, replay rejection, missing approval, argument tampering, expiry, invalid TTL, overflow safety, and immutable returned arguments. This is not an Android/Gradle build or a project-integrated unit test.
- Recovered local source archive passed `zipfile.testzip()` and Gradle metadata was inspected: AGP 8.7.2, Kotlin 2.0.20, Gradle 8.9, compileSdk 35, minSdk 26, targetSdk 34. Android SDK/Gradle build execution is still unavailable in this environment.
- The ZIP validator rejects unsafe/non-canonical paths, duplicate and case-colliding paths, file/directory parent conflicts, special files, encrypted entries, excessive compressed archive size (256 MiB), total uncompressed size, per-file size, and compression ratios before extraction. It also rejects directory entries carrying file data and refuses symbolic-link or non-empty extraction destinations.
- The committed Python test suite now has 28 cases covering valid extraction, path attacks, duplicate/case collisions, file/directory conflicts, symlink entries and destinations, archive/file/ratio limits, empty archives, embedded NUL member names, encrypted-entry flags, corrupt CRCs, total uncompressed-size limits, FIFO/special-file rejection, inconsistent directory metadata, compressed archive-size limits (including rejection before destination creation), directory entries carrying file data, and fail-before-extract behavior. Tests are wired to run immediately after checkout, but have not yet run on a provisioned GitHub runner.

## Priority order

### P0 — Recover the original Android project
1. Confirm all expected multipart pieces exist and their sizes are plausible.
2. Confirm the three tracked pieces remain complete (00: 18,874,368 bytes; 01: 18,874,368 bytes; 02: 3,545,040 bytes), then join in numeric order and validate the resulting ZIP.
3. Extract into a clean workspace and inspect the full file tree.
4. Identify package name, Gradle wrapper, AGP/Kotlin versions, min/target SDK, dependencies, existing tests, and assets.
5. Check for secrets, machine-specific paths, duplicate/unused files, and license obligations.
6. Preserve an untouched recovery copy before modifying the project.

**Acceptance:** the original project tree is restored, inspected, and can be built from a clean checkout or the exact remaining build errors are documented.

### P1 — Establish a reproducible build
1. Run Gradle wrapper validation and a clean debug build.
2. Fix only errors demonstrated by the build output.
3. Add lint and dependency/secret checks where compatible with the original project.
4. Run the archive-validator unit tests before restoring source; store APK, SHA-256, and build metadata as workflow artifacts.
5. Keep automatic triggers disabled until a successful manual run is repeatable.

**Acceptance:** successful clean debug build with downloadable APK and matching checksum.

### P2 — Test and integrate Agent Core
1. Add executable unit tests using the restored project's actual test framework.
2. Test unknown IDs, invalid args, confirmation denied/approved, cancellation, exception handling, metadata freezing, and immutable argument snapshots.
3. Map Gemini Live tool-call events to the registry.
4. Ensure model output is only a proposal; app-side validation, permission checks, and confirmation remain authoritative.

**Acceptance:** tests pass and a controlled, harmless demo tool completes end-to-end without bypassing confirmation rules.

### P3 — Android capabilities
1. Implement only narrowly scoped Android intents/platform APIs supported by the app's target SDK.
2. Add permission explanation and denial/revocation handling.
3. Implement MediaProjection only after explicit system consent, with persistent visible state and a stop action.
4. Keep Accessibility optional and separate; do not use it for hidden monitoring or sensitive screens.
5. Add user-controlled task/history storage with clear, export, and delete controls.

**Acceptance:** each capability has an explicit permission lifecycle, visible status, failure handling, and tests.

### P4 — Quality and release
1. Test microphone, audio routing, foreground service, notification, network loss, and permission denial.
2. Test on multiple physical devices and Android versions.
3. Review privacy disclosures, data flow, provider transmission, licensing, and store requirements.
4. Define versionName/versionCode and protected signing.
5. Produce a signed release only after all release checks pass.

**Acceptance:** reproducible release build, completed device matrix, privacy/license review, and release artifacts.

## Important constraints

- Do not invent or replace the original Android app structure before inspecting the archive.
- Do not claim Gemini integration, Android automation, tests, APK, or AAB are complete until each is executed and verified.
- Keep the multipart source archive as the recovery copy; do not delete it until a second verified backup exists and a clean build succeeds.
- Consequential actions must require explicit user confirmation.
- Microphone and screen capture must be user-started, visible, and stoppable.
- Keep provider credentials out of source control, build logs, and user-facing diagnostics.
