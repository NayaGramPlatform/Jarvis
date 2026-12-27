# Jarvis Roadmap and Verified Status

Last reviewed: 2026-12-27

This roadmap distinguishes repository changes from features that have passed build, test, or device verification.

## Completed source/repository work

- [x] Restore the Android Gradle project at repository root.
- [x] Set `JMasterT` as the default branch and merge the Android project-layout restoration.
- [x] Include the Gradle wrapper, app module, manifest, resources, Kotlin sources, and Vosk model assets.
- [x] Exclude machine-specific `local.properties` and the hard-coded local AAPT2 override.
- [x] Add Agent Core authorization primitives, one-shot approval gate, and a reusable confirmation dialog.
- [x] Add architecture, registry test-plan, and consent-boundary audit documentation.
- [x] Add reusable source ZIP validation code and 28 standard-library tests.
- [x] Configure the Android workflow to run on pushes and pull requests targeting `JMasterT`, with validator tests before Android unit tests and debug APK build.
- [x] Keep workflow permissions read-only and disable persisted checkout credentials.

## Verification still required

- [ ] Observe the Python validator test job pass on a provisioned GitHub runner.
- [ ] Observe `:app:testDebugUnitTest` pass on GitHub Actions.
- [ ] Complete a clean `:app:assembleDebug` build and verify APK checksum/artifact.
- [ ] Install and test on physical Android devices and supported Android versions.
- [ ] Integrate trusted one-shot approval end-to-end with the live tool dispatcher and prove model-supplied consent cannot authorize actions.
- [ ] Add executable tests for AgentToolRegistry, approval replay/tampering/expiry, cancellation, and dispatcher integration.
- [ ] Review Vosk model and dependency licences/notices.
- [ ] Complete privacy/data-flow, Accessibility disclosure, and Play policy review.

## Agent capability roadmap

1. Connect Gemini Live tool proposals to the allow-listed AgentToolRegistry. The model may propose an action but must never authorize or execute it directly.
2. Implement harmless read-only local tools first, with strict argument validation and visible results.
3. Integrate consequential actions only after trusted confirmation is connected and tested; require exact-action/target binding, expiry, one-time consumption, and permission checks.
4. Add user-started MediaProjection only with Android system consent, persistent visible capture status, and a clear stop action.
5. Keep Accessibility optional, disclosed, scoped, and disabled until the user explicitly enables it.
6. Add user-controlled task/history storage with clear and delete controls.

## Release blockers

- Successful clean CI build and device validation.
- End-to-end trusted confirmation and executable security tests.
- Review of API-key handling, provider data transmission, logs, and listening/recording indicators.
- Third-party model/dependency licensing and notices.
- Privacy policy, accurate store disclosures, versioning, protected signing, and release checklist.

## Branch hygiene

The repository default branch is `JMasterT`. The old feature branches may contain historical commits and should not be wholesale merged where they diverge from the current default branch. Only reviewed, missing changes should be transferred.
