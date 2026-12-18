import AppKit
import Foundation

/// App Sandbox security-scoped bookmark helper for user-chosen Markdown vault folders
/// (local folder, iCloud Drive, Google Drive, OneDrive, or Dropbox).
@MainActor
final class MacVaultBookmarkManager {
    static let shared = MacVaultBookmarkManager()
    private let bookmarkKey = "com.crispvanelabs.diemleaf.vaultFolderBookmark"
    private var activeScopedURL: URL?

    func restoreSavedFolder() -> URL? {
        guard let data = UserDefaults.standard.data(forKey: bookmarkKey) else { return nil }
        var isStale = false
        guard let url = try? URL(
            resolvingBookmarkData: data,
            options: [.withSecurityScope],
            relativeTo: nil,
            bookmarkDataIsStale: &isStale
        ) else {
            return nil
        }
        if url.startAccessingSecurityScopedResource() {
            activeScopedURL?.stopAccessingSecurityScopedResource()
            activeScopedURL = url
            return url
        }
        return nil
    }

    func chooseFolderViaOpenPanel() -> URL? {
        let panel = NSOpenPanel()
        panel.title = "Choose Diemleaf Markdown Notes Folder"
        panel.prompt = "Use Folder"
        panel.canChooseFiles = false
        panel.canChooseDirectories = true
        panel.canCreateDirectories = true
        panel.allowsMultipleSelection = false

        guard panel.runModal() == .OK, let selected = panel.url else { return nil }
        if let bookmark = try? selected.bookmarkData(
            options: [.withSecurityScope],
            includingResourceValuesForKeys: nil,
            relativeTo: nil
        ) {
            UserDefaults.standard.set(bookmark, forKey: bookmarkKey)
        }
        activeScopedURL?.stopAccessingSecurityScopedResource()
        if selected.startAccessingSecurityScopedResource() {
            activeScopedURL = selected
        }
        return selected
    }

    func clearSavedFolder() {
        activeScopedURL?.stopAccessingSecurityScopedResource()
        activeScopedURL = nil
        UserDefaults.standard.removeObject(forKey: bookmarkKey)
    }
}
