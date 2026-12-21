import SwiftUI
import WebKit

/// Fullscreen WKWebView shell with allowlisted navigation, origin-gated Hide web header
/// injection from the shared `hide-web-header.js` resource, and in-place OAuth popups.
struct WebShellView: UIViewRepresentable {
    @Binding var hideWebHeader: Bool
    let reloadToken: Int

    static let startURL = URL(string: "https://antigravity.google.com/")!

    func makeCoordinator() -> Coordinator {
        Coordinator()
    }

    func makeUIView(context: Context) -> WKWebView {
        let configuration = WKWebViewConfiguration()
        configuration.defaultWebpagePreferences.allowsContentJavaScript = true
        configuration.preferences.javaScriptCanOpenWindowsAutomatically = true

        if let hider = Coordinator.sharedHiderScript() {
            let source = Coordinator.initScript(hider: hider)
            let userScript = WKUserScript(
                source: source,
                injectionTime: .atDocumentStart,
                forMainFrameOnly: true
            )
            configuration.userContentController.addUserScript(userScript)
        }

        let webView = WKWebView(frame: .zero, configuration: configuration)
        webView.navigationDelegate = context.coordinator
        webView.uiDelegate = context.coordinator
        webView.isOpaque = false
        let background = UIColor(red: 11.0 / 255.0, green: 13.0 / 255.0, blue: 18.0 / 255.0, alpha: 1.0)
        webView.backgroundColor = background
        webView.scrollView.backgroundColor = background
        webView.allowsBackForwardNavigationGestures = true

        context.coordinator.webView = webView
        context.coordinator.hideWebHeader = hideWebHeader
        context.coordinator.lastReloadToken = reloadToken
        webView.load(URLRequest(url: Self.startURL))
        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {
        context.coordinator.update(hideWebHeader: hideWebHeader)
        if context.coordinator.lastReloadToken != reloadToken {
            context.coordinator.lastReloadToken = reloadToken
            if webView.url != nil {
                webView.reload()
            } else {
                webView.load(URLRequest(url: Self.startURL))
            }
        }
    }

    final class Coordinator: NSObject, WKNavigationDelegate, WKUIDelegate {
        weak var webView: WKWebView?
        var hideWebHeader = false
        var lastReloadToken = 0

        private static let storageKey = "__agShellHideHeader"

        static func sharedHiderScript() -> String? {
            guard
                let url = Bundle.main.url(forResource: "hide-web-header", withExtension: "js"),
                let script = try? String(contentsOf: url, encoding: .utf8)
            else {
                return nil
            }
            return script.trimmingCharacters(in: .whitespacesAndNewlines)
        }

        static func initScript(hider: String) -> String {
            "(function(){var on=false;try{on=!!(window.localStorage&&window.localStorage.getItem('\(storageKey)')==='1');}catch(e){}"
                + hider + "(on);})();"
        }

        private func headerHiderEval(enabled: Bool) -> String? {
            guard let hider = Self.sharedHiderScript() else { return nil }
            let stored = enabled ? "1" : "0"
            let flag = enabled ? "true" : "false"
            return "(function(){try{window.localStorage.setItem('\(Self.storageKey)','\(stored)');}catch(e){}"
                + hider + "(\(flag));})();"
        }

        func update(hideWebHeader: Bool) {
            let changed = self.hideWebHeader != hideWebHeader
            self.hideWebHeader = hideWebHeader
            if changed {
                applyHeaderHider()
            }
        }

        private func applyHeaderHider() {
            guard
                let webView = webView,
                let url = webView.url,
                Policy.isTrustedApp(url),
                let script = headerHiderEval(enabled: hideWebHeader)
            else {
                return
            }
            webView.evaluateJavaScript(script, completionHandler: nil)
        }

        // MARK: - WKNavigationDelegate

        func webView(
            _ webView: WKWebView,
            decidePolicyFor navigationAction: WKNavigationAction,
            decisionHandler: @escaping (WKNavigationActionPolicy) -> Void
        ) {
            guard let url = navigationAction.request.url else {
                decisionHandler(.cancel)
                return
            }
            if let target = navigationAction.targetFrame, !target.isMainFrame {
                decisionHandler(.allow)
                return
            }
            switch Policy.decideNavigation(url) {
            case .loadInWebview:
                decisionHandler(.allow)
            case .openExternal:
                UIApplication.shared.open(url, options: [:], completionHandler: nil)
                decisionHandler(.cancel)
            case .block:
                decisionHandler(.cancel)
            }
        }

        func webView(
            _ webView: WKWebView,
            decidePolicyFor navigationResponse: WKNavigationResponse,
            decisionHandler: @escaping (WKNavigationResponsePolicy) -> Void
        ) {
            decisionHandler(.allow)
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            applyHeaderHider()
        }

        // MARK: - WKUIDelegate (popups + JS dialogs)

        func webView(
            _ webView: WKWebView,
            createWebViewWith configuration: WKWebViewConfiguration,
            for navigationAction: WKNavigationAction,
            windowFeatures: WKWindowFeatures
        ) -> WKWebView? {
            guard let url = navigationAction.request.url else { return nil }
            switch Policy.decidePopup(url) {
            case .inAppWebview:
                // Keep OAuth/sign-in popups in the app's WebView session.
                webView.load(URLRequest(url: url))
            case .openExternal:
                UIApplication.shared.open(url, options: [:], completionHandler: nil)
            case .block:
                break
            }
            return nil
        }

        func webView(
            _ webView: WKWebView,
            runJavaScriptAlertPanelWithMessage message: String,
            initiatedByFrame frame: WKFrameInfo,
            completionHandler: @escaping () -> Void
        ) {
            let alert = UIAlertController(title: frame.request.url?.host ?? "Antigravity", message: message, preferredStyle: .alert)
            alert.addAction(UIAlertAction(title: "OK", style: .default) { _ in completionHandler() })
            present(alert, fallbackCompletion: completionHandler)
        }

        func webView(
            _ webView: WKWebView,
            runJavaScriptConfirmPanelWithMessage message: String,
            initiatedByFrame frame: WKFrameInfo,
            completionHandler: @escaping (Bool) -> Void
        ) {
            let alert = UIAlertController(title: frame.request.url?.host ?? "Antigravity", message: message, preferredStyle: .alert)
            alert.addAction(UIAlertAction(title: "Cancel", style: .cancel) { _ in completionHandler(false) })
            alert.addAction(UIAlertAction(title: "OK", style: .default) { _ in completionHandler(true) })
            present(alert, fallbackCompletion: { completionHandler(false) })
        }

        func webView(
            _ webView: WKWebView,
            runJavaScriptTextInputPanelWithPrompt prompt: String,
            defaultText: String?,
            initiatedByFrame frame: WKFrameInfo,
            completionHandler: @escaping (String?) -> Void
        ) {
            let alert = UIAlertController(title: frame.request.url?.host ?? "Antigravity", message: prompt, preferredStyle: .alert)
            alert.addTextField { field in
                field.text = defaultText
            }
            alert.addAction(UIAlertAction(title: "Cancel", style: .cancel) { _ in completionHandler(nil) })
            alert.addAction(UIAlertAction(title: "OK", style: .default) { [weak alert] _ in
                completionHandler(alert?.textFields?.first?.text ?? defaultText)
            })
            present(alert, fallbackCompletion: { completionHandler(nil) })
        }

        private func present(_ alert: UIAlertController, fallbackCompletion: @escaping () -> Void) {
            guard let controller = Self.topViewController() else {
                fallbackCompletion()
                return
            }
            controller.present(alert, animated: true)
        }

        private static func topViewController() -> UIViewController? {
            let scenes = UIApplication.shared.connectedScenes
            let windowScene = scenes.first { $0.activationState == .foregroundActive } as? UIWindowScene
                ?? scenes.compactMap { $0 as? UIWindowScene }.first
            var controller = windowScene?.windows.first(where: { $0.isKeyWindow })?.rootViewController
                ?? windowScene?.windows.first?.rootViewController
            while let presented = controller?.presentedViewController {
                controller = presented
            }
            return controller
        }
    }
}
