# Antigravity Android Client

[![Build APK](https://github.com/alasir1/Antigravity-Android-Client/actions/workflows/build-apk.yml/badge.svg)](https://github.com/alasir1/Antigravity-Android-Client/actions/workflows/build-apk.yml)
![Android](https://img.shields.io/badge/Android-8.0%E2%80%9317%20(API%2026%E2%80%9337)-3DDC84?logo=android&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-blue)
![Version](https://img.shields.io/badge/Release-v1.4.1-6EA8FE)

A lightweight, unofficial native Android client for [`https://antigravity.google.com/`](https://antigravity.google.com/) — built for **Android 8.0 (API 26) through Android 17 (API 37)** with zero persistent browser chrome, smooth dark edge-to-edge UX, in-page file exports, and graceful OAuth popup handling.

> **Unofficial project.** Not affiliated with or endorsed by Google.

---

## Download & Install

1. Open the [**Releases page**](https://github.com/alasir1/Antigravity-Android-Client/releases/latest).
2. Download `Antigravity-Android-Client-v1.4.1.apk` (under **0.8 MB**).
3. Sideload it on your Android device (allow *Install unknown apps* when prompted) or install via ADB:
   ```bash
   adb install -r Antigravity-Android-Client-v1.4.1.apk
   ```
4. *(Optional)* Verify integrity against the attached `.sha256` checksum file.

> **Signing note:** Release APKs are signed with a dedicated permanent release keystore so future updates install cleanly in place. Verify integrity against the attached `.sha256` file before installing.

---

## Preview

| Launcher Icon | Launch Splash | Main Shell | Offline Recovery |
| :---: | :---: | :---: | :---: |
| <img src="docs/images/launcher-icon.png" width="180" alt="Antigravity launcher icon" /> | <img src="docs/images/splash.png" width="180" alt="Dark splash screen" /> | <img src="docs/images/welcome.png" width="180" alt="Welcome to Antigravity" /> | <img src="docs/images/offline-recovery.png" width="180" alt="Offline recovery screen" /> |

---

## Features & Android Compatibility

| Android Version | What You Get |
| :--- | :--- |
| **Android 8.0 – 9.0** (API 26–28) | Full shell, adaptive aurora icon, edge-to-edge layout, OAuth popup support, runtime-permission Downloads (`WRITE_EXTERNAL_STORAGE` capped at `maxSdkVersion="28"`), legacy Downloads export + media scan. |
| **Android 10 – 11** (API 29–30) | Scoped Storage Downloads with zero storage permission (including `blob:`/`data:` exports via MediaStore), pure dark navigation bar (`isNavigationBarContrastEnforced = false`). |
| **Android 12 – 12L** (API 31–32) | Native Splash Screen API (`androidx.core:core-splashscreen`) with `#0B0D12` dark launch and sculpted aurora emblem. |
| **Android 13 – 14** (API 33–34) | Predictive back-to-home gesture (dynamically toggled at root) + dedicated monochrome Material You themed icon (`ic_launcher_monochrome.xml`). |
| **Android 15 – 17** (API 35–37) | Forced edge-to-edge with `displayCutout()` inset clearance, `targetSdk = 37` / `compileSdk = 37`, full foldable/large-screen continuity (`resizeableActivity`), and predictive back inside OAuth popup dialogs (`ComponentDialog`). |

### Highlights
- **Fullscreen by design:** No toolbar, URL bar, or persistent header — branding appears on the launch splash (held until first content commit, 1.2s max) and the recovery screen.
- **Custom aurora adaptive icon:** Sculpted zero-G ribbon arch with levitating core orb, subtle orbital nebula backdrop, and a dedicated single-tone monochrome silhouette.
- **Smart recovery:** Responsive max-`360dp` centered offline/SSL screen (adapts cleanly across portrait, landscape, split-screen, and foldables), `800 ms` debounced auto-retry on network restore, **Retry** keeps the dark overlay up until the real `https://` page commits (no Chromium error flash), pull-to-refresh (`SwipeRefreshLayout`), and **Open in browser** chooser excluding this app.
- **In-page exports (`blob:` & `data:`):** `blob:` downloads stream out in base64 chunks (rejecting >256 MB before `arrayBuffer()`) and save to public `Downloads` with MIME-aware, collision-safe filenames; `data:` URLs decode natively (32 MB cap).
- **Security & privacy:**
  - Explicit HTTPS-only `network_security_config.xml` (`cleartextTrafficPermitted="false"`).
  - `data_extraction_rules.xml` & `backup_rules.xml` exclude session/cookie data from cloud backups and device transfers.
  - Microphone (`RECORD_AUDIO`) is granted **only** to `https://antigravity.google.com` and its subdomains — never to OAuth popups or third-party frames.
  - Safe outbound link handling (`CATEGORY_BROWSABLE`, blocked `file:`/`content:`/`javascript:`/`about:`, sanitized `intent://` with validated `browser_fallback_url`).
  - External `target="_blank"` popups close cleanly after handing off to the system browser.
- **WebView stability:** `onRenderProcessGone` crash recovery, `BACK_FORWARD_CACHE`, `HYPERLINK_CONTEXT_MENU_ITEMS`, `SAFE_BROWSING_ENABLE`, dynamic `USER_AGENT_METADATA` (`Sec-CH-UA` aligned to live Chromium), dark native JS dialogs, fullscreen video with screen-on & back-to-exit, `Ctrl/Cmd+R` / `F5` / `Ctrl/Cmd+Shift+R` / `Alt+←/→` keyboard shortcuts, and a **Reload fresh** launcher shortcut.

---

## Known Limitations

| Capability | Chrome-Minted WebAPK | This Custom Client |
| :--- | :--- | :--- |
| Fullscreen (No URL Bar) | Yes | Yes |
| Google OAuth / Passkeys | Native Chromium + Passkeys | Spoofed UA + `Sec-CH-UA` Client Hints (Passkeys unsupported without Digital Asset Links) |
| Background Web Push | Yes (Chrome Service Worker) | No (Android WebView lacks background PushManager) |
| In-page `blob:` / `data:` exports | Yes | Yes (chunked JS bridge → MediaStore/Downloads) |
| Custom Icon / Isolated Storage | Locked to site manifest & Chrome | Full control |

### Remote Computer Sleep / Lock Screen
This client cannot wake a sleeping or hibernated computer, bypass an OS lock screen, or keep a host desktop session unlocked. When a host locks or suspends, pull down to refresh or tap **Retry** once it is awake and unlocked again. For unattended access, keep the host computer awake via its OS power settings (`caffeinate` on macOS, `systemd-inhibit` on Linux, Power & Sleep on Windows).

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
- Pushing to `main` or opening a PR runs unit tests, `lintRelease`, builds the release APK, and uploads it (plus `.sha256`) as a workflow artifact.
- Pushing a version tag (`v*`, e.g. `git tag v1.4.2 && git push --tags`) automatically publishes a **GitHub Release** with the APK and checksum attached.
- Configure `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` under **Settings → Secrets and variables → Actions** to sign CI builds with a permanent release key.

---

## Changelog & License

- Release history: [CHANGELOG.md](CHANGELOG.md)
- License: [MIT](LICENSE)
