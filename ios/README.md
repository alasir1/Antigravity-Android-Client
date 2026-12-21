# Antigravity iOS (source scaffold)

SwiftUI + `WKWebView` proof-of-concept shell for [`https://antigravity.google.com/`](https://antigravity.google.com/), sharing the repository's cross-platform host policy and header-hider script with the Android and desktop clients.

> **Status: scaffold, simulator-build verified in CI only.** No Xcode/macOS is available in the current development environment, so the Swift sources are compiled by the `ios-build.yml` GitHub Actions workflow on `macos-latest`. Distribution (TestFlight/App Store) has not been set up.

## What's included

- **Chrome-free fullscreen `WKWebView`** (`WebShellView.swift`) loading `https://antigravity.google.com/` on a dark `#0B0D12` background with back/forward swipe gestures.
- **Shared host policy:** decodes `shared/web/in-app-hosts.json` from the app bundle (`Policy.swift`). Antigravity, Google sign-in/content, and GitHub stay in-app; external `http(s)` links open in Safari; unsafe schemes are blocked.
- **Popups:** `target="_blank"` / `window.open` links on allowlisted hosts (OAuth) load in the same WebView to preserve the session; external popups open in Safari; script-like schemes are ignored.
- **Origin-gated Hide web header:** bundles `shared/web/hide-web-header.js` as an app resource and injects it at document start (reading `localStorage["__agShellHideHeader"]`) and on page finish. Toggle in the Settings sheet (`@AppStorage("hide_web_header")`), persisted across launches, applied/reverted immediately on trusted origins only.
- **Settings sheet:** Hide web header toggle, Reload page, version/about.
- **Native JS dialogs:** alert / confirm / prompt are bridged to `UIAlertController`.
- **Dark shell background**; web content follows the system light/dark appearance via `WKWebView`'s trait collection.

## Build locally (requires macOS + Xcode)

```bash
brew install xcodegen
cd ios
xcodegen generate
open Antigravity.xcodeproj
```

Or from the command line for the simulator:

```bash
xcodegen generate
xcodebuild \
  -project Antigravity.xcodeproj \
  -scheme Antigravity \
  -configuration Debug \
  -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath build \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO \
  build
```

The CI workflow (`.github/workflows/ios-build.yml`) does exactly this on `macos-latest` and uploads the built `Antigravity.app` simulator bundle as an artifact.

## Layout

```
ios/
  project.yml                 XcodeGen spec (app target + shared resources + scheme)
  Antigravity/
    AntigravityApp.swift      @main SwiftUI App
    ContentView.swift         WebView container, floating Settings button, Settings sheet
    WebShellView.swift        UIViewRepresentable WKWebView + navigation/popup/dialog delegates
    Policy.swift              shared in-app-hosts.json decoder + routing decisions
```

## Known limitations / next steps

- No device build/signing, TestFlight, or App Store packaging yet; App Store guideline 4.2 (minimum functionality) applies to thin web wrappers.
- Downloads (`WKDownload`), offline recovery screen, find-in-page, custom app icon assets, launch screen branding, and share sheet are not implemented.
- The floating gear button is the only native chrome; consider replacing it with a long-press gesture or a hidden gesture later.
- Requires macOS/Xcode for device distribution; CI only verifies simulator compilation.
