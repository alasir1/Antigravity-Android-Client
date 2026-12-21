# Changelog

## 1.5.0-rc.6 (versionCode 15)
- **Android consumes shared/web JavaScript assets:** `app/build.gradle.kts` now packages the repo-level `shared/web/` directory as Android assets, and `MainActivity` evaluates `hide-web-header.js` and `scroll-state.js` loaded from assets instead of ~170 lines of duplicated inline JS. Android and the desktop shell now run the exact same header-hider and scroll-tracker code; the header hider remains origin-gated to `https://antigravity.google.com` and the scroll tracker remains origin-scoped.
- **Shared docs:** `shared/README.md` and `docs/CROSS_PLATFORM.md` updated to reflect Android consumption; `in-app-hosts.json` remains mirrored by Android's pure-JVM `ShellHelpers` (no JSON parser/runtime dependency) while desktop parses it directly.
- **Includes everything from v1.5.0-rc.5:** Copy page link, Print / Save as PDF, RFC 5987 remote downloads, quick Text zoom reset, origin-scoped scroll tracker, full Clear site data reset.
- **APK size:** ~1.06 MB release build (1,058,283 bytes, R8-minified), signed with the permanent release keystore.

## Desktop preview — v0.2.0 (`desktop-v0.2.0`)
- **Single-instance:** launching the app again focuses/restores the existing window (`tauri-plugin-single-instance`) instead of opening a second copy.
- **System tray:** colored aurora tray icon; left-click toggles show/hide of the main window; tray menu offers **Show / Hide Antigravity** and **Quit**.
- **Zoom controls:** View → Zoom In / Zoom Out / Reset Zoom (50%–250%), applied to all windows and inherited by new popup windows.
- **Help menu:** Check for updates (opens the GitHub Releases page) and Project repository.
- Verified locally: `cargo test` 8/8, debug + release smoke test loaded `https://antigravity.google.com/` (exit 0) with tray/menu/single-instance initialized.

## iOS scaffold — v0.1.0 (`ios/`)
- **New SwiftUI + `WKWebView` source scaffold** in `ios/` (XcodeGen `project.yml`, app target `Antigravity`, simulator build verified by `ios-build.yml` on `macos-latest`).
- **Shared cross-platform assets:** decodes `shared/web/in-app-hosts.json` from the app bundle (`Policy.swift`: allowlisted navigation, external links to Safari, unsafe schemes blocked) and bundles `shared/web/hide-web-header.js` as a `WKUserScript` (origin-gated, localStorage-backed setting, toggle in the Settings sheet).
- **Parity MVP:** fullscreen dark `WKWebView` shell, in-place OAuth popups, allowlisted external routing, native JS alert/confirm/prompt dialogs, Settings sheet (Hide web header, Reload page, version/about).
- **Caveats:** compiled in macOS CI only (no local Xcode on Windows); no device signing, TestFlight/App Store packaging, downloads, offline recovery, or custom icon yet. See `ios/README.md` and `docs/CROSS_PLATFORM.md`.

