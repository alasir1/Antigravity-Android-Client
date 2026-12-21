#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod policy;

use std::fs;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::Mutex;

use serde::{Deserialize, Serialize};
use tauri::menu::{Menu, MenuItem, PredefinedMenuItem, Submenu};
use tauri::tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent};
use tauri::utils::config::Color;
use tauri::webview::{DownloadEvent, NewWindowResponse, PageLoadEvent};
use tauri::{
    AppHandle, Manager, Theme, Url, WebviewUrl, WebviewWindow, WebviewWindowBuilder,
};

const APP_NAME: &str = "Antigravity Desktop";
const WINDOW_LABEL: &str = "main";
const START_URL: &str = "https://antigravity.google.com/";
const RELEASES_URL: &str = "https://github.com/alasir1/Antigravity-Android-Client/releases";
const REPO_URL: &str = "https://github.com/alasir1/Antigravity-Android-Client";
const SETTINGS_FILE: &str = "settings.json";
const HIDE_HEADER_STORAGE_KEY: &str = "__agShellHideHeader";
const HIDE_HEADER_SCRIPT: &str = include_str!("../../../shared/web/hide-web-header.js");
const DARK_BG: Color = Color(11, 13, 18, 255);
const MIN_ZOOM: f64 = 0.5;
const MAX_ZOOM: f64 = 2.5;

static POPUP_COUNTER: AtomicU64 = AtomicU64::new(1);

#[derive(Debug, Default, Serialize, Deserialize)]
struct Settings {
    #[serde(default)]
    hide_web_header: bool,
}

struct AppState {
    hide_web_header: Mutex<bool>,
    zoom: Mutex<f64>,
}

fn focus_main_window(app: &AppHandle) {
    if let Some(window) = app.get_webview_window(WINDOW_LABEL) {
        let _ = window.unminimize();
        let _ = window.show();
        let _ = window.set_focus();
    }
}

fn toggle_main_window(app: &AppHandle) {
    if let Some(window) = app.get_webview_window(WINDOW_LABEL) {
        let visible = window.is_visible().unwrap_or(true);
        let minimized = window.is_minimized().unwrap_or(false);
        if visible && !minimized {
            let _ = window.hide();
        } else {
            let _ = window.unminimize();
            let _ = window.show();
            let _ = window.set_focus();
        }
    }
}

fn apply_zoom(app: &AppHandle, zoom: f64) {
    let clamped = zoom.clamp(MIN_ZOOM, MAX_ZOOM);
    if let Ok(mut guard) = app.state::<AppState>().zoom.lock() {
        *guard = clamped;
    }
    for window in app.webview_windows().values() {
        let _ = window.set_zoom(clamped);
    }
}

fn adjust_zoom(app: &AppHandle, delta: f64) {
    let current = app
        .state::<AppState>()
        .zoom
        .lock()
        .map(|guard| *guard)
        .unwrap_or(1.0);
    apply_zoom(app, current + delta);
}

fn settings_path(app: &AppHandle) -> Option<PathBuf> {
    app.path()
        .app_config_dir()
        .ok()
        .map(|dir| dir.join(SETTINGS_FILE))
}

fn load_settings(app: &AppHandle) -> Settings {
    settings_path(app)
        .and_then(|path| fs::read_to_string(path).ok())
        .and_then(|raw| serde_json::from_str(&raw).ok())
        .unwrap_or_default()
}

fn save_settings(app: &AppHandle, settings: &Settings) {
    let Some(path) = settings_path(app) else {
        return;
    };
    if let Some(parent) = path.parent() {
        let _ = fs::create_dir_all(parent);
    }
    if let Ok(json) = serde_json::to_string_pretty(settings) {
        let _ = fs::write(path, json);
    }
}

