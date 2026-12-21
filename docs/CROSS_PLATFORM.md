# Cross-platform architecture

Antigravity's web app already runs in any modern browser; the shell clients exist to make it feel like a focused native app (chrome-free window, allowlisted in-app auth, safe outbound links, optional header hiding, and platform ergonomics).

## Platforms

| | Android (Kotlin) | Desktop (Tauri v2, preview) | iOS (SwiftUI scaffold) |
| :--- | :--- | :--- | :--- |
| Status | v1.5.0-rc.6 — reference implementation | v0.2.0 preview (`desktop/`) | v0.1.0 source scaffold (`ios/`), simulator build in CI |
| Engine | Android System WebView | WebView2 / WKWebView / WebKitGTK | WKWebView |
| Distribution | GitHub APK, F-Droid/IzzyOnDroid, Obtainium | GitHub Releases bundles (NSIS, deb/AppImage, dmg/zip) | Not set up (needs macOS/Xcode, signing, TestFlight/App Store review risk) |
| Build host | Windows/Linux/macOS + JDK/SDK | Windows/macOS/Linux + Rust/Node | macOS + Xcode (CI `ios-build.yml`) |

## Shared contracts (`shared/`)

1. **`web/in-app-hosts.json`** — the single allowlist consumed by the desktop `policy.rs` at compile time and mirrored by Android's `ShellHelpers.kt`. Hosts: Antigravity, Google sign-in/content, GitHub. `trustedAppHosts` gates the header hider to `https://antigravity.google.com` and subdomains. `mainFrameExcludedHosts` documents Android's GitHub-to-Custom-Tabs routing; desktop keeps GitHub in-webview because its navigation hook has no gesture signal.
2. **`web/hide-web-header.js`** — idempotent, reversible function expression `(script)(enabled)`. Self-gates to the Antigravity HTTPS origin and drives the same `.app-brand` CSS + `MutationObserver` logic on both platforms. Desktop consumes it for its init script and menu toggle; Android packages `shared/web/` as APK assets and evaluates the same file.
3. **`web/scroll-state.js`** — function expression `(script)('bridgeName')` that tracks the window and all inner vertical scroll containers and calls `window[bridgeName].setCanScrollUp(boolean)`. Android loads it from assets and provides the one-method bridge for pull-to-refresh gating; desktop bundles it as the shared contract for future ports.

## Design rules

- **Never hand an automatic navigation to an external UI.** Android learned this the hard way (stray Chrome Custom Tabs). Desktop's navigation hook routes external hosts to the default browser only for http(s) navigations and keeps all allowlisted/OAuth hosts in-app; popups use Tauri's `NewWindowFeatures` so OAuth stays in the app's WebView session.
- **No remote IPC surface.** Desktop sets `withGlobalTauri: false` and exposes no Tauri commands/capabilities to remote pages; all privileged actions (menu, settings file, downloads, navigation) run in Rust.
- **Persist minimally.** Desktop stores only `hide_web_header` in `settings.json` under the app config directory.
- **Lightweight by default.** Prefer system WebViews over bundled browser runtimes: Android ~1 MB APK, desktop ~3.1 MB release executable on Windows.

## Roadmap

1. **Desktop preview hardening:** validate Linux/WebKitGTK and macOS/WKWebView popup + download behavior; add single-instance/tray options (done in v0.2.0); decide signing/notarization and a signed in-app updater.
2. **Remaining Android shared-asset migration:** derive the allowlist from `in-app-hosts.json` (currently mirrored in `ShellHelpers.kt`); the JS helpers already load from `shared/web/` assets.
3. **iOS shell:** SwiftUI + `WKWebView` scaffold is in [`ios/`](../ios/README.md) with the shared host policy + origin-gated header hider, allowlisted navigation, in-place OAuth popups, Settings sheet, native JS dialogs, and a macOS CI simulator build (`ios-build.yml`). Next: device signing/TestFlight, downloads (`WKDownload`), offline recovery, app icon, and App Store readiness (guideline 4.2 applies to thin web wrappers, so native value should be highlighted).
