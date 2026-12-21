import SwiftUI

struct ContentView: View {
    @AppStorage("hide_web_header") private var hideWebHeader = false
    @State private var showSettings = false
    @State private var reloadToken = 0

    private let shellBackground = Color(red: 11.0 / 255.0, green: 13.0 / 255.0, blue: 18.0 / 255.0)

    var body: some View {
        ZStack(alignment: .topTrailing) {
            shellBackground.ignoresSafeArea()
            WebShellView(hideWebHeader: $hideWebHeader, reloadToken: reloadToken)
                .ignoresSafeArea()
            Button {
                showSettings = true
            } label: {
                Image(systemName: "gearshape.fill")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(.white.opacity(0.9))
                    .frame(width: 40, height: 40)
                    .background(.ultraThinMaterial, in: Circle())
            }
            .padding(.top, 4)
            .padding(.trailing, 10)
            .opacity(0.55)
            .accessibilityLabel("Settings")
        }
        .sheet(isPresented: $showSettings) {
            SettingsView(hideWebHeader: $hideWebHeader, reloadToken: $reloadToken)
        }
    }
}

struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @Binding var hideWebHeader: Bool
    @Binding var reloadToken: Int

    private var version: String {
        let short = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "0.1.0"
        let build = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "1"
        return "\(short) (\(build))"
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Toggle("Hide web header", isOn: $hideWebHeader)
                } header: {
                    Text("Appearance")
                } footer: {
                    Text("Hides the web app's in-page workspace bar on antigravity.google.com (best effort, never on sign-in pages).")
                }

                Section("Page") {
                    Button("Reload page") {
                        reloadToken += 1
                        dismiss()
                    }
                }

                Section("About") {
                    LabeledContent("Version", value: version)
                    Text("Unofficial client for antigravity.google.com. Not affiliated with or endorsed by Google.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
            }
            .navigationTitle("Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
        .presentationDetents([.medium, .large])
        .preferredColorScheme(.dark)
    }
}
