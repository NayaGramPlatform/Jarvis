# Mirah AI (Project Jarvis) — Roadmap

Current version: `1.5.0` (`versionCode = 16`)

## Completed in Phase 1 (`v1.1.0`, `versionCode = 12`)
- Canonical identity shared across Voice and Chat prompts.
- Structured action execution guardrails (`OneShotApprovalGate`, `ToolDispatchGuard`, `ActionDeduplicationLedger`, `ResultVerifier`).
- 4 illustrated Mirah AI themes, holographic HUD, 3D orbital button, and robotic sound foundation.

## Completed in Phase 2 + Phase 3 (`v1.3.0`, `versionCode = 14`)
- **All Characters & Full Storytelling**: `MIRAH AI` placed first with `mirah_logo`, distinct `AZ`/`MY` emblems for `AZIR AI`/`MAYA AI`, full-length storytelling prompt rules across Voice & Chat, and `PcmPlayer` buffer expanded from 2 seconds to 30 seconds.
- **Profile, Identity & AI Skills Box**: User name, alias, greeting, and sensitive-data-guarded AI Skill & Habits box injected into both Chat and Live Voice.
- **3D Neural Brain & Live System Panel**: Dual-hemisphere 3D brain paired with live voice state, memory count, skills status, and real `ToolDispatcher` action feed.
- **Security Center & API Vault**: PBKDF2-HMAC-SHA256 salted PIN hashing, `BiometricPrompt` integration, AES-256-GCM Keystore vault, auto-relock timeout, and safe Hands-Free Voice Send policy (payments/transfers/deletes/calls remain strictly protected).
- **Home Control & Audio Polish**: Home Screen Widget, API 34+ Quick Settings Tile, ongoing notification controls (`Open`/`Pause`/`Resume`/`Stop`), drag-and-drop dashboard customization, 17 categorized robotic cues with mute/category toggles, and live-voice audio-focus protection.
- **Audit & Documentation**: Refreshed `IMPLEMENTATION-STATUS.md`, `ROADMAP.md`, `SECURITY-CONSENT-BOUNDARY-AUDIT.md`, and `INTEGRATION-READINESS.md`.

## Upcoming (Post-Phase 3 Validation & Optional Future Work)
1. Physical-device QA pass on Android 11+ (voice storytelling length, Bluetooth audio focus, biometric unlock, launcher widget, Quick Settings tile, real app Accessibility flows).
2. Play Console Accessibility & User Data disclosure verification prior to any store rollout.
3. Optional character logo artwork for `AZIR AI` and `MAYA AI` when provided.
4. Official least-privilege OAuth adapters if Telegram / YouTube / GitHub account actions are requested later.

## Phase 7 — Complete Platform Audit, Light-Mode Redesign & Security Hardening (`v1.6.0`, `versionCode = 17`)
- **Sensitive Screen Hardening (`FLAG_SECURE`)**: `MainActivity.kt` dynamically enables `WindowManager.LayoutParams.FLAG_SECURE` whenever `API_VAULT`, `API_KEY`, `SECURITY_CENTER`, or an active lock overlay is shown, blocking screenshots and Recents thumbnail leaks.
- **Widget Lock Guard**: Launching Voice via the Home Screen Widget or Quick Settings Tile no longer starts a live session while App Lock is active.
- **PIN Brute-Force Cooldown**: `AppLockOverlay.kt` enforces a 30-second cooldown after 5 consecutive failed PIN attempts.
- **Light-Mode Redesign Completed Across All 4 Remaining Dark Screens**: Rebuilt `ApiVaultScreen.kt`, `SecurityCenterScreen.kt`, `AppLockOverlay.kt`, and `DashboardCustomizeScreen.kt` on `LocalJarvisPalette` + `MirahGlassBackground` + `MirahGlassCard` + `MirahSwitch` so default Light Mode has zero unintended dark slabs.
- **Light-Mode Splash System Bars**: Fixed `forceDarkSystemBars = false` in `MainActivity.kt` so status bar icons remain dark and legible on the bright Light-Mode splash overlay.
- **Typography Floor (`>= 11.sp`)**: Eliminated every `9.sp`/`10.sp` label across `IntegrationManagerScreen.kt`, `RecentActivityScreen.kt`, `VoicePickerScreen.kt`, `NeuralBrainScreen.kt`, and `Jarvis3DButton.kt`.
- **Chat Code Block Copy**: Added a working **Copy** button with `"Copied ✓"` feedback on every `MarkdownBlock.CodeBlock` in `FirebaseChatScreen.kt`.

## Phase 8 — Stability, Root-Cause Bug Fixes & Deep Testing (`v1.6.1`, `versionCode = 18`)
- **Action Deduplication (`DirectActionDeduplicator.kt`)**: Added task-scoped SHA-256 deduplication for `prepare_message` and `prepare_comment` alongside `call_contact`, cleared in `resetTaskState()`.
- **`call_contact` `ACTION_DIAL` Fallback Fix**: Requests `READ_CONTACTS` only for contact names and `CALL_PHONE` opportunistically, so denying direct calling still opens the pre-filled Android dialer cleanly.
- **Contact-Name-With-Digit Fix**: `DirectActionDeduplicator.isLikelyPhoneNumber()` ensures names like `"Rahim 2"` or `"Office 1"` still request `READ_CONTACTS` instead of failing silently.
- **WhatsApp Empty-Phone Guard**: Validates `digitsOnly.length >= 6` before launching WhatsApp drafts.
- **Full Auto-Relock Reset**: `MainActivity.onResume()` now resets `appUnlocked`, `vaultUnlocked`, AND `mirahSectionUnlocked` once `lockTimeoutSeconds` elapses.
- **Keystore Corruption Recovery**: `JarvisPreferences.createEncryptedPrefsWithRecovery()` recovers safely from `AEADBadTagException` / unreadable Keystore entries by recreating a fresh Keystore-backed encrypted store (never falling back to plaintext).
- **Tests**: Added `Phase8StabilityTest.kt` covering digit-name classification, WhatsApp digit validation, and call/message/comment deduplication lifecycle.

## v1.6.2 (`versionCode = 19`) — Hands-Free Voice Actions & Activity Status Fix
- **Hands-Free Everyday Actions & Drafts**: In Smart Hands-Free Mode (default), opening apps (`open_app`), searching, media controls, settings, alarm, flashlight, message composer drafts (`prepare_message`), and comment clipboard drafts (`prepare_comment`) run directly on spoken voice command without blocking popup dialogs.
- **Safety Preserved**: Live phone calls (`call_contact`), payments, transfers, deletes, orders, and unknown tools always require explicit confirmation; users can enable Strict Mode anytime in Security Center.
- **One-Time Policy Migration (`JarvisPreferences`)**: Ensures existing upgraded installs switch out of stuck legacy Strict Mode defaults automatically.
- **Activity Panel Status Fix (`ToolDispatcher.kt`)**: `VERIFICATION_REQUIRED` intents (like opening YouTube) now display as calm `Info — dispatched — check screen` instead of scary red `Failed — verification required`.
