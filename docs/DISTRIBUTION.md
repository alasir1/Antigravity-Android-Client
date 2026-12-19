# Distribution & Release Guide

Antigravity Android Client ships as a signed, R8-minified release APK (about 1.05 MB) with no trackers, Firebase, ads, or proprietary dependencies.

## Release artifacts

- **GitHub Releases** — pushing a `v*` tag builds, tests, lints, verifies reproducibility, and publishes:
  - `Antigravity-Android-Client-<tag>.apk`
  - `Antigravity-Android-Client-<tag>.apk.sha256`
- **Obtainium** — [obtainium.json](../obtainium.json) imports the GitHub source; Obtainium reads releases/latest and installs matching APK assets.
- **In-app updater** — Settings → Check for updates reads the GitHub Releases API, downloads the `.apk` and `.apk.sha256` into app-specific storage, verifies SHA-256 + package name + versionCode + signing certificate, then opens the system installer. `REQUEST_INSTALL_PACKAGES` permission is declared for this optional flow.

## F-Droid / IzzyOnDroid submission checklist

Metadata lives in [`fastlane/metadata/android/en-US/`](../fastlane/metadata/android/en-US/):

- `title.txt`, `short_description.txt`, `full_description.txt`
- `changelogs/<versionCode>.txt` (e.g. `13.txt` for the current `versionCode = 13`; must match `app/build.gradle.kts`)
- `images/icon.png` (512×512), `images/featureGraphic.png` (1024×500)
- `images/phoneScreenshots/` (1080×2400 PNGs)

Before submitting an RFP / merge request:

1. Confirm `versionCode`/`versionName` and `changelogs/<versionCode>.txt` are in sync.
2. Confirm `LICENSE` and source are public, and the release tag is pushed.
3. Run `./gradlew testDebugUnitTest lintRelease assembleRelease` locally (JDK 17+).
4. Verify the build is reproducible: run `./gradlew clean assembleRelease` twice and compare `sha256sum app/build/outputs/apk/release/app-release.apk`.
5. F-Droid builds from source; no prebuilt binaries or proprietary Google Play libraries are used. `dependenciesInfo` is disabled so the APK has no Play-only SDK metadata block.
6. IzzyOnDroid can consume the GitHub Releases artifacts directly; point it at the repository and APK asset pattern `Antigravity-Android-Client-*.apk`.

## Signing

Create a permanent keystore and keep it out of version control:

```bash
keytool -genkeypair -v -storetype PKCS12 \
  -keystore release.keystore -alias antigravity \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=AntigravityAndroidClient"
```

Set `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` in GitHub Actions secrets for tagged releases. Without `KEYSTORE_PATH`, local release builds fall back to the debug keystore for sideload testing; the in-app updater detects a signing-key mismatch and asks you to install the release-signed build once manually.

## Reproducibility & supply chain

- GitHub Actions are pinned to full commit SHAs; Dependabot keeps them updated.
- `.github/workflows/gradle-wrapper-validation.yml` validates `gradle-wrapper.jar`.
- `.github/workflows/build-apk.yml` rebuilds from clean and byte-compares the release APK before upload.
- `.github/workflows/instrumented-tests.yml` runs the Espresso smoke tests on a fresh API 34 emulator.

## Privacy notes for store listings

- No analytics, crash reporting SDKs, or identifiers; crash/event diagnostics stay in app-private storage until the user copies or shares them.
- Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`, `RECORD_AUDIO` (trusted origin + per-origin consent), `MODIFY_AUDIO_SETTINGS`, `USE_BIOMETRIC`, `REQUEST_INSTALL_PACKAGES` (optional in-app updater), and legacy `WRITE_EXTERNAL_STORAGE` capped at API 28.
- Microphone is granted only to `https://antigravity.google.com` (and subdomains) after both the OS permission and an in-app consent choice; popups and third-party frames are always denied.
