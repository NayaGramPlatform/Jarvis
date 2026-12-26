# Jarvis Roadmap

This roadmap is an initial planning document. Items are not claims that the functionality already exists.

## Phase 1 — Source review and safe baseline
- [ ] Upload and inspect the original Android source.
- [ ] Identify the app package, Gradle/AGP/Kotlin versions, min/target SDK, and dependencies.
- [ ] Review permissions, network calls, data storage, and privacy behavior.
- [ ] Remove local machine configuration and any embedded secrets.
- [ ] Confirm third-party asset and dependency licenses.

## Phase 2 — Reproducible Android build
- [ ] Add a Gradle wrapper if missing.
- [ ] Add a GitHub Actions debug-build workflow.
- [ ] Verify a clean build from a fresh checkout.
- [ ] Publish test APKs as workflow artifacts or GitHub Releases.

## Phase 3 — Quality and reliability
- [ ] Add automated tests where practical.
- [ ] Add lint and dependency checks.
- [ ] Test microphone and audio behavior across supported Android versions.
- [ ] Document permission prompts, failure states, and offline behavior.

## Phase 4 — Release readiness
- [ ] Define versionName and versionCode policy.
- [ ] Configure signing through protected GitHub Actions secrets only.
- [ ] Review privacy policy and store disclosures.
- [ ] Complete device testing before any public release.

## Not yet confirmed
The exact AI provider, supported languages, voice features, accessibility behavior, and minimum Android version must be determined from the source code and project owner requirements.