## Desktop preview - v0.1.0 (`desktop-v0.1.0`, Tauri v2)
- **New: Desktop shell (`desktop/`, Tauri v2 v0.1.0 preview):**
  - Chrome-free window for `https://antigravity.google.com/` using system WebViews (WebView2 / WKWebView / WebKitGTK); Windows release executable is ~3.1 MB.
  - Shared allowlist navigation policy (`shared/web/in-app-hosts.json`): in-app hosts stay in the WebView, external http(s) links open in the default browser, unsafe schemes are blocked; in-app OAuth popups open in popup Tauri windows via shared `NewWindowFeatures`.
  - Native menu (Home, Reload, Back/Forward, Fullscreen, Edit clipboard actions) and persistent opt-in **Hide web header** toggle (`Cmd/Ctrl+Shift+H`) backed by `settings.json`, mirroring state into `localStorage` and using the shared origin-gated `hide-web-header.js`.
  - Downloads saved to the system Downloads folder with sanitized, collision-safe filenames; no IPC commands exposed to remote pages; dark window palette.
  - 8 Rust unit tests (`cargo test`) and a hidden `--smoke-test` mode (verified locally: release exe loaded the start URL and exited 0).
  - Published as [**Antigravity Desktop v0.1.0 (preview)**](https://github.com/alasir1/Antigravity-Android-Client/releases/tag/desktop-v0.1.0) with Windows x64 NSIS, Linux x64 `.deb`/AppImage, and macOS arm64 `.dmg`/`.zip` assets + `.sha256` files built on CI.
- **Shared shell assets (`shared/`):** host policy JSON, origin-gated header hider, and scroll-state tracker with documented contracts for current/future platforms. Android currently keeps inline copies; migrating it to load the shared assets is on the roadmap.
- **CI:** new `desktop-build.yml` workflow runs Rust tests and builds Tauri bundles on Windows (NSIS), Linux (`.deb` + AppImage), and macOS (`.app` + `.dmg`), uploading artifacts.
- **Docs:** new `docs/CROSS_PLATFORM.md` (parity matrix, shared contracts, iOS plan) and `desktop/README.md`; README is now multi-platform with a desktop preview section.

## 1.5.0-rc.5 (versionCode 14)
- **Copy page link & Print / Save as PDF** (`Settings → This page`): copy the current `https://` URL to clipboard or export any conversation/report/diff straight to PDF via Android's native `PrintManager` (zero extra permissions, zero new dependencies).
- **Quick Text zoom reset:** tap the zoom percentage readout in Settings to snap back to `100%`.
- **RFC 5987 remote downloads + `Referer`:** remote downloads now prefer `ShellHelpers.fileNameFromContentDisposition` (`filename*=UTF-8''...`) over `URLUtil.guessFileName`, send `Referer` when available, and log download starts/failures in Diagnostics.
- **Origin-scoped scroll tracker:** `applyScrollTracker()` now runs only on in-app hosts (`ShellHelpers.isInAppUri`), resetting `webCanScrollUp` when leaving.
- **Complete `Clear site data` reset:** now also clears `sessionMicOrigins` and `webCanScrollUp`, refreshing the mic row summary.
- **Settings & Diagnostics polish:** added a `1dp` divider beneath the sticky Settings header so scrolled items don't clip flush against the subtitle, aligned the subtitle to `Antigravity Android Client`, clarified prerelease update status (`Running prerelease · latest stable v1.4.1`), and added a non-sensitive `Settings:` snapshot line to Diagnostics.
- **Tests:** 24 JVM unit tests (adds `isPrereleaseVersion` and `pickRemoteFileName`).

## 1.5.0-rc.4 (versionCode 13)
- **Pull-to-refresh no longer hijacks scrolling back up:** Antigravity's SPA scrolls inside inner panes (e.g., `.ga-content` with `overflow-y: auto`) instead of the WebView viewport, so `WebView.canScrollVertically(-1)` always reported "at top" and `SwipeRefreshLayout` intercepted every downward drag. A lightweight injected JS scroll tracker reports via a tiny `@JavascriptInterface` bridge (`setCanScrollUp`) whenever the window or any inner vertical scroll container is scrolled away from the top; `SwipeRefreshLayout.setOnChildScrollUpCallback` now blocks pull-to-refresh until every vertical scroller is actually at the top.
  - Handles dynamically added/removed scroll containers, window/document scrolling, touch-start refreshes, and idempotent re-injection on `onPageCommitVisible`/`onPageFinished`; the bridge is exposed only to the main WebView and only toggles a boolean.
  - Tracker script verified in headless Chrome (inner pane scroll, back to top, dynamic elements, removal cleanup, window scroll, re-injection).
- **Includes everything from v1.5.0-rc.3:** origin-scoped Hide web header, live system light/dark repaint (`onConfigurationChanged`), green Linux CI, and Node 24-native GitHub Actions.

## 1.5.0-rc.3 (versionCode 12)
- **Origin-scoped Hide web header:** `applyHeaderHider()` now injects CSS/`MutationObserver` strictly on `https://antigravity.google.com` (and subdomains) via `ShellHelpers.isTrustedMediaOrigin`, never inside Google or GitHub OAuth pages. Disabling still reverts anywhere it may have been injected.
- **Live system theme repaint:** added `onConfigurationChanged()` triggering `kickWebViewDraw()` so switching Android Light ↔ Dark mode updates WebView content immediately without Activity recreation.
- **CI modernization & green smoke tests:** includes the Linux verification-metadata fixes (`kotlinx-coroutines-bom` 1.8.0 POM, `junit-bom` 5.9.2 module) and upgrades all GitHub Actions across all 3 workflows to verified Node 24-native commit SHAs (`actions/checkout` `v7.0.1`, `actions/setup-java` `v6.3.0`, `gradle/actions` `v6.5.0`, `actions/upload-artifact` `v7.0.2`).
- **Includes** system light/dark theme following (`android:isLightTheme` via `values/` and `values-night/`) introduced after `rc.2`.

## 1.5.0-rc.2 (versionCode 11)
- **Navigation guard — fixes intermittent stray Chrome Custom Tabs during sessions:**
  - New gesture-aware `ShellHelpers.decideNavigation` routing policy for `shouldOverrideUrlLoading`: Custom Tabs now open only for **user-tapped main-frame links**, tapped popup links, and explicit actions.
  - Iframe/subframe navigations never leave the WebView. Automatic main-frame `http(s)` navigations (redirects, OAuth callbacks, preview/script navigations) now load in the WebView with the app's own cookies instead of launching Chrome Custom Tabs over the app.
  - Automatic non-web scheme launches are blocked; `intent://` `browser_fallback_url` URLs load in the originating WebView instead of a Custom Tab.
  - Diagnostics records every Custom Tab handoff (`custom tab opened [source] <url>`) plus automatic external navigations kept in the WebView or blocked, so any recurrence is traceable.
- **Web content follows system light/dark theme:** `Theme.AntigravityShell` now resolves `android:isLightTheme` from the system night mode (`values/` = true, `values-night/` = false) while keeping every shell color dark. Android WebView derives `prefers-color-scheme` from that flag, so Antigravity's **Appearance → Theme → System** setting now tracks Android's light/dark setting (and updates live when the system theme changes) instead of being pinned to dark.
- **Hide web header** (Settings → Appearance, opt-in, default off): best-effort injected CSS + `MutationObserver` that hides Antigravity's in-page `.app-brand` workspace bar (workspace switcher, search/gear/refresh/feedback/profile strip); reverted instantly when toggled off. Site redesigns may change the selector.
- **CI fix:** added Linux/macOS `aapt2` and Linux-resolved Maven metadata (`guava-parent` 33.3.1-jre POM, `junit-bom` 5.10.2 / 5.11.0-M2 `.module`) checksums to `gradle/verification-metadata.xml`, restoring GitHub Actions dependency verification, the reproducible-build check, and automatic tag-release publishing.
- **Tests:** 22 JVM unit tests (adds a `decideNavigation` routing matrix) and 3 Espresso instrumentation smoke tests wired to an API 34 emulator workflow.
- **APK size:** ~1.05 MB release build (1,050,538 bytes, R8-minified, about 1 MB), signed with the permanent release keystore.

## 1.5.0-rc.1 (versionCode 10)
- **RC polish:**
  - Fixed semver prerelease comparison in `ShellHelpers.isNewerVersion()` so RC/beta builds receive update notifications for newer RCs and final stable releases (`1.5.0-rc.1 < 1.5.0-rc.2 < 1.5.0`).
  - Updated `build-apk.yml` to mark hyphenated version tags (`-rc`, `-beta`, `-alpha`) as GitHub **prereleases** so they never hijack `releases/latest`.
  - Fixed pinned `gradle/actions` SHA across all 3 workflows to true commit SHA `748248ddd2a24f49513d8f472f81c3a07d4d50e1` (`v4.4.4`, previously a nested annotated tag object).
  - Updated `obtainium.json` app name to `Antigravity Android Client`.
- **Chrome Custom Tabs:** outbound non-OAuth `http(s)` links now open in dark-themed Chrome Custom Tabs (`#0B0D12` toolbar/navigation bar, dark color scheme, fade animations) via `androidx.browser`, keeping real-browser security and shared cookies; falls back to a standard `ACTION_VIEW` browser when Custom Tabs aren't supported. GitHub links from the main frame open in Custom Tabs while GitHub OAuth popups still stay in-app.
- **Camera capture for image uploads:** file inputs that explicitly accept images (`image/*`, image MIME types, or image extensions — never `*/*` or empty accept) and aren't multi-select now offer a **Camera** entry in the chooser via `ACTION_IMAGE_CAPTURE` + `EXTRA_INITIAL_INTENTS` and a scoped `FileProvider` cache URI; captures expire after 24h and placeholders are deleted on cancel/gallery pick.
- **Chrome-free Settings sheet** (launcher shortcut **Settings**, `Ctrl/Cmd+,`, or `ACTION_OPEN_SETTINGS`): dark bottom sheet with handle, 640dp tablet cap, scroll cap for short screens, and ripple rows/switches.
  - **Desktop site** toggle: desktop Linux Chrome UA + `Sec-CH-UA` at the live Chromium version, wide viewport/overview mode, and pinch zoom; persisted and applied to open popups.
  - **Keep screen on** toggle: holds `FLAG_KEEP_SCREEN_ON` during long agent runs (merged with fullscreen video state).
  - **App lock** (opt-in): `BiometricPrompt` (`BIOMETRIC_WEAK` + device credential on Android 11+; strong biometrics + `KeyguardManager` credential fallback on Android 8–10), locks on background, adds `FLAG_SECURE` to block previews/screenshots, dismisses popups/pickers/sheet/JS dialogs beneath the lock, and self-disables safely if the device screen lock is removed.
  - **Clear site data** with confirmation: clears cookies, WebStorage, HTTP auth, cache, and history, then reloads the landing page after cookie removal completes.
  - **Diagnostics & bug report:** copy/share a monospace report with app name/version/versionCode, Android release/API, device, current WebView package + version, supported WebKit features, and the sanitized current `https` URL (query/fragment stripped).
  - **Check for updates:** lightweight non-blocking GitHub Releases check (`api.github.com/repos/alasir1/Antigravity-Android-Client/releases/latest`, 24h success / 1h retry throttle, 5s connect + 6s read timeouts, GitHub-host-validated URLs) with inline status and a dismissible bottom notice for newer versions.
  - **Verified in-app update install:** release asset parsing (APK + `.apk.sha256`), `DownloadManager` into app-specific storage, SHA-256 verification, package/versionCode check, signing-certificate match against the installed app, unknown-sources permission flow with auto-resume, installer handoff via `FileProvider`, clear failure dialogs, and release-page fallback.
- **Post-export actions & video capture:** successful `blob:`/`data:` exports now show a dismissible bottom notice with **Open** and **Share** actions using the saved MediaStore/FileProvider URI (legacy public Downloads exposed via a scoped `external-path` entry); image-capture prompts also support opt-in `video/*` capture via `ACTION_VIDEO_CAPTURE` + `.mp4` temp URI.
  - **App lock upgrades:** configurable grace period (Immediately / 30s / 2m / 5m, default 30s), `ACTION_SCREEN_OFF` immediate lock, **Lock now**, re-authentication before **Clear site data**, and suppression of lock during camera/file-picker/credential/update flows.
  - **Find in page & page actions:** floating dark find bar (`Ctrl/Cmd+F`, `findAllAsync`, live `n/total` count, prev/next, `Esc` or Back closes, cleared on navigation), Settings **Share page** / **Open in browser** rows, and four dynamic launcher shortcuts (Share page, Open in browser, Reload fresh, Settings) with title-aware labels and shortcut-usage reporting.
  - **Local-only crash & event diagnostics:** `ShellApplication` installs an uncaught-exception logger and a 40-entry app-private event ring buffer (renderer losses, main-frame/SSL errors, mic decisions, update checks/downloads, lock events); Diagnostics includes Recent events and Last crash, and **Clear diagnostic logs** wipes both.
  - **Per-origin microphone consent:** OS permission first, then an in-app prompt (Allow once / Allow for session / Deny) tied to the trusted origin, with a Settings row showing session state and resetting it.
  - **Display & accessibility:** **AMOLED black** (pure-black main/offline/lock/popup backgrounds, AMOLED sheet and dialog surfaces), **Text zoom** slider (75–150%, live), heading semantics on section headers, RTL-aware chevrons, and decorative views hidden from accessibility.
  - **Performance & startup:** `setRendererPriorityPolicy(RENDERER_PRIORITY_IMPORTANT, true)`, lazy inflation of notice/lock/find UI, checked-in `baseline-prof.txt` merged into the ART profile, and idle Custom Tabs `warmup()` with lifecycle-safe unbind.
  - **Reproducible builds & supply chain:** `dependenciesInfo` disabled for byte-identical clean rebuilds (verified locally: identical SHA-256), CI rebuild-and-compare check, `gradle-wrapper-validation.yml`, SHA-pinned actions, Dependabot config, plus `docs/DISTRIBUTION.md`, fastlane icon/feature graphic/screenshots, and F-Droid/IzzyOnDroid/Obtainium notes.
- **WebView version floor:** when Android System WebView is older than major 100, a dismissible bottom notice shows the detected version with an **Update** action to the Play Store; dismissed per major version.
- **Distribution readiness:** added `fastlane/metadata/android/en-US/` (title, short/full description, versionCode 10 changelog, images) and `obtainium.json` (Obtainium/GitHub source import) plus README install/update/privacy docs; bug report template now points at in-app diagnostics.
- **Dependencies:** `androidx.browser:browser:1.10.0`, `androidx.biometric:biometric:1.4.0`; Android test stack (`androidx.test` 1.7.0 / ext:junit 1.3.0 / Espresso 3.7.0).
- **Tests:** 21 JVM unit tests (adds SHA-256 hex, checksum parsing, desktop UA, WebView major parsing, explicit-image/video accept matching, main-frame vs popup GitHub routing, version comparison) and 3 Espresso instrumentation smoke tests (settings toggles, diagnostics content, clear-data confirmation) wired to an API 34 emulator CI workflow.
- **APK size:** ~1.05 MB release build (1,045,826 bytes, R8-minified, about 1 MB).

## 1.4.1 (versionCode 9)
- **Fix (black screen on cold launch):** removed `OFF_SCREEN_PRERASTER` and experimental `SPECULATIVE_LOADING` (which could leave WebView's initial hardware compositor tiles blank over a black background until the window resized/rotated — verified on emulator via `uiautomator` + pixel sampling where the full DOM was loaded beneath a solid `#000000` canvas). Added `kickWebViewDraw()` on splash exit, `onPageCommitVisible`, `onPageFinished`, and `onResume()`, plus `webView.onResume()` when returning to the foreground.

## 1.4.0 (versionCode 8)
- **Redesigned launcher & splash icon:** replaced the flat placeholder triangle with an original sculpted aurora ribbon arch + levitating zero-G core orb, specular crown highlight, ambient halos, deep midnight nebula backdrop with subtle orbital ring and star flecks, and a dedicated single-tone `ic_launcher_monochrome.xml` silhouette for Android 13–17 Material You themed icons.

## 1.3.3 (versionCode 7)
- **Fix (found on emulator):** retrying from the offline screen now keeps the dark recovery overlay up (with the accent loading bar gliding above it) until the real HTTPS page actually commits, eliminating the brief flash of Chromium's built-in "Webpage not available" error page.
- **Fix:** added an 800 ms settle delay and debounce to automatic retry on network reconnect so DNS is ready before retrying.

## 1.3.2 (versionCode 6)
- **Fix (found on emulator):** the offline/SSL recovery screen now recalculates its centered `360dp` column padding via `OnLayoutChangeListener` on rotation, split-screen, or foldable resize, instead of locking to the launch width.
- **Hardening:** `blob:` exports now reject files larger than 256 MB before calling `blob.arrayBuffer()` (preventing renderer OOMs on oversized exports), marked `BlobTransfer.stream` `@Volatile`, and guarded `request.origin` against nulls on older WebViews.
- **Verified live on Android 16 emulator (`WebView 128.0.6613.88`):** cold launch, Google OAuth sign-in screen (no embedded-WebView block), loading progress bar, offline recovery screen (portrait + landscape), auto-retry on network restore, launcher shortcut registration (`reload_fresh`), and landscape rotation with zero crashes.

## 1.3.1 (versionCode 5)
- **Security:** microphone access (voice input) is now granted only to the app's own HTTPS origin (`antigravity.google.com` and its subdomains). Previously any page loaded in the shell, including popups and embedded third-party frames, could be granted the mic once the app held `RECORD_AUDIO`. Covered by a new unit test (`isTrustedMediaOrigin`, 13 tests total).
- **Fix:** a `target="_blank"` / `window.open` link to an external site no longer leaves a blank full-screen popup behind; the link is handed to the system browser and the empty popup is closed. OAuth popups (Google/GitHub) are unaffected and stay in-app.

## 1.3.0 (versionCode 4)
- Added in-page export support: `blob:` downloads are streamed out of the page in base64 chunks via `evaluateJavascript` and saved natively, and `data:` URLs are decoded in Kotlin (no longer rejected as unsupported).
- Exports land in public `Downloads` with collision-safe filenames and MIME-aware default names: MediaStore `Downloads` on Android 10+ (zero storage permission) and the legacy Downloads directory + media scan on Android 8.0–9.0 (after `WRITE_EXTERNAL_STORAGE`).
- Added automatic retry when the default network becomes available while the offline screen is showing (SSL failures still require an explicit Retry).
- Added hardware-keyboard shortcuts: `Ctrl/Cmd+R` or `F5` reload, `Ctrl/Cmd+Shift+R` clears cache and reloads, and `Alt+←`/`Alt+→` navigate history.
- Added dark-themed native JS dialogs (`alert`, `confirm`, `prompt`, `beforeunload`) using the page host as the title, replacing WebView's default dialogs.
- Hardened external link handling: `CATEGORY_BROWSABLE` on all outbound `ACTION_VIEW` intents, blocked `file:`/`content:`/`javascript:`/`about:` navigation, safe `intent://` fallbacks, and **Open in browser** now shows a browser chooser that excludes this shell (via `<queries>` package visibility).
- File chooser now honors `MODE_OPEN_MULTIPLE` (`EXTRA_ALLOW_MULTIPLE`), and file-upload callbacks are cleaned up on renderer or activity teardown.
- Fixed WebView state restore falling back to the last secure URL when `restoreState()` returns no history after process death.
- Popups now fill the window with transparent system bars/light icons, are tracked and dismissed cleanly on activity destruction, and cancel any in-flight blob export from the popup.
- Fullscreen video/custom views keep the screen on; WebView pauses/resumes with the activity lifecycle; debug builds enable `chrome://inspect` WebView debugging.
- Extracted pure helpers (`ShellHelpers.kt`) with 12 JVM unit tests (`testDebugUnitTest`); CI now runs tests on push/PR and works even when `gradlew` loses its executable bit.
- Switched base theme to `Theme.AppCompat.NoActionBar` so dialogs and widgets stay dark regardless of system light/dark mode.
- UI/UX polish pass (no persistent chrome — the shell stays fullscreen while you work):
  - Redesigned offline/SSL screen: circular emblem badge (cloud-off or lock icon), distinct copy for connectivity, generic load, and SSL failures, a muted monospace error-code caption, a centered max-360dp column that scrolls cleanly in landscape or with large font scales, and full-width 52dp pill buttons (accent gradient primary, outlined secondary) with a soft fade-and-rise entrance.
  - Loading bar is now 3dp with a subtle track and blue gradient, animates progress smoothly (`setProgress(progress, true)`), and fades in/out instead of popping.
  - Splash screen holds until the first content commit (1.2s max) and exits with a fade/zoom, so the brand mark is visible at launch and the shell is pure content afterwards.
  - Custom rounded dark surface for JS dialogs (`bg_dialog.xml`) with matching accent controls; popup windows fade in/out; accent-tinted overscroll edge effect; `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`/`SHORT_EDGES` for true edge-to-edge across orientations.
  - Pressing Back while the error screen is visible hides it immediately before navigating history; error screen auto-retry ignores taps after dismissal; fullscreen transitions fade in.
- Added dark-themed pull-to-refresh (`SwipeRefreshLayout`) to reconnect after the controlled computer wakes/unlocks; spinner auto-stops on finish/error and is disabled while in fullscreen.
- Foreground resume now retries a visible non-SSL recovery screen once when connectivity is available; WebView JS timers are no longer paused with the activity so live sessions can keep heartbeating through brief screen-off (cookies still flush on pause).
- Clarified remote-host limits in README/CHANGELOG and added the awake-and-unlocked reminder to the generic load-failure message; the shell cannot bypass a host lock screen or wake a sleeping/hibernated computer.

## 1.2.0 (versionCode 3)
- Added explicit `network_security_config.xml` enforcing HTTPS-only (`cleartextTrafficPermitted="false"`) with system CAs.
- Added launcher app shortcut **Reload fresh** (clears WebView cache and reloads).
- Added `onRenderProcessGone` recovery so low-memory renderer kills recreate the WebView instead of crashing the app.
- Added thin accent loading progress bar at the top edge (`onProgressChanged`).
- Added fullscreen custom view support (`onShowCustomView` / `onHideCustomView`) with immersive system bars and back-to-exit.
- Added safe `intent://` link handling (clears `component`/`selector`, enforces `CATEGORY_BROWSABLE`, falls back to `browser_fallback_url`).
- Added safe main-frame SSL error recovery (`handler.cancel()` + dedicated error message) and **Open in browser** secondary action on the offline screen.
- Styled offline recovery buttons with Material-style dark/accent rounded pill ripples (`48dp` minimum touch targets) and extracted all UI strings to `strings.xml`.
- Added `data_extraction_rules.xml` and `backup_rules.xml` excluding session/cookie data from cloud backups and device transfers.
- Moved adaptive icon XMLs from `mipmap-anydpi-v26/` to `mipmap-anydpi/` (`minSdk = 26`), set explicit `android:autoVerify="false"`, and marked `tools:targetApi="tiramisu"` for `enableOnBackInvokedCallback`.
- Removed deprecated/restricted `REQUESTED_WITH_HEADER_ALLOW_LIST` call (`webkit:1.18.0` restricts it to the library group) and opted into `SPECULATIVE_LOADING` cleanly; wrapped optional WebKit calls in `runCatching`.

## 1.1.0 (versionCode 2)
- Upgraded to `compileSdk = 37` and `targetSdk = 37` (Android 17) while retaining `minSdk = 26` (Android 8.0 Oreo).
- Updated AndroidX libraries (`core-ktx:1.20.0`, `core-splashscreen:1.2.0`, `activity-ktx:1.13.1`, `appcompat:1.8.0`, `webkit:1.18.0`).
- Added native dark Splash Screen (`Theme.AntigravityShell.Starting`).
- Added dynamic predictive back gesture (`android:enableOnBackInvokedCallback="true"` + `ComponentDialog` popups).
- Added `displayCutout()` inset handling and disabled forced nav bar contrast scrim on Android 10+.
- Added API 26–28 runtime `WRITE_EXTERNAL_STORAGE` guard for `DownloadManager`.
- Added offline recovery overlay and feature-gated WebKit enhancements (`BACK_FORWARD_CACHE`, `SPECULATIVE_LOADING`, `HYPERLINK_CONTEXT_MENU_ITEMS`, `OFF_SCREEN_PRERASTER`, `SAFE_BROWSING_ENABLE`, `REQUESTED_WITH_HEADER_ALLOW_LIST`).

## 1.0.0 (versionCode 1)
- Initial native WebView shell for `https://antigravity.google.com/` with UA/`Sec-CH-UA` alignment, OAuth popup dialogs, file uploads, voice input, downloads, adaptive/monochrome icons, and GitHub Actions CI.