/// Runs before page scripts on every navigation. Applies the persisted Hide web header state
/// before first paint when enabled; the shared script self-gates to the Antigravity HTTPS origin.
fn build_init_script() -> String {
    let mut script = String::new();
    script.push_str("(function(){var on=false;try{on=!!(window.localStorage&&window.localStorage.getItem('");
    script.push_str(HIDE_HEADER_STORAGE_KEY);
    script.push_str("')==='1');}catch(e){}");
    script.push_str(HIDE_HEADER_SCRIPT.trim());
    script.push_str("(on);})();");
    script
}

/// Builds a one-shot script that mirrors the native Hide web header setting into the page's
/// localStorage and applies/reverts the shared header hider immediately.
fn hide_header_eval(enabled: bool) -> String {
    let mut script = String::new();
    script.push_str("(function(){try{window.localStorage.setItem('");
    script.push_str(HIDE_HEADER_STORAGE_KEY);
    script.push_str("','");
    script.push_str(if enabled { "1" } else { "0" });
    script.push_str("');}catch(e){}");
    script.push_str(HIDE_HEADER_SCRIPT.trim());
    script.push_str("(");
    script.push_str(if enabled { "true" } else { "false" });
    script.push_str(");})();");
    script
}

fn apply_hide_header_to_window(window: &WebviewWindow, enabled: bool) {
    let Ok(url) = window.url() else {
        return;
    };
    if !policy::is_trusted_app_url(&url) {
        return;
    }
    let _ = window.eval(hide_header_eval(enabled));
}

fn sync_hide_header(window: &WebviewWindow) {
    let enabled = window
        .app_handle()
        .state::<AppState>()
        .hide_web_header
        .lock()
        .map(|guard| *guard)
        .unwrap_or(false);
    apply_hide_header_to_window(window, enabled);
}

fn set_hide_web_header(app: &AppHandle, enabled: bool) {
    let state = app.state::<AppState>();
    if let Ok(mut guard) = state.hide_web_header.lock() {
        *guard = enabled;
    }
    save_settings(
        app,
        &Settings {
            hide_web_header: enabled,
        },
    );
    for window in app.webview_windows().values() {
        apply_hide_header_to_window(window, enabled);
    }
}

/// Main-frame navigation handler: allowlisted hosts stay in the WebView, external links open in
/// the system browser, unsafe schemes are dropped.
fn handle_navigation(url: &Url) -> bool {
    match policy::decide_navigation(url) {
        policy::NavAction::LoadInWebview => true,
        policy::NavAction::OpenExternal => {
            let _ = open::that(url.as_str());
            false
        }
        policy::NavAction::Block => false,
    }
}

fn sanitize_file_name(raw: &str) -> String {
    let cleaned: String = raw
        .chars()
        .map(|ch| {
            if ch.is_ascii_alphanumeric() || matches!(ch, '.' | '-' | '_' | ' ') {
                ch
            } else {
                '_'
            }
        })
        .take(120)
        .collect();
    let trimmed = cleaned.trim().trim_matches('.').trim();
    if trimmed.is_empty() {
        "download".to_string()
    } else {
        trimmed.to_string()
    }
}

fn unique_download_path(dir: &Path, url: &Url) -> PathBuf {
    let raw_name = url
        .path()
        .rsplit('/')
        .next()
        .filter(|name| !name.is_empty())
        .unwrap_or("download");
    let name = sanitize_file_name(raw_name);
    let mut candidate = dir.join(&name);
    if !candidate.exists() {
        return candidate;
    }
    let path = Path::new(&name);
    let stem = path.file_stem().and_then(|value| value.to_str()).unwrap_or("download");
    let extension = path.extension().and_then(|value| value.to_str());
    for index in 1..10_000 {
        let file_name = match extension {
            Some(ext) => format!("{stem} ({index}).{ext}"),
            None => format!("{stem} ({index})"),
        };
        candidate = dir.join(file_name);
        if !candidate.exists() {
            return candidate;
        }
    }
    dir.join(format!("{stem}-{}", std::process::id()))
}

