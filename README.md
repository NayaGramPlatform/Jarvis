# Jarvis

A native Android voice-assistant project maintained by **NayaGramPlatform**.

Jarvis is built with Kotlin and Jetpack Compose. The supplied source snapshot includes a Gemini Live voice client, Vosk-based offline wake-word components, audio routing, settings, and optional Android accessibility integration.

> **Development status:** Repository scaffolding and a source-archive upload path are prepared. A successful CI build, complete device test, and public-release security review have not yet been confirmed.

## Repository

- Repository: https://github.com/NayaGramPlatform/Jarvis
- Default branch: `main`
- Application ID in supplied source: `com.jarvis.assistant`

## Add the Android source

GitHub's browser uploader has a per-file size limit, so the prepared source archive is provided as three parts. Upload **all three files** to the repository root (not inside a folder):

- `Jarvis-source-clean.zip.part-00`
- `Jarvis-source-clean.zip.part-01`
- `Jarvis-source-clean.zip.part-02`

The GitHub Actions workflow joins the parts back into the original ZIP, extracts the Android project from its `jarvis/` directory, and builds it. Do not rename the parts or upload only some of them. The archive excludes the local machine's `local.properties` and machine-specific AAPT2 override.

Alternatively, extract the archive locally and place the contents of its `jarvis/` directory at the repository root.

## Build

After the source archive has been uploaded, open **Actions → Android Debug Build → Run workflow**, or push a commit that changes the source archive.

The workflow will:
1. Unpack the source archive when the project is not at repository root.
2. Set up JDK 17 and Gradle.
3. Run ` :app:assembleDebug `.
4. Upload the generated APK as the `jarvis-debug-apk` workflow artifact.

The first build is not yet verified. See [Android Build and Setup](docs/BUILD-AND-SETUP.md).

## Supplied project configuration

The original source snapshot indicates Android Gradle Plugin 8.7.2, Kotlin 2.0.20, Gradle 8.9, JDK 17, compileSdk 35, minSdk 26, and targetSdk 34. Verify these against the actual source and current Android tooling before release.

## Privacy and permissions

Jarvis can request microphone, contacts, calling, foreground microphone service, and Accessibility access. The supplied Gemini Live client sends audio to Google's Generative Language endpoint. Review [Privacy and Permissions](docs/PRIVACY-AND-PERMISSIONS.md) before enabling these capabilities or distributing the app.

Accessibility access is optional and sensitive. It must be clearly disclosed, user-enabled, limited to the feature the user chooses, and reviewed against applicable platform policies.

## Project roadmap

See [Roadmap](docs/ROADMAP.md).

## Contributing

See [Contributing](CONTRIBUTING.md) and [Security](SECURITY.md).

## License

No project license has been selected. Until a license is added, do not assume the project is open source or freely reusable. Third-party models, libraries, and assets may have separate terms.
