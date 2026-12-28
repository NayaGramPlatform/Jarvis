# Mirah AI — Google Play Console Upload Guide

**Package Name:** `org.nayagram.mirahai`
**Version:** `1.0.2` (`versionCode = 3`)
**Target SDK:** `35` (Android 15 — meets Play Console requirement)
**Min SDK:** `26` (Android 8.0)

## 1. Ready Links to Paste into Play Console
- **Privacy Policy URL:** `https://nayagramplatform.github.io/Jarvis/privacy-policy.html`
- **Data Deletion URL:** `https://nayagramplatform.github.io/Jarvis/data-deletion.html`
- **Official Landing Page:** `https://nayagramplatform.github.io/Jarvis/`
- **Support Email:** `nghuzayfa@gmail.com`
- **Signed Release AAB:** `https://github.com/NayaGramPlatform/Jarvis/releases/tag/v1.0.2` (`MirahAI-v1.0.2-release.aab`)

## 2. Store Listing Copy

### App Name
`Mirah AI`

### Short Description (EN — 76 chars)
`Bilingual Bengali & English AI chat, voice, image/PDF analysis & safe tools.`

### Short Description (BN)
`বাংলা ও ইংরেজি AI চ্যাট, ভয়েস, ছবি ও PDF বিশ্লেষণের নিরাপদ সহকারী।`

### Full Description (EN)
```text
Mirah AI by NayaGram Platform is a fast, privacy-focused bilingual (Bengali & English) AI assistant built for Android.

KEY FEATURES
• Smart Bilingual Chat: Streaming AI conversations in natural Bengali (বাংলা) and English with Markdown formatting and code blocks.
• Multimodal Analysis: Attach images, screenshots, PDF documents, or text files to ask questions and get clear summaries.
• Voice Assistant: Speak in Bengali or English with automatic language detection, read-aloud replies, instant stop/interrupt controls, and optional offline "Hey Mirah" wake word.
• Private Local History: Save, search, rename, copy, share, regenerate, and delete conversations directly on your device.
• Opt-In Memory & Privacy Controls: On-device memory is off by default. You control every note, and sensitive items (passwords, OTPs, PINs, card numbers, API keys) are blocked unless you explicitly approve.
• Safe Optional Phone Control: Uses Android's AccessibilityService only when you turn it on manually, blocks banking/wallet/password apps, and requires your explicit one-shot in-app confirmation for consequential actions.

PRIVACY FIRST
• No ads and no data selling.
• Android cloud backup is disabled (allowBackup=false).
• Delete all chats and memory notes anytime from Settings > Memory & Privacy.
```

## 3. Recommended App Settings in Play Console
- **App or game:** App
- **Free or paid:** Free
- **Category:** Productivity
- **Contains ads:** No
- **Target audience:** 13+ (or 18+ if you want simplest compliance for general AI assistants)
- **Government app / Financial / Health:** No

## 4. Data Safety Form Answers (Exact Match to App Code)
- **Does your app collect or share any of the required user data types?**
  - **Yes** — Messages / Prompts, Photos / Documents (user-attached), and Audio (voice input when used) are transmitted encrypted in transit to Google Firebase AI Logic / Gemini solely for **App functionality**.
  - **Is data encrypted in transit?** Yes (HTTPS / TLS).
  - **Can users request data deletion?** Yes (in-app deletion + email; no account database on developer servers).
  - **Data shared with third parties for advertising/tracking?** No.
  - **App activity / Crash logs / Identifiers:** Firebase App Check (Play Integrity) is used solely for **Fraud prevention, security, and compliance**.
  - **Contacts (`READ_CONTACTS`):** Ephemeral local lookup only when user explicitly approves a call; **not collected or uploaded off-device**.

## 5. Accessibility Service Declaration Copy (if prompted in Play Console)
```text
Mirah AI includes an optional, user-enabled Phone Control assistant that helps users interact with their Android device by reading on-screen labels and executing explicitly requested taps, scrolling, or text input. The service is disabled by default and only operates after the user manually enables it in Android Settings. Sensitive apps (banking, payments, wallets, authenticators, password managers) are blocked. Every consequential action requires explicit one-shot user confirmation inside the Mirah AI confirmation dialog; model-generated arguments are never treated as user consent.
```

## 6. Play App Signing + Firebase SHA-256 Step (Do Right After Uploading AAB)
1. Upload `MirahAI-v1.0.2-release.aab` to **Play Console → Testing → Internal testing** (or Production).
2. Copy the **App signing key certificate SHA-256** from **Play Console → Setup → App integrity → App signing**.
3. Paste that **SHA-256** into **Firebase Console → Project Settings → Android app (`org.nayagram.mirahai`)** and enable **Play Integrity** in **Firebase App Check**.
4. Test on a real phone installed from Internal Testing before promoting to Production!

## 7. Remaining Visual Assets to Upload in Play Console
- **App icon:** 512×512 PNG (purple, white & subtle cyan Mirah AI mark)
- **Feature graphic:** 1024×500 PNG
- **Phone screenshots:** At least 2 screenshots (Home orb screen, Bilingual Chat screen, Settings/Memory screen) captured from your Android phone
