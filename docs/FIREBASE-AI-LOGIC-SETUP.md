# Firebase AI Logic setup for Mirah AI

This repository contains the Firebase AI Logic Android SDK foundation and the Firebase Android client configuration for project `mirah-ai`. The `google-services.json` file contains public client configuration (including an Android API key); it is not a server credential. Never place a Gemini Developer API key, service-account key, or other server secret in this file or in the Android app.

## 1. Register the Android app

1. Open the Firebase Console and create or select the Mirah AI Firebase project.
2. Add an Android app with the exact package name `org.nayagram.mirahai`.
3. Download the generated `google-services.json`.
4. The registered configuration for `org.nayagram.mirahai` is already stored at `app/google-services.json`.
5. In Google Cloud Console, restrict the Android API key to the Mirah AI Android application (package name and signing-certificate fingerprints for each distribution certificate) and only the APIs the app actually needs. Recheck restrictions when adding a new signing certificate or package.

The Google Services Gradle plugin is applied only when `app/google-services.json` exists. The supplied Firebase configuration includes the production package plus two separately registered package variants; the current app build uses `org.nayagram.mirahai`.

## 2. Enable Firebase AI Logic

In Firebase Console, open **AI Services → AI Logic → Get started** and select the Gemini Developer API provider. Complete the guided API setup. Firebase AI Logic should be configured to enforce App Check.

## 3. App Check

- Debug builds install `DebugAppCheckProviderFactory`. Run a debug build, copy the generated debug token from Logcat, and register it in Firebase Console under App Check → Apps → Manage debug tokens.
- Release builds install `PlayIntegrityAppCheckProviderFactory`. Register the Android app with Play Integrity in Firebase Console and configure the required Play Console / app-signing association.
- Never put a debug token in source control or ship a debug build to users.
- The release workflow uses the repository's existing `KEYSTORE_BASE64`, `KEY_ALIAS`, `STORE_PASSWORD`, and `KEY_PASSWORD_2` secrets. Keep all signing values in GitHub Actions Secrets; never commit signing files or passwords.

## 4. Current code boundary

- `MirahFirebase.initialize(context)` installs the build-appropriate App Check provider and returns `false` when Firebase app configuration is missing.
- `FirebaseGeminiClient.create(context)` creates the Firebase AI Logic client only after App Check initialization succeeds.
- `FirebaseGeminiClient.generateText()` and `streamText()` are the initial text-generation APIs.
- `FirebaseGeminiClient.newConversation()` creates an isolated multi-turn chat session. `FirebaseChatSession.sendMessage()` and `streamMessage()` use Firebase-managed in-memory turn history; requests on one session are serialized. The session is not persisted across app restarts yet.
- The existing Gemini Live WebSocket voice path and its user-entered API-key setting are still present and have **not** been migrated to Firebase AI Logic. Do not remove the legacy path until the Firebase-backed replacement has been integrated and tested end-to-end.
- The new Firebase text client is not yet wired into the chat UI. This commit is the SDK/configuration foundation, not a claim that Firebase chat or Live Voice is already active.

## 5. Build and verification

After adding the Firebase configuration, run:

```bash
./gradlew --no-daemon :app:testDebugUnitTest
./gradlew --no-daemon :app:assembleDebug
```

Then test on a registered debug device with its App Check debug token allow-listed. Before a production release, verify Play Integrity App Check on a Play-installed build and test quota, network failure, and AI Logic enforcement behavior.
