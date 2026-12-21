import Foundation

/// Host policy decoded from the shared `in-app-hosts.json` bundled as an app resource.
struct HostPolicy: Codable {
    let inAppHosts: [String]
    let inAppSuffixes: [String]
    let mainFrameExcludedHosts: [String]
    let trustedAppHosts: [String]
}

enum NavigationDecision: Equatable {
    case loadInWebview
    case openExternal
    case block
}

enum PopupDecision: Equatable {
    case inAppWebview
    case openExternal
    case block
}

enum Policy {
    static let shared: HostPolicy = {
        guard
            let url = Bundle.main.url(forResource: "in-app-hosts", withExtension: "json"),
            let data = try? Data(contentsOf: url),
            let decoded = try? JSONDecoder().decode(HostPolicy.self, from: data)
        else {
            return HostPolicy(
                inAppHosts: ["antigravity.google.com", "accounts.google.com", "github.com"],
                inAppSuffixes: [".google.com", ".googleusercontent.com", ".github.com"],
                mainFrameExcludedHosts: ["github.com", ".github.com"],
                trustedAppHosts: ["antigravity.google.com"]
            )
        }
        return decoded
    }()

    private static func normalizedHost(_ url: URL) -> String? {
        guard var host = url.host?.lowercased() else { return nil }
        while host.hasSuffix(".") {
            host.removeLast()
        }
        return host.isEmpty ? nil : host
    }

    static func isInApp(_ url: URL) -> Bool {
        guard let scheme = url.scheme?.lowercased(), scheme == "https" || scheme == "http" else {
            return false
        }
        guard let host = normalizedHost(url) else { return false }
        let policy = shared
        if policy.inAppHosts.contains(where: { $0.lowercased() == host }) {
            return true
        }
        return policy.inAppSuffixes.contains(where: { host.hasSuffix($0.lowercased()) })
    }

    static func isTrustedApp(_ url: URL) -> Bool {
        guard url.scheme?.lowercased() == "https", let host = normalizedHost(url) else {
            return false
        }
        return shared.trustedAppHosts.contains { trusted in
            let value = trusted.lowercased()
            return host == value || host.hasSuffix(".\(value)")
        }
    }

    static func decideNavigation(_ url: URL) -> NavigationDecision {
        let scheme = url.scheme?.lowercased() ?? ""
        switch scheme {
        case "https", "http":
            return isInApp(url) ? .loadInWebview : .openExternal
        case "mailto", "tel", "sms":
            return .openExternal
        case "about", "blob", "data":
            return .loadInWebview
        default:
            return .block
        }
    }

    static func decidePopup(_ url: URL) -> PopupDecision {
        let scheme = url.scheme?.lowercased() ?? ""
        switch scheme {
        case "https", "http":
            return isInApp(url) ? .inAppWebview : .openExternal
        case "mailto", "tel", "sms":
            return .openExternal
        default:
            return .block
        }
    }
}
