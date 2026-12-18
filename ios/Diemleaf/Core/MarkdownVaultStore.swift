import Foundation
import Observation

/// Local-first, zero-PII, single-instance Markdown Vault store for Diemleaf iOS.
/// Ensures only one folder each for Calendar_Diemleaf, Reminders_Diemleaf, Unscheduled_Diemleaf,
/// and Settings_Diemleaf — reusing existing folders without duplicating.
@Observable
@MainActor
public final class MarkdownVaultStore {
    public private(set) var items: [ScheduleItem] = []
    public private(set) var unscheduledNotes: [UnscheduledNote] = []
    public var themeMode: ThemeMode = .system

    public let rootURL: URL
    private let fileManager: FileManager

    public init(rootURL: URL? = nil, fileManager: FileManager = .default) {
        self.fileManager = fileManager
        if let rootURL {
            self.rootURL = rootURL
        } else {
            let docs = fileManager.urls(for: .documentDirectory, in: .userDomainMask).first
                ?? URL(fileURLWithPath: NSTemporaryDirectory())
            self.rootURL = docs.appendingPathComponent("DiemleafVault", isDirectory: true)
        }
        ensureSingleInstanceFolders()
        reloadAll()
    }

    public var calendarDir: URL { rootURL.appendingPathComponent(MarkdownItemCodec.folderCalendar, isDirectory: true) }
    public var remindersDir: URL { rootURL.appendingPathComponent(MarkdownItemCodec.folderReminders, isDirectory: true) }
    public var unscheduledDir: URL { rootURL.appendingPathComponent(MarkdownItemCodec.folderUnscheduled, isDirectory: true) }
    public var settingsDir: URL { rootURL.appendingPathComponent(MarkdownItemCodec.folderSettings, isDirectory: true) }

    /// Checks if each folder exists and creates only missing folders (zero duplicates).
    public func ensureSingleInstanceFolders() {
        for dir in [rootURL, calendarDir, remindersDir, unscheduledDir, settingsDir] {
            if !fileManager.fileExists(atPath: dir.path) {
                try? fileManager.createDirectory(at: dir, withIntermediateDirectories: true)
            }
        }
    }

    public func reloadAll() {
        ensureSingleInstanceFolders()
        var loaded: [ScheduleItem] = []
        loaded.append(contentsOf: readItems(in: calendarDir, fallbackKind: .event))
        loaded.append(contentsOf: readItems(in: remindersDir, fallbackKind: .reminder))
        items = loaded.sorted { ($0.startDate ?? .distantFuture) < ($1.startDate ?? .distantFuture) }

        unscheduledNotes = readUnscheduled(in: unscheduledDir)
            .sorted { $0.createdAt > $1.createdAt }

        let settingsFile = settingsDir.appendingPathComponent("settings.md")
        if let raw = try? String(contentsOf: settingsFile, encoding: .utf8) {
            themeMode = MarkdownItemCodec.decodeThemeMode(from: raw)
        }
    }

    public func saveItem(_ item: ScheduleItem) {
        ensureSingleInstanceFolders()
        var clean = item
        clean.title = DiemleafPlainText.sanitize(item.title).trimmingCharacters(in: .whitespacesAndNewlines)
        clean.updatedAt = Date()
        guard !clean.title.isEmpty else { return }

        let targetDir = clean.kind == .event ? calendarDir : remindersDir
        let fileURL = targetDir.appendingPathComponent("\(clean.id).md")
        let md = MarkdownItemCodec.encode(clean)
        try? md.write(to: fileURL, atomically: true, encoding: .utf8)

        if let idx = items.firstIndex(where: { $0.id == clean.id }) {
            items[idx] = clean
        } else {
            items.append(clean)
        }
        items.sort { ($0.startDate ?? .distantFuture) < ($1.startDate ?? .distantFuture) }
    }

    public func saveUnscheduledNote(_ rawText: String) {
        ensureSingleInstanceFolders()
        let clean = DiemleafPlainText.sanitize(rawText).trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return }
        let note = UnscheduledNote(text: clean)
        let fileURL = unscheduledDir.appendingPathComponent("\(note.id).md")
        try? MarkdownItemCodec.encodeUnscheduled(note).write(to: fileURL, atomically: true, encoding: .utf8)
        unscheduledNotes.insert(note, at: 0)
    }

    public func toggleComplete(id: String) {
        guard var item = items.first(where: { $0.id == id }) else { return }
        item.isCompleted.toggle()
        saveItem(item)
    }

    public func togglePin(id: String) {
        guard var item = items.first(where: { $0.id == id }) else { return }
        item.isPinned.toggle()
        saveItem(item)
    }

    public func deleteItem(id: String) {
        guard let item = items.first(where: { $0.id == id }) else { return }
        let dir = item.kind == .event ? calendarDir : remindersDir
        let fileURL = dir.appendingPathComponent("\(id).md")
        try? fileManager.removeItem(at: fileURL)
        items.removeAll { $0.id == id }
    }

    public func setThemeMode(_ mode: ThemeMode) {
        themeMode = mode
        ensureSingleInstanceFolders()
        let settingsFile = settingsDir.appendingPathComponent("settings.md")
        try? MarkdownItemCodec.encodeSettings(themeMode: mode)
            .write(to: settingsFile, atomically: true, encoding: .utf8)
    }

    private func readItems(in dir: URL, fallbackKind: ItemKind) -> [ScheduleItem] {
        guard let urls = try? fileManager.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil) else {
            return []
        }
        return urls
            .filter { $0.pathExtension.lowercased() == "md" }
            .compactMap { url in
                guard let content = try? String(contentsOf: url, encoding: .utf8) else { return nil }
                return MarkdownItemCodec.decodeItem(from: content, fallbackKind: fallbackKind)
            }
    }

    private func readUnscheduled(in dir: URL) -> [UnscheduledNote] {
        guard let urls = try? fileManager.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil) else {
            return []
        }
        return urls
            .filter { $0.pathExtension.lowercased() == "md" }
            .compactMap { url in
                guard let content = try? String(contentsOf: url, encoding: .utf8) else { return nil }
                return MarkdownItemCodec.decodeUnscheduled(from: content)
            }
    }
}
