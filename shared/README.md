# Shared shell assets

Platform-neutral pieces shared by the Antigravity shell clients:

| File | Purpose | Used by |
| :--- | :--- | :--- |
| `web/in-app-hosts.json` | Host allowlist, trusted app origins, and Android's main-frame GitHub exclusion. | Desktop (`desktop/src-tauri/src/policy.rs` parses it directly); mirrored by Android's pure-JVM `ShellHelpers.kt`. |
| `web/hide-web-header.js` | Idempotent, reversible hiding of Antigravity's in-page `.app-brand` workspace strip. Self-gated to `https://antigravity.google.com` (and subdomains). Function expression: evaluate `(<file>)(enabled)`. | Desktop (init script + menu toggle) and Android (`MainActivity` loads it from assets packaged from `shared/web/`). |
| `web/scroll-state.js` | Reports whether the window or any inner vertical scroll pane is scrolled away from the top, through a `setCanScrollUp(boolean)` JS bridge. Function expression: evaluate `(<file>)('<bridgeName>')`. | Android main WebView (assets + `ScrollStateBridge`); bundled contract for desktop/mobile reuse. |

## Parity notes

- **In-app hosts:** `antigravity.google.com`, Google sign-in hosts, `*.google.com`, `*.googleusercontent.com`, and GitHub (in popups; Android main-frame GitHub links open in Custom Tabs, desktop keeps GitHub in the WebView because its navigation callback has no user-gesture signal).
- **Header hiding:** desktop persists the opt-in toggle in its app config directory and mirrors it into `localStorage` under `__agShellHideHeader` so reloads apply before paint via the initialization script. Never injects into OAuth pages.
- **Scroll tracking:** pull-to-refresh on Android only arms when `setCanScrollUp(false)` was reported for the current page state.
