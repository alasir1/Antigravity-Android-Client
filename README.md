# Antigravity Client

[![Build APK](https://github.com/alasir1/Antigravity-Android-Client/actions/workflows/build-apk.yml/badge.svg)](https://github.com/alasir1/Antigravity-Android-Client/actions/workflows/build-apk.yml)
[![Build Desktop](https://github.com/alasir1/Antigravity-Android-Client/actions/workflows/desktop-build.yml/badge.svg)](https://github.com/alasir1/Antigravity-Android-Client/actions/workflows/desktop-build.yml)
[![Latest release](https://img.shields.io/github/v/release/alasir1/Antigravity-Android-Client?include_prereleases&label=release&color=6EA8FE)](https://github.com/alasir1/Antigravity-Android-Client/releases)
[![License](https://img.shields.io/badge/License-MIT-blue)](LICENSE)
![Android](https://img.shields.io/badge/Android-8.0%E2%80%9317%20(API%2026%E2%80%9337)-3DDC84?logo=android&logoColor=white)
![Desktop](https://img.shields.io/badge/Desktop-Tauri%20v2%20preview-24C8DB)
[![Obtainium config](https://img.shields.io/badge/Obtainium-import%20obtainium.json-6EA8FE)](obtainium.json)
[![F-Droid metadata](https://img.shields.io/badge/F--Droid-fastlane%20metadata-3DDC84)](fastlane/metadata/android/en-US/)

A lightweight, privacy-first, unofficial client for [`https://antigravity.google.com/`](https://antigravity.google.com/) — a native **Android** shell for **Android 8.0 (API 26) through Android 17 (API 37)** with zero persistent browser chrome, smooth dark edge-to-edge UX, Chrome Custom Tabs for external links, in-page file exports, opt-in camera capture, and a hidden chrome-free settings sheet, plus a cross-platform **desktop** shell (Windows/macOS/Linux, Tauri v2 preview) in [`desktop/`](desktop/README.md).

> **Unofficial project.** Not affiliated with or endorsed by Google.

---

## Download & Install

1. Open the [**Releases page**](https://github.com/alasir1/Antigravity-Android-Client/releases) (latest stable is `v1.4.1`; current testing release candidate is `v1.5.0-rc.6`).
2. Download `Antigravity-Android-Client-v1.5.0-rc.6.apk` (about **1.05 MB**, zero trackers). Or update from inside the app via **Settings → Check for updates → Download & install** (SHA-256 + signing-certificate verified; tracks the latest stable release, so grab prerelease RCs from the Releases page).
3. Sideload it on your Android device (allow *Install unknown apps* when prompted) or install via ADB:
   ```bash
   adb install -r Antigravity-Android-Client-v1.5.0-rc.6.apk
   ```
4. *(Optional)* Verify integrity against the attached `.sha256` checksum file.

> **Signing note:** Release APKs are signed with a permanent release keystore (`CN=Antigravity Android Client, O=alasir1`, certificate SHA-256 `91514eddaee811c6acda5018f4a00b5daa0248b1273b8c5eea1dcfd627742050`) so future updates install cleanly in place. Verify integrity against the attached `.sha256` file before installing.

### Obtainium / F-Droid / IzzyOnDroid Ready

- **Obtainium (one-tap updates):** import [`obtainium.json`](obtainium.json) in Obtainium's Import/Export screen, or add `https://github.com/alasir1/Antigravity-Android-Client` as a GitHub source. Version tags (`v*`) automatically publish a GitHub Release with the APK and `.sha256` checksum via GitHub Actions.
- **F-Droid / IzzyOnDroid:** source builds are reproducible with JDK 17+ and the checked-in Gradle wrapper; store metadata lives in [`fastlane/metadata/android/en-US/`](fastlane/metadata/android/en-US/).
- **In-app update check:** **Settings → Check for updates** queries `https://api.github.com/repos/alasir1/Antigravity-Android-Client/releases/latest` (unauthenticated, no identifiers, throttled to once per 24h with a 1h retry window) and shows a dismissible notice when a newer release exists. Prerelease candidates are intentionally excluded from `releases/latest`; install them from the Releases page.
- **Verified in-app install:** tapping **Install** downloads the release APK and its `.apk.sha256` asset into app-specific storage, verifies SHA-256, package name, newer versionCode, and the signing certificate against the installed app, then hands the file to the system installer. `REQUEST_INSTALL_PACKAGES` is asked only for this optional flow; the release page remains the fallback.
- **Store metadata:** fastlane images (512px icon, 1024×500 feature graphic, phone screenshots) and [`docs/DISTRIBUTION.md`](docs/DISTRIBUTION.md) cover F-Droid/IzzyOnDroid submission, signing, and supply-chain checks.

### Desktop Shell (preview, v0.2.0)

- **Download:** [**Antigravity Desktop v0.2.0 (preview)**](https://github.com/alasir1/Antigravity-Android-Client/releases/tag/desktop-v0.2.0) — Windows x64 NSIS installer (~1.1 MB), Linux x64 `.deb` (~1.6 MB) / AppImage, macOS Apple Silicon `.dmg`/`.zip` (unsigned preview), each with a matching `.sha256`.
- **Tauri v2 desktop client** for Windows, macOS, and Linux in [`desktop/`](desktop/README.md): chrome-free window using the system WebView (WebView2 / WKWebView / WebKitGTK), ~3.1 MB release executable on Windows. Single-instance focus, system tray (show/hide, quit), and 50–250% zoom controls.
- **Parity highlights:** shared allowlist navigation policy, in-app OAuth popups, external links in your default browser, native menu (Home, Reload, Back/Forward, Zoom, Fullscreen, Edit, Help → Check for updates), persistent **Hide web header** toggle (`Cmd/Ctrl+Shift+H`), and Downloads-folder exports with collision-safe filenames.
- **Builds:** [`desktop-build.yml`](.github/workflows/desktop-build.yml) runs Rust unit tests and uploads NSIS, `.deb`/AppImage, and `.app`/`.dmg` bundles as workflow artifacts. Build locally with `cd desktop && npm ci && npm run build`; run `antigravity-desktop --smoke-test` for a hidden load check. Requires Rust stable + Node 20+.
- **iOS source scaffold:** [`ios/`](ios/README.md) — SwiftUI + `WKWebView` proof-of-concept using the same shared host policy and origin-gated header-hider script, with a Settings sheet and simulator build in CI (device builds need macOS/Xcode).
- **Shared shell assets:** [`shared/`](shared/README.md) holds the common host policy and JS scripts consumed by Android and desktop; see [`docs/CROSS_PLATFORM.md`](docs/CROSS_PLATFORM.md) for architecture, parity, and the iOS roadmap.

---

## Preview

| Launcher Icon | Launch Splash | Main Shell | Offline Recovery |
| :---: | :---: | :---: | :---: |
| <img src="docs/images/launcher-icon.png" width="180" alt="Antigravity launcher icon" /> | <img src="docs/images/splash.png" width="180" alt="Dark splash screen" /> | <img src="docs/images/welcome.png" width="180" alt="Welcome to Antigravity" /> | <img src="docs/images/offline-recovery.png" width="180" alt="Offline recovery screen" /> |

| Chrome-free Settings Sheet | Diagnostics & Bug Report | Clear Site Data |
| :---: | :---: | :---: |
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3-settings.png" width="220" alt="Chrome-free Settings bottom sheet" /> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4-diagnostics.png" width="220" alt="Diagnostics and bug report dialog" /> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5-clear-site-data.png" width="220" alt="Clear site data confirmation dialog" /> |

<sub>Screenshots captured on an Android emulator.</sub>

---

## Features & Android Compatibility

| Android Version | What You Get |
| :--- | :--- |
| **Android 8.0 – 9.0** (API 26–28) | Full shell, adaptive aurora icon, edge-to-edge layout, OAuth popup support, runtime-permission Downloads (`WRITE_EXTERNAL_STORAGE` capped at `maxSdkVersion="28"`), legacy Downloads export + media scan, screen-lock credential fallback for App lock. |
| **Android 10 – 11** (API 29–30) | Scoped Storage Downloads with zero storage permission (including `blob:`/`data:` exports via MediaStore), pure dark navigation bar (`isNavigationBarContrastEnforced = false`). |
| **Android 12 – 12L** (API 31–32) | Native Splash Screen API (`androidx.core:core-splashscreen`) with `#0B0D12` dark launch and sculpted aurora emblem. |
| **Android 13 – 14** (API 33–34) | Predictive back-to-home gesture (dynamically toggled at root) + dedicated monochrome Material You themed icon (`ic_launcher_monochrome.xml`). |
| **Android 15 – 17** (API 35–37) | Forced edge-to-edge with `displayCutout()` inset clearance, `targetSdk = 37` / `compileSdk = 37`, full foldable/large-screen continuity (`resizeableActivity`), predictive back inside OAuth popup dialogs (`ComponentDialog`), and `BiometricPrompt` with device-credential support. |

### Highlights
- **Fullscreen by design:** No toolbar, URL bar, or persistent header — branding appears on the launch splash (held until first content commit, 1.2s max) and the recovery screen.
- **System-matched web theme:** The shell's own chrome stays dark, while WebView `prefers-color-scheme` follows Android's light/dark setting via `android:isLightTheme` (`values/` true, `values-night/` false), so the web app's **Appearance → Theme → System** option matches the system (including live theme changes).
- **Custom aurora adaptive icon:** Sculpted zero-G ribbon arch with levitating core orb, subtle orbital nebula backdrop, and a dedicated single-tone monochrome silhouette.
- **Chrome Custom Tabs for external links:** a user-tapped main-frame link to an external `http(s)` host opens in dark-themed Chrome Custom Tabs (`#0B0D12` toolbar/navigation bar, dark scheme), sharing the real browser's security and cookies, with a standard browser fallback. GitHub links from the main frame hand off to Custom Tabs while GitHub OAuth popups stay in-app. Iframes/subframes and automatic navigations (redirects, OAuth callbacks, script navigations) stay inside the WebView — they never pop Custom Tabs over the app.
- **Camera & video capture for uploads (opt-in):** file inputs that explicitly accept images or videos (MIME wildcard, specific MIME type, or file extension — never catch-all or empty accept) offer a **Camera** source via `ACTION_IMAGE_CAPTURE` / `ACTION_VIDEO_CAPTURE` + `EXTRA_INITIAL_INTENTS` and a scoped `FileProvider` cache URI. Temp captures expire after 24h and are deleted on cancel or picker selection.
- **Chrome-free Settings sheet:** open via the **Settings** launcher shortcut, `Ctrl/Cmd+,`, or `ACTION_OPEN_SETTINGS` — a dark bottom sheet with:
  - **Desktop site** toggle (desktop Linux Chrome UA + `Sec-CH-UA`, wide viewport/overview mode, pinch zoom).
  - **Keep screen on** toggle for long agent runs.
  - **AMOLED black** (pure black surfaces, dialog/sheet variants), **Text zoom** slider (75–150%, applied live), and **Hide web header** (opt-in best-effort injection that hides Antigravity's own in-page workspace bar — `.app-brand`; removes the workspace switcher/search/refresh/profile strip and can be toggled back at any time).
  - **Share page**, **Copy page link**, **Print / save as PDF** (`PrintManager`, zero permissions), and **Open in browser** actions, plus **find in page** (`Ctrl/Cmd+F`, live match counter, prev/next, `Esc` or Back to close).
  - **App lock** (opt-in): `BiometricPrompt` + device credential, `FLAG_SECURE` preview protection, lock grace period (Immediately / 30s / 2m / 5m), screen-off lock, **Lock now**, re-authentication before **Clear site data**, file-picker/camera/credential flows excluded from lock, and safe fallback if biometrics/screen lock are removed.
  - **Microphone access:** per-origin in-app consent (**Allow once** / **Allow for session** / **Deny**) after the OS grant, with a Settings row to reset session grants.
  - **Clear site data** (cookies, WebStorage, HTTP auth, cache, history) with confirmation.
  - **Diagnostics & bug report:** copy/share app, Android, device, WebView package/version, WebKit features, sanitized current page URL, recent local events, and the last crash — all stored locally in app-private files until you choose to share them; **Clear diagnostic logs** wipes them.
  - **Check for updates** with inline status, dismissible update notice, and verified in-app install (SHA-256 + signing-certificate checks).
- **Dynamic launcher shortcuts:** long-press the app icon for Share page, Open in browser, Reload fresh, and Settings; labels refresh with the current page title and usage is reported to the launcher.
- **Old WebView warning:** on Android System WebView builds older than major 100, a dismissible bottom notice shows the detected version and offers an **Update** shortcut to the Play Store (dismissed per major version).
- **Smart recovery:** Responsive max-`360dp` centered offline/SSL screen (adapts cleanly across portrait, landscape, split-screen, and foldables), `800 ms` debounced auto-retry on network restore, **Retry** keeps the dark overlay up until the real `https://` page commits (no Chromium error flash), pull-to-refresh (`SwipeRefreshLayout` — arms only when the page's window and every inner scroll pane are truly at the top, so scrolling back up never reloads), and **Open in browser** chooser excluding this app.
- **In-page exports (`blob:` & `data:`):** `blob:` downloads stream out in base64 chunks (rejecting >256 MB before `arrayBuffer()`) and save to public `Downloads` with MIME-aware, collision-safe filenames; `data:` URLs decode natively (32 MB cap). A dismissible bottom notice then offers **Open** and **Share** for the saved file via MediaStore/FileProvider.
- **Security & privacy:**
  - Explicit HTTPS-only `network_security_config.xml` (`cleartextTrafficPermitted="false"`).
  - `data_extraction_rules.xml` & `backup_rules.xml` exclude session/cookie data from cloud backups and device transfers.
  - Microphone (`RECORD_AUDIO`) is granted **only** to `https://antigravity.google.com` and its subdomains — never to OAuth popups or third-party frames.
  - Safe outbound link handling (`CATEGORY_BROWSABLE`, blocked `file:`/`content:`/`javascript:`/`about:`, sanitized `intent://` with `browser_fallback_url` loaded in the originating WebView; automatic non-web scheme launches blocked unless the user tapped them).
  - App lock optionally adds `FLAG_SECURE` so screenshots/recents previews are blocked.
  - External `target="_blank"` popups opened by a tap close cleanly after handing off to Custom Tabs; redirects without a tap stay in the in-app popup WebView.
  - No ads, analytics, Firebase, or trackers. Network access is limited to `antigravity.google.com`, Google sign-in, GitHub release checks, and links you open.
- **WebView stability:** `onRenderProcessGone` crash recovery, `setRendererPriorityPolicy(RENDERER_PRIORITY_IMPORTANT, true)`, `BACK_FORWARD_CACHE`, `HYPERLINK_CONTEXT_MENU_ITEMS`, `SAFE_BROWSING_ENABLE`, dynamic `USER_AGENT_METADATA` (`Sec-CH-UA` aligned to live Chromium), dark native JS dialogs, fullscreen video with screen-on & back-to-exit, `Ctrl/Cmd+R` / `F5` / `Ctrl/Cmd+Shift+R` / `Ctrl/Cmd+F` / `Alt+←/→` / `Ctrl/Cmd+,` keyboard shortcuts, and dynamic launcher shortcuts.
- **Performance & startup:** checked-in `baseline-prof.txt` merged into the release ART profile, lazy creation of notice banner / lock overlay / find bar, Custom Tabs service warm-up at idle, and byte-for-byte reproducible release builds (`dependenciesInfo` disabled so no Play-only SDK metadata block is embedded).

---

## Known Limitations

| Capability | Chrome-Minted WebAPK | This Custom Client |
| :--- | :--- | :--- |
| Fullscreen (No URL Bar) | Yes | Yes |
| Google OAuth / Passkeys | Native Chromium + Passkeys | Spoofed UA + `Sec-CH-UA` Client Hints (Passkeys unsupported without Digital Asset Links) |
| Background Web Push | Yes (Chrome Service Worker) | No (Android WebView lacks background PushManager) |
| In-page `blob:` / `data:` exports | Yes | Yes (chunked JS bridge → MediaStore/Downloads) |
| Custom Icon / Isolated Storage | Locked to site manifest & Chrome | Full control |
| Camera capture in upload prompts | Browser-dependent | Opt-in when the page explicitly accepts images |

### Remote Computer Sleep / Lock Screen
This client cannot wake a sleeping or hibernated computer, bypass an OS lock screen, or keep a host desktop session unlocked. When a host locks or suspends, pull down to refresh or tap **Retry** once it is awake and unlocked again. For unattended access, keep the host computer awake via its OS power settings (`caffeinate` on macOS, `systemd-inhibit` on Linux, Power & Sleep on Windows).

### App Lock notes
App lock is a convenience barrier for shared devices: it uses the device's biometrics or screen lock, protects recents previews with `FLAG_SECURE`, and cannot unlock a device whose screen lock was removed. If the device loses its secure lock screen, the app lock disables itself to avoid locking you out.

The default **Lock after leaving** grace period is 30 seconds; choose **Immediately**, **30 seconds**, **2 minutes**, or **5 minutes** in Settings. Screen-off always locks immediately. Camera capture, file pickers, credential confirmations, unknown-sources settings, and the package installer are treated as trusted flows and do not trigger a re-lock on return.

---

## Build From Source

### Requirements
- JDK 17+ (build tested with JDK 21 targeting Java 17)
- Android SDK Platform 37 (`compileSdk = 37`, `targetSdk = 37`, `minSdk = 26`)
- Gradle `9.4.1` (included via wrapper)

### Local Build
```bash
# Optional: create a persistent release keystore (never commit it)
keytool -genkeypair -v -storetype PKCS12 \
  -keystore release.keystore -alias antigravity \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=AntigravityAndroidClient"

# Linux / macOS
KEYSTORE_PATH=$PWD/release.keystore \
KEYSTORE_PASSWORD=<pass> \
KEY_ALIAS=antigravity \
KEY_PASSWORD=<pass> \
./gradlew testDebugUnitTest lintRelease assembleRelease
```

On Windows PowerShell:
```powershell
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:KEYSTORE_PATH = "$PWD\release.keystore"
$env:KEYSTORE_PASSWORD = "<pass>"
$env:KEY_ALIAS = "antigravity"
$env:KEY_PASSWORD = "<pass>"
.\gradlew.bat testDebugUnitTest lintRelease assembleRelease
```

Omit `KEYSTORE_PATH` to sign with the local debug keystore for quick sideloading.

### GitHub Actions CI & Releases
- Pushing to `main` or opening a PR runs unit tests, `lintRelease`, builds the release APK, rebuilds from clean to verify byte-for-byte reproducibility, and uploads the APK + `.sha256` as a workflow artifact.
- Pushing a version tag (`v*`, e.g. `git tag v1.5.0 && git push --tags`) automatically publishes a **GitHub Release** with the APK and checksum attached.
- `gradle-wrapper-validation.yml` verifies the wrapper jar, `instrumented-tests.yml` runs the Espresso smoke tests on an API 34 emulator, actions are pinned to full SHAs, and Dependabot keeps dependencies fresh.
- `desktop-build.yml` runs Rust unit tests and builds Tauri desktop bundles on Windows, Linux, and macOS, uploading them as workflow artifacts.
- Configure `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` under **Settings → Secrets and variables → Actions** to sign CI builds with a permanent release key.

---

## Changelog & License

- Release history: [CHANGELOG.md](CHANGELOG.md)
- Desktop shell (preview): [desktop/README.md](desktop/README.md)
- Cross-platform architecture & roadmap: [docs/CROSS_PLATFORM.md](docs/CROSS_PLATFORM.md)
- Shared shell assets: [shared/README.md](shared/README.md)
- Obtainium config: [obtainium.json](obtainium.json)
- F-Droid metadata: [fastlane/metadata/android/en-US](fastlane/metadata/android/en-US)
- Distribution & signing guide: [docs/DISTRIBUTION.md](docs/DISTRIBUTION.md)
- License: [MIT](LICENSE)
