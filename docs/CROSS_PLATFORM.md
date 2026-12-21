# Cross-platform architecture

Antigravity's web app already runs in any modern browser; the shell clients exist to make it feel like a focused native app (chrome-free window, allowlisted in-app auth, safe outbound links, optional header hiding, and platform ergonomics).

## Platforms

| | Android (Kotlin) | Desktop (Tauri v2, preview) | iOS (planned) |
| :--- | :--- | :--- | :--- |
| Status | v1.5.0-rc.5 — reference implementation | v0.1.0 preview (`desktop/`) | Not started |
| Engine | Android System WebView | WebView2 / WKWebView / WebKitGTK | WKWebView |
| Distribution | GitHub APK, F-Droid/IzzyOnDroid, Obtainium | GitHub Actions bundles (NSIS, deb/AppImage, app/dmg) | TestFlight / App Store (Guideline 4.2 review risk) or self-signed sideload |
| Build host | Windows/Linux/macOS + JDK/SDK | Windows/macOS/Linux + Rust/Node | macOS + Xcode only |

## Shared contracts (`shared/`)

1. **`web/in-app-hosts.json`** — the single allowlist consumed by the desktop `policy.rs` at compile time and mirrored by Android's `ShellHelpers.kt`. Hosts: Antigravity, Google sign-in/content, GitHub. `trustedAppHosts` gates the header hider to `https://antigravity.google.com` and subdomains. `mainFrameExcludedHosts` documents Android's GitHub-to-Custom-Tabs routing; desktop keeps GitHub in-webview because its navigation hook has no gesture signal.
2. **`web/hide-web-header.js`** — idempotent, reversible function expression `(script)(enabled)`. Self-gates to the Antigravity HTTPS origin and drives the same `.app-brand` CSS + `MutationObserver` logic as Android. Desktop consumes it directly for its init script and menu toggle; Android currently embeds an equivalent copy and can migrate by loading it from Android assets.
3. **`web/scroll-state.js`** — function expression `(script)('bridgeName')` that tracks the window and all inner vertical scroll containers and calls `window[bridgeName].setCanScrollUp(boolean)`. Android uses this bridge contract for pull-to-refresh gating; mobile ports can reuse the script with a one-method bridge.

## Design rules

- **Never hand an automatic navigation to an external UI.** Android learned this the hard way (stray Chrome Custom Tabs). Desktop's navigation hook routes external hosts to the default browser only for http(s) navigations and keeps all allowlisted/OAuth hosts in-app; popups use Tauri's `NewWindowFeatures` so OAuth stays in the app's WebView session.
- **No remote IPC surface.** Desktop sets `withGlobalTauri: false` and exposes no Tauri commands/capabilities to remote pages; all privileged actions (menu, settings file, downloads, navigation) run in Rust.
- **Persist minimally.** Desktop stores only `hide_web_header` in `settings.json` under the app config directory.
- **Lightweight by default.** Prefer system WebViews over bundled browser runtimes: Android ~1 MB APK, desktop ~3.1 MB release executable on Windows.

## Roadmap

1. **Desktop preview hardening:** validate Linux/WebKitGTK and macOS/WKWebView popup + download behavior; add single-instance/tray options; decide signing/notarization.
2. **Android shared-asset migration:** load `hide-web-header.js` and `scroll-state.js` from Android assets generated from `shared/web/`, and derive the allowlist from `in-app-hosts.json`.
3. **iOS shell:** SwiftUI + `WKWebView` with the same host policy, `SFSafariViewController` for external links, origin-gated header hider via `WKUserScript`, and `WKWebView` downloads; requires a macOS/Xcode build host. Distribution: TestFlight or self-signed builds first (App Store review guideline 4.2 applies to thin web wrappers, so native value like header hiding, offline recovery, and downloads should be highlighted).
