import SwiftUI

extension Notification.Name {
    static let diemleafOpenHelpShortcutKeys = Notification.Name("com.crispvanelabs.diemleaf.openHelpShortcutKeys")
    static let diemleafOpenSettingsShortcuts = Notification.Name("com.crispvanelabs.diemleaf.openSettingsShortcuts")
}

@main
struct DiemleafMacApp: App {
    @State private var store = MarkdownVaultStore()

    var body: some Scene {
        WindowGroup("Diemleaf") {
            MacContentView(store: store)
                .frame(minWidth: 880, minHeight: 620)
                .preferredColorScheme(preferredScheme(for: store.themeMode))
                .onAppear {
                    if let saved = MacVaultBookmarkManager.shared.restoreSavedFolder() {
                        store.switchRootFolder(to: saved)
                    }
                    store.startLiveSync()
                    Task {
                        _ = await LocalNotificationScheduler.shared.requestAuthorization()
                        for item in store.items {
                            await LocalNotificationScheduler.shared.schedule(for: item)
                        }
                    }
                }
                .onDisappear {
                    store.stopLiveSync()
                }
        }
        .defaultSize(width: 1020, height: 740)
        .commands {
            CommandGroup(replacing: .help) {
                Button("Shortcut Keys") {
                    NotificationCenter.default.post(name: .diemleafOpenHelpShortcutKeys, object: nil)
                }
                Button("Customize Shortcut Keys in Settings...") {
                    NotificationCenter.default.post(name: .diemleafOpenSettingsShortcuts, object: nil)
                }
            }
        }
    }

    private func preferredScheme(for mode: ThemeMode) -> ColorScheme? {
        switch mode {
        case .system: return nil
        case .light: return .light
        case .dark: return .dark
        }
    }
}