fn download_destination(app: &AppHandle, url: &Url, destination: &mut PathBuf) {
    let base = app
        .path()
        .download_dir()
        .or_else(|_| app.path().home_dir())
        .unwrap_or_else(|_| std::env::temp_dir());
    let _ = fs::create_dir_all(&base);
    *destination = unique_download_path(&base, url);
}

fn build_menu(app: &AppHandle) -> tauri::Result<Menu<tauri::Wry>> {
    let home = MenuItem::with_id(app, "home", "Home", true, None::<&str>)?;
    let reload = MenuItem::with_id(app, "reload", "Reload", true, Some("CmdOrCtrl+R"))?;
    let quit = PredefinedMenuItem::quit(app, Some("Quit"))?;
    let sep_file = PredefinedMenuItem::separator(app)?;

    let undo = PredefinedMenuItem::undo(app, None)?;
    let redo = PredefinedMenuItem::redo(app, None)?;
    let sep_edit_top = PredefinedMenuItem::separator(app)?;
    let cut = PredefinedMenuItem::cut(app, None)?;
    let copy = PredefinedMenuItem::copy(app, None)?;
    let paste = PredefinedMenuItem::paste(app, None)?;
    let select_all = PredefinedMenuItem::select_all(app, None)?;

    let back = MenuItem::with_id(app, "back", "Back", true, None::<&str>)?;
    let forward = MenuItem::with_id(app, "forward", "Forward", true, None::<&str>)?;
    let sep_view_top = PredefinedMenuItem::separator(app)?;
    let hide_header = MenuItem::with_id(
        app,
        "toggle_header",
        "Hide web header",
        true,
        Some("CmdOrCtrl+Shift+H"),
    )?;
    let zoom_in = MenuItem::with_id(app, "zoom_in", "Zoom In", true, None::<&str>)?;
    let zoom_out = MenuItem::with_id(app, "zoom_out", "Zoom Out", true, None::<&str>)?;
    let zoom_reset = MenuItem::with_id(app, "zoom_reset", "Reset Zoom", true, None::<&str>)?;
    let sep_view_bottom = PredefinedMenuItem::separator(app)?;
    let fullscreen = PredefinedMenuItem::fullscreen(app, None)?;

    let check_updates = MenuItem::with_id(
        app,
        "check_updates",
        "Check for updates (releases page)",
        true,
        None::<&str>,
    )?;
    let open_repo = MenuItem::with_id(app, "open_repo", "Project repository", true, None::<&str>)?;

    let file = Submenu::with_items(app, "File", true, &[&home, &reload, &sep_file, &quit])?;
    let edit = Submenu::with_items(
        app,
        "Edit",
        true,
        &[
            &undo,
            &redo,
            &sep_edit_top,
            &cut,
            &copy,
            &paste,
            &select_all,
        ],
    )?;
    let view = Submenu::with_items(
        app,
        "View",
        true,
        &[
            &back,
            &forward,
            &sep_view_top,
            &hide_header,
            &zoom_in,
            &zoom_out,
            &zoom_reset,
            &sep_view_bottom,
            &fullscreen,
        ],
    )?;
    let help = Submenu::with_items(app, "Help", true, &[&check_updates, &open_repo])?;
    Menu::with_items(app, &[&file, &edit, &view, &help])
}

