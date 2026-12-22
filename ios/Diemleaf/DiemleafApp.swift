import SwiftUI

@main
struct DiemleafApp: App {
    @State private var store = MarkdownVaultStore()

    var body: some Scene {
        WindowGroup {
            ContentView(store: store)
                .preferredColorScheme(preferredScheme(for: store.themeMode))
                .task {
                    store.startLiveSync()
                    _ = await LocalNotificationScheduler.shared.requestAuthorization()
                    for item in store.items {
                        await LocalNotificationScheduler.shared.schedule(for: item)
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
