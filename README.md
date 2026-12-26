# Jarvis

A native Android voice-assistant project maintained by **NayaGramPlatform**.

Jarvis is built with Kotlin and Jetpack Compose. The supplied source snapshot includes a Gemini Live voice client, Vosk-based offline wake-word components, audio routing, settings, and optional Android accessibility integration.

> **Development status:** Source review and repository setup are in progress. A successful CI build, complete device test, and public-release security review have not yet been confirmed.

## Repository

- Repository: https://github.com/NayaGramPlatform/Jarvis
- Default branch: `main`
- Application ID in supplied source: `com.jarvis.assistant`

## Source snapshot

The supplied project configuration indicates:

- Android Gradle Plugin 8.7.2
- Kotlin 2.0.20
- Gradle 8.9
- JDK 17
- compileSdk 35 / minSdk 26 / targetSdk 34

These values must be rechecked against the committed source before release.

## Build

After the Android project files are uploaded to the repository:

```bash
./gradlew --no-daemon :app:assembleDebug
```

See [Android Build and Setup](docs/BUILD-AND-SETUP.md).

## Privacy and permissions

Jarvis can request microphone, contacts, calling, foreground microphone service, and Accessibility access. The supplied Gemini Live client sends audio to Google's Generative Language endpoint. Review [Privacy and Permissions](docs/PRIVACY-AND-PERMISSIONS.md) before enabling these capabilities or distributing the app.

Accessibility access is optional and sensitive. It must be clearly disclosed, user-enabled, limited to the feature the user chooses, and reviewed against applicable platform policies.

## Project roadmap

See [Roadmap](docs/ROADMAP.md).

## Contributing

See [Contributing](CONTRIBUTING.md) and [Security](SECURITY.md).

## License

No project license has been selected. Until a license is added, do not assume the project is open source or freely reusable. Third-party models, libraries, and assets may have separate terms.
