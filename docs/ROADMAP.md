# Jarvis Roadmap

This roadmap is an initial planning document. Items are not claims that the functionality already exists.

## Phase 1 — Source review and safe baseline
- [ ] Upload and inspect the original Android source.
- [ ] Identify the app package, Gradle/AGP/Kotlin versions, min/target SDK, and dependencies.
- [ ] Review permissions, network calls, data storage, and privacy behavior.
- [ ] Remove local machine configuration and any embedded secrets.
- [ ] Confirm third-party asset and dependency licenses.

## Phase 2 — Android agent foundation (inspired by desktop projects)\n- [ ] Map existing voice/session classes to the proposed Android agent architecture.\n- [ ] Add a typed, allow-listed Kotlin tool registry with argument validation and user confirmation.\n- [ ] Add user-controlled task and conversation history storage.\n- [ ] Add a user-started MediaProjection screen-understanding flow with visible capture status.\n- [ ] Keep Accessibility optional, disclosed, tightly scoped, and policy-reviewed.\n- [ ] Preserve original Jarvis branding; audit exact licenses before reusing any third-party code or assets.\n\n## Phase 3 — Reproducible Android build
- [ ] Add a Gradle wrapper if missing.
- [ ] Add a GitHub Actions debug-build workflow.
- [ ] Verify a clean build from a fresh checkout.
- [ ] Publish test APKs as workflow artifacts or GitHub Releases.

## Phase 4 — Quality and reliability
- [ ] Add automated tests where practical.
- [ ] Add lint and dependency checks.
- [ ] Test microphone and audio behavior across supported Android versions.
- [ ] Document permission prompts, failure states, and offline behavior.

## Phase 5 — Release readiness
- [ ] Define versionName and versionCode policy.
- [ ] Configure signing through protected GitHub Actions secrets only.
- [ ] Review privacy policy and store disclosures.
- [ ] Complete device testing before any public release.

## Not yet confirmed
The exact AI provider, supported languages, voice features, accessibility behavior, and minimum Android version must be determined from the source code and project owner requirements.
