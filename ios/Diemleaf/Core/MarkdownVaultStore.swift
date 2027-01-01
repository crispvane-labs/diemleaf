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
    public private(set) var shortcuts: [DiemleafShortcutAction: String] = DiemleafShortcutAction.vanillaDefaultBindings
    public private(set) var lastPollMicros: Int64 = 0
    public var themeMode: ThemeMode = .system

    public private(set) var rootURL: URL
    public let defaultRootURL: URL
    private let fileManager: FileManager
    private let enableSystemNotifications: Bool
    private var liveSyncTask: Task<Void, Never>?

    public init(
        rootURL: URL? = nil,
        fileManager: FileManager = .default,
        enableSystemNotifications: Bool = true
    ) {
        self.fileManager = fileManager
        self.enableSystemNotifications = enableSystemNotifications
        let docs = fileManager.urls(for: .documentDirectory, in: .userDomainMask).first
            ?? URL(fileURLWithPath: NSTemporaryDirectory())
        let fallbackDefault = docs.appendingPathComponent("DiemleafVault", isDirectory: true)
        self.defaultRootURL = fallbackDefault
        self.rootURL = rootURL ?? fallbackDefault
        ensureSingleInstanceFolders()
        reloadAll()
    }

    public func switchRootFolder(to newRoot: URL) {
        rootURL = newRoot
        ensureSingleInstanceFolders()
        syncNow()
    }

    public func resetToDefaultLocalFolder() {
        rootURL = defaultRootURL
        ensureSingleInstanceFolders()
        syncNow()
    }

    public func syncNow() {
        let t0 = DispatchTime.now().uptimeNanoseconds
        reloadAll()
        let elapsedNs = DispatchTime.now().uptimeNanoseconds &- t0
        lastPollMicros = Int64(elapsedNs / 1_000)
    }

    public func startLiveSync(intervalSeconds: UInt64 = 3) {
        liveSyncTask?.cancel()
        liveSyncTask = Task { [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: intervalSeconds * 1_000_000_000)
                guard !Task.isCancelled else { break }
                self?.syncNow()
            }
        }
    }

    public func stopLiveSync() {
        liveSyncTask?.cancel()
        liveSyncTask = nil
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

        let shortcutsFile = settingsDir.appendingPathComponent("shortcuts.md")
        if let raw = try? String(contentsOf: shortcutsFile, encoding: .utf8) {
            var loadedShortcuts: [DiemleafShortcutAction: String] = [:]
            for line in raw.components(separatedBy: .newlines) {
                guard let colon = line.firstIndex(of: ":") else { continue }
                let k = String(line[..<colon]).trimmingCharacters(in: .whitespaces)
                let v = ShortcutKeyCodec.normalize(String(line[line.index(after: colon)...]))
                if let action = DiemleafShortcutAction(rawValue: k), !v.isEmpty {
                    loadedShortcuts[action] = v
                }
            }
            shortcuts = loadedShortcuts
        } else {
            shortcuts = DiemleafShortcutAction.vanillaDefaultBindings
        }
    }

    public func saveItem(_ item: ScheduleItem) {
        ensureSingleInstanceFolders()
        var clean = item
        clean.title = DiemleafPlainText.sanitize(item.title).trimmingCharacters(in: .whitespacesAndNewlines)
        clean.updatedAt = Date()
        guard !clean.title.isEmpty else { return }

        let targetDir = clean.kind == .event ? calendarDir : remindersDir
        let fileName = MarkdownItemCodec.fileName(for: clean)
        removeLegacyAndDuplicateFiles(for: clean, in: targetDir, keeping: fileName)
        let fileURL = targetDir.appendingPathComponent(fileName)
        let md = MarkdownItemCodec.encode(clean)
        try? md.write(to: fileURL, atomically: true, encoding: .utf8)

        if let idx = items.firstIndex(where: { $0.id == clean.id }) {
            items[idx] = clean
        } else {
            items.append(clean)
        }
        items.sort { ($0.startDate ?? .distantFuture) < ($1.startDate ?? .distantFuture) }
        if enableSystemNotifications {
            let snapshot = clean
            Task { await LocalNotificationScheduler.shared.schedule(for: snapshot) }
        }
    }

    public func saveUnscheduledNote(_ rawText: String) {
        ensureSingleInstanceFolders()
        let clean = DiemleafPlainText.sanitize(rawText).trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return }
        let note = UnscheduledNote(text: clean)
        let fileURL = unscheduledDir.appendingPathComponent(MarkdownItemCodec.fileName(for: note))
        try? MarkdownItemCodec.encodeUnscheduled(note).write(to: fileURL, atomically: true, encoding: .utf8)
        unscheduledNotes.insert(note, at: 0)
    }

    public func toggleComplete(id: String, occurrenceDate: Date? = nil) {
        guard var item = items.first(where: { $0.id == id }) else { return }
        if item.repeatRule.frequency != .none {
            let key = ScheduleItem.dayKey(for: occurrenceDate ?? Date())
            if item.completedOccurrenceDays.contains(key) {
                item.completedOccurrenceDays.remove(key)
            } else {
                item.completedOccurrenceDays.insert(key)
            }
            item.isCompleted = false
        } else {
            item.isCompleted.toggle()
        }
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
        removeLegacyAndDuplicateFiles(for: item, in: dir, keeping: nil)
        items.removeAll { $0.id == id }
        if enableSystemNotifications {
            Task { await LocalNotificationScheduler.shared.cancel(id: id) }
        }
    }

    public func deleteUnscheduledNote(id: String) {
        if let note = unscheduledNotes.first(where: { $0.id == id }) {
            let named = unscheduledDir.appendingPathComponent(MarkdownItemCodec.fileName(for: note))
            try? fileManager.removeItem(at: named)
        }
        let legacy = unscheduledDir.appendingPathComponent("\(id).md")
        try? fileManager.removeItem(at: legacy)
        unscheduledNotes.removeAll { $0.id == id }
    }

    public func setShortcut(_ action: DiemleafShortcutAction, raw: String) {
        let norm = ShortcutKeyCodec.normalize(raw)
        if norm.isEmpty {
            shortcuts.removeValue(forKey: action)
        } else {
            // Prevent duplicate collisions
            for (other, bound) in shortcuts where other != action && bound.caseInsensitiveCompare(norm) == .orderedSame {
                shortcuts.removeValue(forKey: other)
            }
            shortcuts[action] = norm
        }
        persistShortcuts()
    }

    public func clearShortcut(_ action: DiemleafShortcutAction) {
        shortcuts.removeValue(forKey: action)
        persistShortcuts()
    }

    public func clearAllShortcuts() {
        shortcuts = DiemleafShortcutAction.vanillaDefaultBindings
        persistShortcuts()
    }

    private func persistShortcuts() {
        ensureSingleInstanceFolders()
        let fileURL = settingsDir.appendingPathComponent("shortcuts.md")
        var lines = ["---"]
        for action in DiemleafShortcutAction.alphabeticalEntries {
            if let bound = shortcuts[action], !bound.isEmpty {
                lines.append("\(action.rawValue): \(bound)")
            }
        }
        lines.append("---")
        try? lines.joined(separator: "\n").write(to: fileURL, atomically: true, encoding: .utf8)
    }

    public func setThemeMode(_ mode: ThemeMode) {
        themeMode = mode
        ensureSingleInstanceFolders()
        let settingsFile = settingsDir.appendingPathComponent("settings.md")
        try? MarkdownItemCodec.encodeSettings(themeMode: mode)
            .write(to: settingsFile, atomically: true, encoding: .utf8)
    }

    private func removeLegacyAndDuplicateFiles(for item: ScheduleItem, in dir: URL, keeping: String?) {
        let shortId = String(item.id.replacingOccurrences(of: "-", with: "").prefix(8)).lowercased()
        let urls = (try? fileManager.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil)) ?? []
        for url in urls where url.pathExtension.lowercased() == "md" {
            let name = url.lastPathComponent
            if name == keeping { continue }
            let stem = url.deletingPathExtension().lastPathComponent.lowercased()
            let matchesLegacy = stem == item.id.lowercased()
            let matchesShort = !shortId.isEmpty && stem.hasSuffix("-\(shortId)")
            if matchesLegacy || matchesShort {
                try? fileManager.removeItem(at: url)
            }
        }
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
