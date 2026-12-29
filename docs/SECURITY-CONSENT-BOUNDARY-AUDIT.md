# Security & Consent Boundary Audit — Mirah AI v1.4.0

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
