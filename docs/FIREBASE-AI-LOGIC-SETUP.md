# Firebase AI Logic setup for Mirah AI

This repository now contains the Firebase AI Logic Android SDK foundation. Firebase project registration is intentionally a developer-console step; no Firebase project configuration or API secrets are committed.

## 1. Register the Android app

1. Open the Firebase Console and create or select the Mirah AI Firebase project.
2. Add an Android app with the exact package name `org.nayagram.mirahai`.
3. Download the generated `google-services.json`.
4. Place it at `app/google-services.json` on the developer's local checkout or provide it to the build environment as a protected file.
5. Do not commit this file to the public repository. It is ignored by `.gitignore`.

The Google Services Gradle plugin is applied only when `app/google-services.json` exists. This keeps source-only CI builds possible before the Firebase project is connected.

## 2. Enable Firebase AI Logic

In Firebase Console, open **AI Services → AI Logic → Get started** and select the Gemini Developer API provider. Complete the guided API setup. Firebase AI Logic should be configured to enforce App Check.

## 3. App Check

- Debug builds install `DebugAppCheckProviderFactory`. Run a debug build, copy the generated debug token from Logcat, and register it in Firebase Console under App Check → Apps → Manage debug tokens.
- Release builds install `PlayIntegrityAppCheckProviderFactory`. Register the Android app with Play Integrity in Firebase Console and configure the required Play Console / app-signing association.
- Never put a debug token in source control or ship a debug build to users.

## 4. Current code boundary

- `MirahFirebase.initialize(context)` installs the build-appropriate App Check provider and returns `false` when Firebase app configuration is missing.
- `FirebaseGeminiClient.create(context)` creates the Firebase AI Logic client only after App Check initialization succeeds.
- `FirebaseGeminiClient.generateText()` and `streamText()` are the initial text-generation APIs.
- The existing Gemini Live WebSocket voice path and its user-entered API-key setting are still present and have **not** been migrated to Firebase AI Logic. Do not remove the legacy path until the Firebase-backed replacement has been integrated and tested end-to-end.
- The new Firebase text client is not yet wired into the chat UI. This commit is the SDK/configuration foundation, not a claim that Firebase chat or Live Voice is already active.

## 5. Build and verification

After adding the Firebase configuration, run:

```bash
./gradlew --no-daemon :app:testDebugUnitTest
./gradlew --no-daemon :app:assembleDebug
```

Then test on a registered debug device with its App Check debug token allow-listed. Before a production release, verify Play Integrity App Check on a Play-installed build and test quota, network failure, and AI Logic enforcement behavior.
