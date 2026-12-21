//! Navigation and popup policy shared with the Android shell through
//! `shared/web/in-app-hosts.json`.

use std::sync::OnceLock;

use serde::Deserialize;
use tauri::Url;

const POLICY_JSON: &str = include_str!("../../../shared/web/in-app-hosts.json");

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
struct HostPolicy {
    in_app_hosts: Vec<String>,
    in_app_suffixes: Vec<String>,
    trusted_app_hosts: Vec<String>,
    /// Kept in the shared file for Android's main-frame GitHub routing. The desktop shell keeps
    /// GitHub inside the WebView because its navigation callback has no user-gesture signal.
    #[allow(dead_code)]
    main_frame_excluded_hosts: Vec<String>,
}

fn policy() -> &'static HostPolicy {
    static POLICY: OnceLock<HostPolicy> = OnceLock::new();
    POLICY.get_or_init(|| serde_json::from_str(POLICY_JSON).expect("valid shared host policy"))
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum NavAction {
    /// Load the URL in the current WebView.
    LoadInWebview,
    /// Open the URL in the user's default browser and block the in-app navigation.
    OpenExternal,
    /// Drop the navigation without handing it to another application.
    Block,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum PopupAction {
    /// Open the URL in an in-app Tauri popup window (keeps OAuth sessions in the app's WebView).
    InAppWebview,
    /// Open the URL in the user's default browser.
    OpenExternal,
    /// Deny the popup.
    Block,
}

fn normalized_host(url: &Url) -> Option<String> {
    let host = url.host_str()?;
    Some(host.trim_end_matches('.').to_ascii_lowercase())
}

fn host_matches(host: &str, hosts: &[String], suffixes: &[String]) -> bool {
    hosts.iter().any(|candidate| candidate.eq_ignore_ascii_case(host))
        || suffixes
            .iter()
            .any(|suffix| host.ends_with(&suffix.to_ascii_lowercase()))
}

/// True when the URL belongs to the app's allowlisted hosts (Antigravity, Google sign-in,
/// Google content, and GitHub for OAuth popups).
pub fn is_in_app_url(url: &Url) -> bool {
    let scheme = url.scheme().to_ascii_lowercase();
    if scheme != "https" && scheme != "http" {
        return false;
    }
    let Some(host) = normalized_host(url) else {
        return false;
    };
    let policy = policy();
    host_matches(&host, &policy.in_app_hosts, &policy.in_app_suffixes)
}

/// True only for the Antigravity web app's own HTTPS origin (and subdomains).
pub fn is_trusted_app_url(url: &Url) -> bool {
    if url.scheme() != "https" {
        return false;
    }
    let Some(host) = normalized_host(url) else {
        return false;
    };
    policy().trusted_app_hosts.iter().any(|trusted| {
        let trusted = trusted.to_ascii_lowercase();
        host == trusted || host.ends_with(&format!(".{trusted}"))
    })
}

/// Main-frame navigation policy. In-app hosts stay in the WebView; external web and
/// contact/messaging links go to the system browser/mail client; unsafe schemes are blocked.
pub fn decide_navigation(url: &Url) -> NavAction {
    let scheme = url.scheme().to_ascii_lowercase();
    match scheme.as_str() {
        "https" | "http" => {
            if is_in_app_url(url) {
                NavAction::LoadInWebview
            } else {
                NavAction::OpenExternal
            }
        }
        "mailto" | "tel" | "sms" | "market" => NavAction::OpenExternal,
        "about" | "blob" | "data" | "tauri" => NavAction::LoadInWebview,
        _ => NavAction::Block,
    }
}

/// `window.open` / `target="_blank"` policy. In-app hosts (OAuth, GitHub sign-in) open in an
/// in-app popup window; external web links open in the system browser; script-like schemes are
/// denied.
pub fn decide_popup(url: &Url) -> PopupAction {
    let scheme = url.scheme().to_ascii_lowercase();
    match scheme.as_str() {
        "https" | "http" => {
            if is_in_app_url(url) {
                PopupAction::InAppWebview
            } else {
                PopupAction::OpenExternal
            }
        }
        "mailto" | "tel" | "sms" => PopupAction::OpenExternal,
        _ => PopupAction::Block,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn url(raw: &str) -> Url {
        Url::parse(raw).expect("valid test URL")
    }

    #[test]
    fn matches_shared_in_app_hosts() {
        assert!(is_in_app_url(&url("https://antigravity.google.com/")));
        assert!(is_in_app_url(&url("https://accounts.google.com/o/oauth2/v2/auth")));
        assert!(is_in_app_url(&url("https://foo.googleusercontent.com/abc")));
        assert!(is_in_app_url(&url("https://github.com/login/oauth/authorize")));
        assert!(is_in_app_url(&url("http://antigravity.google.com/")));

        assert!(!is_in_app_url(&url("https://evilgoogle.com/")));
        assert!(!is_in_app_url(&url("https://google.com.evil.example/")));
        assert!(!is_in_app_url(&url("https://example.com/")));
        assert!(!is_in_app_url(&url("https://antigravity.google/")));
        assert!(!is_in_app_url(&url("ftp://antigravity.google.com/")));
    }

    #[test]
    fn trusted_origin_is_antigravity_https_only() {
        assert!(is_trusted_app_url(&url("https://antigravity.google.com/")));
        assert!(is_trusted_app_url(&url("https://app.antigravity.google.com/chat")));

        assert!(!is_trusted_app_url(&url("http://antigravity.google.com/")));
        assert!(!is_trusted_app_url(&url("https://accounts.google.com/")));
        assert!(!is_trusted_app_url(&url("https://antigravity.google/")));
        assert!(!is_trusted_app_url(&url("https://antigravity.google.com.evil.example/")));
    }

    #[test]
    fn navigation_policy_routes_in_app_and_external_urls() {
        assert_eq!(
            decide_navigation(&url("https://antigravity.google.com/")),
            NavAction::LoadInWebview
        );
        assert_eq!(
            decide_navigation(&url("https://accounts.google.com/ServiceLogin")),
            NavAction::LoadInWebview
        );
        assert_eq!(decide_navigation(&url("about:blank")), NavAction::LoadInWebview);
        assert_eq!(
            decide_navigation(&url("https://example.com/docs")),
            NavAction::OpenExternal
        );
        assert_eq!(
            decide_navigation(&url("https://antigravity.google/")),
            NavAction::OpenExternal
        );
        assert_eq!(
            decide_navigation(&url("mailto:test@example.com")),
            NavAction::OpenExternal
        );
        assert_eq!(decide_navigation(&url("javascript:alert(1)")), NavAction::Block);
        assert_eq!(decide_navigation(&url("file:///etc/passwd")), NavAction::Block);
    }

    #[test]
    fn popup_policy_keeps_oauth_in_app_and_blocks_script_schemes() {
        assert_eq!(
            decide_popup(&url("https://accounts.google.com/o/oauth2/v2/auth")),
            PopupAction::InAppWebview
        );
        assert_eq!(
            decide_popup(&url("https://github.com/login/oauth/authorize")),
            PopupAction::InAppWebview
        );
        assert_eq!(
            decide_popup(&url("https://example.com/")),
            PopupAction::OpenExternal
        );
        assert_eq!(decide_popup(&url("about:blank")), PopupAction::Block);
        assert_eq!(decide_popup(&url("javascript:alert(1)")), PopupAction::Block);
    }
}
