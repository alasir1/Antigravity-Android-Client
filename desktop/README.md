# Antigravity Desktop (preview)

Lightweight, unofficial cross-platform desktop shell for [`https://antigravity.google.com/`](https://antigravity.google.com/), built with **Tauri v2**. It uses the system WebView (WebView2 on Windows, WKWebView on macOS, WebKitGTK on Linux), so the Windows release executable is only **~3.1 MB** before installer packaging.

> **Preview status (v0.2.0):** the Android client remains the most feature-complete platform. This desktop shell is the first cross-platform step and focuses on the core chrome-free shell.

## Features

- **Chrome-free window:** no URL bar or persistent toolbar. The window opens directly on `https://antigravity.google.com/` with a dark `#0B0D12` background and dark native title bar.
- **Single instance:** launching the app again focuses/restores the existing window instead of starting a second copy (`tauri-plugin-single-instance`).
- **System tray:** left-clicking the tray icon shows/hides the main window; its menu offers **Show / Hide Antigravity** and **Quit**.
- **Zoom controls:** **View → Zoom In / Zoom Out / Reset Zoom** (50%–250%), inherited by popup windows.
- **Shared navigation policy:** `shared/web/in-app-hosts.json` is compiled into the app. Antigravity, Google sign-in/content, and GitHub hosts stay in the WebView; external web links open in your default browser; unsafe schemes (`javascript:`, `file:`, etc.) are blocked.
- **In-app OAuth popups:** `window.open` / `target="_blank"` links on allowlisted hosts open a popup Tauri window that shares the WebView environment, so sign-in stays in the app's session. External popups open in the default browser.
- **Native menu:**
  - **File:** Home, Reload (`Cmd/Ctrl+R`), Quit
  - **Edit:** Undo, Redo, Cut, Copy, Paste, Select All
  - **View:** Back, Forward, **Hide web header** (`Cmd/Ctrl+Shift+H`), Zoom In, Zoom Out, Reset Zoom, Fullscreen
  - **Help:** Check for updates (opens the GitHub Releases page), Project repository
- **Hide web header (opt-in, persistent):** uses the shared origin-gated `shared/web/hide-web-header.js` script (only runs on `https://antigravity.google.com` and subdomains, never on Google/GitHub OAuth pages). The setting is stored in `settings.json` in the app config directory and mirrored into `localStorage` so reloads apply before first paint.
- **Downloads:** saved directly into the system Downloads folder with sanitized, collision-safe filenames (`export.csv`, `export (1).csv`, ...).
- **Privacy:** no analytics, trackers, Firebase, or remote code. No Tauri IPC commands are exposed to remote pages (`withGlobalTauri: false`).

## Build & run

Requirements: Rust stable (1.77.2+), Node.js 20+, and platform build tools:

- **Windows:** WebView2 runtime (preinstalled on Windows 10/11) and MSVC build tools.
- **macOS:** Xcode Command Line Tools.
- **Linux (Debian/Ubuntu):** `libwebkit2gtk-4.1-dev libayatana-appindicator3-dev librsvg2-dev libxdo-dev libssl-dev build-essential curl wget file patchelf`.

```bash
cd desktop
npm ci
npm run dev          # development run
cargo test --manifest-path src-tauri/Cargo.toml
npm run build        # bundles installers for the current platform
npx tauri build --no-bundle   # release executable only
```

A hidden smoke test verifies that WebView2/WebKitGTK/WKWebView can boot and load the start URL (exits `0` on page load, `2` on timeout):

```bash
./src-tauri/target/release/antigravity-desktop --smoke-test
```

### CI bundles

[`.github/workflows/desktop-build.yml`](../.github/workflows/desktop-build.yml) runs on changes under `desktop/` or `shared/` and uploads artifacts:

| Runner | Bundles | Artifact |
| :--- | :--- | :--- |
| `windows-latest` | NSIS installer | `antigravity-desktop-windows` |
| `ubuntu-latest` | `.deb` + AppImage | `antigravity-desktop-linux` |
| `macos-latest` | `.app` + `.dmg` (unsigned) | `antigravity-desktop-macos` |

## Layout

```
desktop/
  package.json            @tauri-apps/cli (dev dependency only)
  ui/index.html           minimal dark fallback page (frontendDist)
  src-tauri/
    Cargo.toml            tauri 2.13, serde, open
    tauri.conf.json       bundle metadata + icons
    build.rs
    icons/                generated from the Android aurora icon
    src/main.rs           window, menu, navigation, header toggle, downloads
    src/policy.rs         allowlist + navigation/popup decisions (+ tests)
shared/
  web/in-app-hosts.json   host policy shared with Android
  web/hide-web-header.js  origin-gated header hider (shared contract)
  web/scroll-state.js     scroll tracker for mobile ports
```

## Tests & verification

- `cargo test` — 8 unit tests covering host allowlist matching, trusted-origin checks, navigation/popup routing, download filename sanitization/collision handling, and generated script structure.
- `--smoke-test` — verified locally against the release executable (hidden window loaded `https://antigravity.google.com/` and exited `0`).
- Shared JavaScript is syntax-checked with `node --check`.

## Known limitations / roadmap

- No signed in-app updater yet (Help → Check for updates opens the Releases page; use CI artifacts / your package manager to install).
- No app lock, diagnostics, find-in-page, or single-window state persistence yet.
- Popup windows use Tauri's shared `NewWindowFeatures`; behavior on Linux/WebKitGTK should be validated in real use.
- macOS builds are unsigned in CI until Developer ID signing/notarization is configured.
- **Next platforms:** iOS source scaffold lives in [`ios/`](../ios/README.md) (SwiftUI + `WKWebView`, simulator-build verified in CI; requires macOS/Xcode for device builds). See [`docs/CROSS_PLATFORM.md`](../docs/CROSS_PLATFORM.md).
