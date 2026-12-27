# Jarvis Roadmap

For the full implementation ledger, verified evidence, acceptance criteria, and prioritized remaining work, see [IMPLEMENTATION-STATUS.md](IMPLEMENTATION-STATUS.md).

This roadmap distinguishes committed code from planned work. A checked item means the corresponding source or documentation is present; it does not imply runtime integration or a successful build.

## Phase 1 — Source recovery and safe baseline
- [ ] Restore the original Android project from the three-part source archive.
- [ ] Identify the app package, Gradle/AGP/Kotlin versions, min/target SDK, and dependencies.
- [ ] Review permissions, network calls, data storage, and privacy behavior.
- [ ] Remove local machine configuration and any embedded secrets.
- [ ] Confirm third-party asset and dependency licenses.

## Phase 2 — Android agent foundation
- [x] Document Android-first architecture inspired by Open Skydive and ITACHI.
- [x] Add a Kotlin allow-listed tool registry with validation, confirmation gates, cancellation propagation, safe failure results, and unmodifiable argument snapshots.
- [x] Make validator, confirmation-provider, and tool-execution exceptions fail closed without exposing internal exception details.
- [x] Snapshot each registered tool's ID, description, and confirmation policy so dynamic tool metadata cannot weaken the registry gate.
- [x] Wrap copied tool arguments in an unmodifiable JVM map so validator/confirmation code cannot alter values between validation and execution.
- [x] Document the required registry test matrix and safety invariants.
- [ ] Implement and run executable unit tests in the restored project's actual test framework.
- [ ] Map existing Gemini Live voice/session classes to the agent router.
- [ ] Connect model-proposed tool calls to the registry; the model must never execute Android actions directly.
- [ ] Add user-controlled task and conversation history storage.
- [ ] Add a user-started MediaProjection screen-understanding flow with visible capture status and a stop control.
- [ ] Keep Accessibility optional, disclosed, tightly scoped, and policy-reviewed.

## Phase 3 — Reproducible Android build
- [ ] Restore and verify Gradle wrapper and Android project structure.
- [ ] Run a clean debug build from a fresh checkout.
- [x] Harden the manual build workflow with read-only repository permissions and checkout credentials disabled; restored source remains in the isolated runner workspace. Add a dedicated validator-test job and a `validation_only` dispatch input so the Python suite can run without attempting Android source restoration or Gradle.
- [x] Repair the workflow definition and add APK SHA-256 plus build metadata to successful build artifacts.
- [x] Move ZIP validation into a reusable Python script and add 28 standard-library unit tests for valid extraction, traversal/absolute/backslash/drive paths, embedded NUL names, symlinks, duplicate/case-colliding paths, file/directory conflicts, compressed archive-size limits (including rejection before destination creation), total uncompressed-size limits, directory entries carrying file data, clean extraction destinations, and fail-before-extract behavior.
- [ ] Validate the workflow with a successful runner after Actions quota is available; restore/build the Android project before adding automatic push/PR triggers.
- [ ] Publish test APKs as workflow artifacts or GitHub Releases only after a successful build.

## Phase 4 — Quality and reliability
- [ ] Add automated tests and Android lint where practical.
- [ ] Add dependency and secret checks.
- [ ] Test microphone, audio routing, foreground-service behavior, and permission denial states across supported Android versions.
- [ ] Test on multiple physical devices and document known limitations.

## Phase 5 — Release readiness
- [ ] Define versionName and versionCode policy.
- [ ] Configure signing through protected GitHub Actions secrets only.
- [ ] Review privacy policy and store disclosures.
- [ ] Complete device testing before any public release.

## Current verified state
- The architecture document, AgentToolRegistry.kt, and registry test-plan document are committed on feature/android-agent-foundation.
- The registry is a standalone foundation; it is not yet wired into Gemini Live or Android UI.
- Registry validation, confirmation, and execution now share a fail-closed exception boundary; coroutine cancellation is still rethrown.
- Registered tool metadata is captured once at registry construction, preventing a dynamic spec getter from changing a tool's ID or confirmation policy after registration.
- Tool arguments are copied into an unmodifiable JVM map before validation; this prevents mutation between validation, confirmation, and execution. The corresponding executable test is specified but not yet run.
- The test plan is documentation only; no executable registry tests have been run.
- The repository's main branch currently contains the three source archive parts, while the Android source tree has not yet been restored.
- The manual Actions workflow uses read-only repository permissions and disables persisted checkout credentials. Before joining the preserved archive, it verifies each of the three source parts against the pinned Git blob object ID as well as its expected byte size. It checks out the preserved source archive from main into a temporary path, validates part numbering and exact recorded sizes before joining, extracts into RUNNER_TEMP, and removes only the temporary secondary checkout. Restored source is copied only into the runner workspace; the workflow never pushes extracted source or deletes the main-branch archive.
- The workflow now emits a SHA-256 checksum and build metadata alongside a successful debug APK artifact; this has been verified in the committed workflow source, not by a completed build.
- Source restoration now checks that multipart ZIP pieces are two-digit numbered and contiguous before joining. ZIP extraction checks archive integrity and rejects unsafe paths, embedded NUL names, symbolic links, encrypted entries, duplicate/case-colliding paths, file/directory conflicts, unsupported special files, excessive entry counts, oversized files, and suspicious compression ratios. It also enforces a 256 MiB compressed archive limit, rejects directory entries carrying file data, and refuses symbolic-link or non-empty extraction destinations. Twenty-eight standard-library tests are committed in a dedicated prerequisite workflow job, with a validation-only dispatch mode; they have not yet executed on a provisioned runner. The embedded-NUL ZIP test was separately verified against Python's ZipInfo behavior; an actual repository archive join/extraction/build has not yet been run.
- Earlier Actions runs failed before job steps started. No successful APK build has been verified.

## Not yet confirmed
The exact AI provider capabilities, supported languages, voice behavior, minimum Android version, test framework, and existing permission model must be confirmed by inspecting the restored source.