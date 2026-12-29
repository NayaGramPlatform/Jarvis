# Security & Consent Boundary Audit — Mirah AI v1.5.0

## Resolved Findings (Phase 1–3)
- **Model-controlled consent removed**: `ToolDispatchGuard` and `OneShotApprovalGate` enforce trusted UI-layer, single-use, expiring (30s default) approval bound to exact tool name and argument snapshot. `MainActivity`, `JarvisController`, `LiveVoiceSession`, and `ToolDispatcher` are wired together.
- **Hands-Free Voice Send boundary**: `BlockedApps` separates `CRITICAL_TAP_LABELS` (payments, transfers, purchases, orders, bookings, deletes, removes, unsends) from `SEND_SUBMIT_TAP_LABELS` (`send`, `post`, `publish`, `পাঠান`, etc.). Even with `handsFreeSendEnabled = true`, payments/transfers/deletes/calls/unknown tools stay approval-protected, and `buildDedupDigest` still blocks duplicate Send taps task-wide.
- **Salted PIN & Biometrics**: `PinHasher` stores only `iterations:base64Salt:base64Hash` using PBKDF2-HMAC-SHA256 (120,000 iterations, random 16-byte salt, constant-time `MessageDigest.isEqual`). `BiometricHelper` checks hardware capability via `BiometricManager` honestly and falls back to PIN.
- **Keystore & Backup Protection**: Gemini API keys and PIN hashes are stored strictly in `EncryptedSharedPreferences` (AES-256-SIV keys / AES-256-GCM values via Android Keystore `MasterKey`). `AndroidManifest.xml` keeps `android:allowBackup="false"`.
- **Sensitive Input Guard**: `ProfileOverviewScreen` and `JarvisPreferences.setUserSkillsContext` reject strings matching `MemoryPolicy.containsLikelySensitiveData(...)` (API keys, passwords, OTPs, card numbers).
- **Source Secret Scan**: Zero embedded API keys or `Log.*` / `println` credential leaks found in `app/src/main/java`.

## Honest Platform Boundaries & Limitations
- **External App Locking**: The "Mirah AI Section Lock" locks only the integrated Mirah AI Chat route **inside this app**. It does **not** lock separate external Android apps.
- **WebSocket API Key Query Parameter**: Direct Gemini Live WebSocket API requires `?key=` on the WSS URL inside the user's client session; error handlers avoid echoing the URL or key. Firebase AI Logic remains the preferred managed option when configured.
- **Physical Device Verification Needed**: `BiometricPrompt`, Android Keystore rotation, Accessibility node labels across third-party apps, and foreground microphone lifecycle require testing on physical Android devices.
- **GitHub Token Hygiene**: Any personal access token shared outside the repository should be revoked/rotated immediately after use.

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