fn main() {
    let smoke_test = std::env::args().any(|arg| arg == "--smoke-test");
    if smoke_test {
        std::thread::spawn(|| {
            std::thread::sleep(std::time::Duration::from_secs(30));
            eprintln!("[smoke] timed out waiting for page load");
            std::process::exit(2);
        });
    }
    tauri::Builder::default()
        .plugin(tauri_plugin_single_instance::init(|app, _args, _cwd| {
            focus_main_window(app);
        }))
        .menu(|app| build_menu(app))
        .on_menu_event(|app, event| {
            let id: &str = event.id().as_ref();
            match id {
                "home" => {
                    if let Some(window) = app.get_webview_window(WINDOW_LABEL) {
                        if let Ok(url) = Url::parse(START_URL) {
                            let _ = window.navigate(url);
                        }
                    }
                }
                "reload" => {
                    if let Some(window) = app.get_webview_window(WINDOW_LABEL) {
                        let _ = window.reload();
                    }
                }
                "back" => {
                    if let Some(window) = app.get_webview_window(WINDOW_LABEL) {
                        let _ = window.eval("history.back()");
                    }
                }
                "forward" => {
                    if let Some(window) = app.get_webview_window(WINDOW_LABEL) {
                        let _ = window.eval("history.forward()");
                    }
                }
                "toggle_header" => {
                    let current = app
                        .state::<AppState>()
                        .hide_web_header
                        .lock()
                        .map(|guard| *guard)
                        .unwrap_or(false);
                    set_hide_web_header(app, !current);
                }
                "zoom_in" => adjust_zoom(app, 0.1),
                "zoom_out" => adjust_zoom(app, -0.1),
                "zoom_reset" => apply_zoom(app, 1.0),
                "check_updates" => {
                    let _ = open::that(RELEASES_URL);
                }
                "open_repo" => {
                    let _ = open::that(REPO_URL);
                }
                _ => {}
            }
        })
        .setup(move |app| {
            let settings = load_settings(app.handle());
            app.manage(AppState {
                hide_web_header: Mutex::new(settings.hide_web_header),
                zoom: Mutex::new(1.0),
            });

            let popup_app = app.handle().clone();
            let download_app = app.handle().clone();
            let start_url = Url::parse(START_URL).expect("valid start URL");

            WebviewWindowBuilder::new(app, WINDOW_LABEL, WebviewUrl::External(start_url))
                .title(APP_NAME)
                .inner_size(1180.0, 820.0)
                .min_inner_size(420.0, 560.0)
                .center()
                .visible(!smoke_test)
                .theme(Some(Theme::Dark))
                .background_color(DARK_BG)
                .initialization_script(build_init_script())
                .on_navigation(handle_navigation)
                .on_page_load(move |window, payload| {
                    if payload.event() == PageLoadEvent::Finished {
                        sync_hide_header(&window);
                        if smoke_test {
                            eprintln!("[smoke] loaded {}", payload.url());
                            std::process::exit(0);
                        }
                    }
                })
                .on_document_title_changed(|window, title| {
                    let title = title.trim();
                    if !title.is_empty() {
                        let _ = window.set_title(title);
                    }
                })
                .on_download(move |_webview, event| {
                    match event {
                        DownloadEvent::Requested { url, destination } => {
                            download_destination(&download_app, &url, destination);
                        }
                        DownloadEvent::Finished { url, path, success } => {
                            let target = path
                                .map(|value| value.display().to_string())
                                .unwrap_or_default();
                            eprintln!("[download] {url} success={success} path={target}");
                        }
                        _ => {}
                    }
                    true
                })
                .on_new_window(move |url, features| match policy::decide_popup(&url) {
                    policy::PopupAction::OpenExternal => {
                        let _ = open::that(url.as_str());
                        NewWindowResponse::Deny
                    }
                    policy::PopupAction::Block => NewWindowResponse::Deny,
                    policy::PopupAction::InAppWebview => {
                        let label = format!("popup-{}", POPUP_COUNTER.fetch_add(1, Ordering::Relaxed));
                        let popup = WebviewWindowBuilder::new(
                            &popup_app,
                            label,
                            WebviewUrl::External(url),
                        )
                        .title(APP_NAME)
                        .inner_size(560.0, 760.0)
                        .min_inner_size(360.0, 480.0)
                        .theme(Some(Theme::Dark))
                        .background_color(DARK_BG)
                        .window_features(features)
                        .initialization_script(build_init_script())
                        .on_navigation(handle_navigation)
                        .on_page_load(|window, payload| {
                            if payload.event() == PageLoadEvent::Finished {
                                sync_hide_header(&window);
                            }
                        })
                        .on_document_title_changed(|window, title| {
                            let title = title.trim();
                            if !title.is_empty() {
                                let _ = window.set_title(title);
                            }
                        })
                        .build();
                        match popup {
                            Ok(window) => {
                                let zoom = popup_app
                                    .state::<AppState>()
                                    .zoom
                                    .lock()
                                    .map(|guard| *guard)
                                    .unwrap_or(1.0);
                                let _ = window.set_zoom(zoom);
                                NewWindowResponse::Create { window }
                            }
                            Err(_) => NewWindowResponse::Deny,
                        }
                    }
                })
                .build()?;

            // Tray icon: left-click toggles the main window; menu offers Show/Hide and Quit.
            let tray_app = app.handle().clone();
            let tray_toggle = MenuItem::with_id(
                app,
                "tray_toggle",
                "Show / Hide Antigravity",
                true,
                None::<&str>,
            )?;
            let tray_quit = MenuItem::with_id(app, "tray_quit", "Quit", true, None::<&str>)?;
            let tray_menu = Menu::with_items(app, &[&tray_toggle, &tray_quit])?;
            let mut tray_builder = TrayIconBuilder::with_id("main-tray")
                .menu(&tray_menu)
                .show_menu_on_left_click(false)
                .tooltip(APP_NAME)
                .on_menu_event(|app, event| match event.id().as_ref() {
                    "tray_toggle" => toggle_main_window(app),
                    "tray_quit" => app.exit(0),
                    _ => {}
                })
                .on_tray_icon_event(move |_tray, event| {
                    if let TrayIconEvent::Click {
                        button: MouseButton::Left,
                        button_state: MouseButtonState::Up,
                        ..
                    } = event
                    {
                        toggle_main_window(&tray_app);
                    }
                });
            if let Some(icon) = app.default_window_icon() {
                tray_builder = tray_builder.icon(icon.clone());
            }
            tray_builder.build(app)?;
            Ok(())
        })
        .run(tauri::generate_context!())
        .expect("error while running Antigravity Desktop");
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn sanitize_file_name_strips_paths_and_invalid_characters() {
        assert_eq!(sanitize_file_name("report.pdf"), "report.pdf");
        assert_eq!(sanitize_file_name("../evil\\name?.apk"), "_evil_name_.apk");
        assert_eq!(sanitize_file_name("..."), "download");
        assert_eq!(sanitize_file_name(""), "download");
    }

    #[test]
    fn unique_download_path_avoids_collisions() {
        let dir = std::env::temp_dir().join(format!("ag-desktop-test-{}", std::process::id()));
        let _ = fs::remove_dir_all(&dir);
        fs::create_dir_all(&dir).expect("create temp dir");
        let url = Url::parse("https://antigravity.google.com/files/export.csv").expect("url");

        let first = unique_download_path(&dir, &url);
        assert_eq!(first, dir.join("export.csv"));
        fs::write(&first, b"one").expect("write first");
        let second = unique_download_path(&dir, &url);
        assert_eq!(second, dir.join("export (1).csv"));
        fs::write(&second, b"two").expect("write second");
        let third = unique_download_path(&dir, &url);
        assert_eq!(third, dir.join("export (2).csv"));

        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn hide_header_eval_targets_shared_script_and_storage_key() {
        let on = hide_header_eval(true);
        assert!(on.contains(HIDE_HEADER_STORAGE_KEY));
        assert!(on.contains("'1'"));
        assert!(on.contains("})(true);})();"));
        assert!(on.contains("antigravity.google.com"));
        let off = hide_header_eval(false);
        assert!(off.contains("'0'"));
        assert!(off.contains("})(false);})();"));
    }

    #[test]
    fn init_script_reads_persisted_state_and_calls_shared_script() {
        let script = build_init_script();
        assert!(script.contains(HIDE_HEADER_STORAGE_KEY));
        assert!(script.contains(")(on);})();"));
        assert!(script.contains("MutationObserver"));
    }
}
