# Jarvis Roadmap and Verified Status

This roadmap separates repository work from features that have been built, tested, or released. A checked-in source file is not proof of a working device feature.

## Phase 1 — Source recovery and baseline

- [x] Recover the original Android source snapshot.
- [x] Identify application ID, Gradle/AGP/Kotlin versions, SDK levels, and dependencies.
- [x] Restore the standard Gradle multi-module directory layout on the project-layout branch.
- [x] Remove committed machine-specific `local.properties` from that branch.
- [x] Remove the hard-coded local AAPT2 path from Gradle properties.
- [ ] Complete secret and data-flow review.
- [ ] Confirm Vosk model and all third-party asset licences.

## Phase 2 — Reproducible Android build

- [x] Include the Gradle wrapper.
- [x] Add a read-only GitHub Actions debug-build workflow.
- [ ] Confirm a successful clean CI build from the restored project layout.
- [ ] Verify the generated APK on supported Android devices.
- [ ] Publish signed release builds only through a separately reviewed release process.

## Phase 3 — Security and reliability

- [ ] Replace model-supplied `user_confirmed` flags with trusted, visible, one-shot in-app confirmation bound to the exact action and target.
- [ ] Request sensitive runtime permissions only after the user approves the exact operation.
- [ ] Revalidate the active screen and target immediately before consequential Accessibility actions.
- [ ] Add executable unit/instrumentation tests for the action authorization boundary and tool dispatcher.
- [ ] Review network requests, API-key handling, local storage, and audit logging.
- [ ] Test microphone, wake-word, audio routing, lifecycle, and failure states across supported Android versions.
- [ ] Review Accessibility disclosure and applicable platform policy requirements.

## Phase 4 — Release readiness

- [ ] Define versionName/versionCode policy.
- [ ] Add a privacy policy and accurate store data-safety disclosures.
- [ ] Configure signing through protected release secrets; never commit keystores.
- [ ] Complete dependency and model licence notices.
- [ ] Complete security review and device testing before public distribution.

## Current limitations

- The project-layout restoration is proposed in PR #2; it is not yet on `main`.
- The Android Gradle build has not yet been confirmed successful.
- The legacy tool-dispatch consent path is not yet safe for consequential actions because the model can provide the `user_confirmed` argument.
- The standalone Agent Core/one-shot approval work is not present in this main-branch source tree and is not integrated with the legacy dispatcher.
- The six PDF prompt documents have not yet been added to the repository.
