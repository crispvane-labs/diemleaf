import Foundation

public enum ItemKind: String, Codable, CaseIterable, Sendable {
    case event = "EVENT"
    case reminder = "REMINDER"
}

public enum AlertDeliveryMode: String, Codable, CaseIterable, Identifiable, Sendable {
    case none = "NONE"
    case notifyNoAlarm = "NOTIFY_NO_ALARM"
    case notifyWithAlarm = "NOTIFY_WITH_ALARM"
    case notifyWithAlarmAndVibration = "NOTIFY_WITH_ALARM_AND_VIBRATION"

    public var id: String { rawValue }

    public var label: String {
        switch self {
        case .none: return "No alert"
        case .notifyNoAlarm: return "Notify with no alarm"
        case .notifyWithAlarm: return "Notify with alarm"
        case .notifyWithAlarmAndVibration: return "Notify with alarm & vibration"
        }
    }
}

public enum ThemeMode: String, Codable, CaseIterable, Identifiable, Sendable {
    case system = "SYSTEM"
    case light = "LIGHT"
    case dark = "DARK"

    public var id: String { rawValue }

    public var label: String {
        switch self {
        case .system: return "System"
        case .light: return "Light"
        case .dark: return "Dark"
        }
    }
}

public enum PrimaryTab: String, CaseIterable, Identifiable, Sendable {
    case calendar = "Calendar"
    case reminders = "Reminders"
    case integrated = "Integrated"

    public var id: String { rawValue }

    public var systemImage: String {
        switch self {
        case .calendar: return "calendar"
        case .reminders: return "checkmark.circle"
        case .integrated: return "list.bullet.rectangle"
        }
    }
}

public struct ScheduleItem: Identifiable, Equatable, Sendable {
    public let id: String
    public var kind: ItemKind
    public var title: String
    public var startDate: Date?
    public var endDate: Date?
    public var isPinned: Bool
    public var isCompleted: Bool
    public var alertMode: AlertDeliveryMode
    public var tags: [String]
    public var updatedAt: Date

    public init(
        id: String = UUID().uuidString.lowercased(),
        kind: ItemKind,
        title: String,
        startDate: Date? = nil,
        endDate: Date? = nil,
        isPinned: Bool = false,
        isCompleted: Bool = false,
        alertMode: AlertDeliveryMode = .notifyNoAlarm,
        tags: [String] = [],
        updatedAt: Date = Date()
    ) {
        self.id = id
        self.kind = kind
        self.title = DiemleafPlainText.sanitize(title)
        self.startDate = startDate
        self.endDate = endDate
        self.isPinned = isPinned
        self.isCompleted = isCompleted
        self.alertMode = alertMode
        self.tags = tags
        self.updatedAt = updatedAt
    }
}

public struct UnscheduledNote: Identifiable, Equatable, Sendable {
    public let id: String
    public var text: String
    public var createdAt: Date

    public init(id: String = UUID().uuidString.lowercased(), text: String, createdAt: Date = Date()) {
        self.id = id
        self.text = DiemleafPlainText.sanitize(text)
        self.createdAt = createdAt
    }
}

/// Cross-platform Markdown codec matching Android Diemleaf single-instance folder schema:
/// - Calendar_Diemleaf/<id>.md
/// - Reminders_Diemleaf/<id>.md
/// - Unscheduled_Diemleaf/<id>.md
/// - Settings_Diemleaf/settings.md
public enum MarkdownItemCodec {
    public static let folderCalendar = "Calendar_Diemleaf"
    public static let folderReminders = "Reminders_Diemleaf"
    public static let folderUnscheduled = "Unscheduled_Diemleaf"
    public static let folderSettings = "Settings_Diemleaf"

    private static func formatISO(_ date: Date) -> String {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime]
        return f.string(from: date)
    }

    private static func parseISO(_ raw: String) -> Date? {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime]
        return f.date(from: raw)
    }

    public static func encode(_ item: ScheduleItem) -> String {
        var lines: [String] = ["---"]
        lines.append("id: \(item.id)")
        lines.append("kind: \(item.kind.rawValue)")
        lines.append("title: \(item.title)")
        if let start = item.startDate {
            lines.append("start: \(formatISO(start))")
        }
        if let end = item.endDate {
            lines.append("end: \(formatISO(end))")
        }
        lines.append("pinned: \(item.isPinned)")
        lines.append("completed: \(item.isCompleted)")
        lines.append("alert_mode: \(item.alertMode.rawValue)")
        if !item.tags.isEmpty {
            lines.append("tags: \(item.tags.joined(separator: ", "))")
        }
        lines.append("updated_at: \(formatISO(item.updatedAt))")
        lines.append("---")
        lines.append("")
        lines.append("# \(item.title)")
        lines.append("")
        return lines.joined(separator: "\n")
    }

    public static func decodeItem(from markdown: String, fallbackKind: ItemKind) -> ScheduleItem? {
        let meta = parseFrontmatter(markdown)
        guard let id = meta["id"], !id.isEmpty else { return nil }
        let kind = meta["kind"].flatMap(ItemKind.init(rawValue:)) ?? fallbackKind
        let title = meta["title"] ?? "Untitled"
        let start = meta["start"].flatMap { parseISO($0) }
        let end = meta["end"].flatMap { parseISO($0) }
        let pinned = (meta["pinned"] ?? "false").lowercased() == "true"
        let completed = (meta["completed"] ?? "false").lowercased() == "true"
        let alert = meta["alert_mode"].flatMap(AlertDeliveryMode.init(rawValue:)) ?? .notifyNoAlarm
        let tags = (meta["tags"] ?? "")
            .split(separator: ",")
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() }
            .filter { !$0.isEmpty }
        let updated = meta["updated_at"].flatMap { parseISO($0) } ?? Date()

        return ScheduleItem(
            id: id,
            kind: kind,
            title: title,
            startDate: start,
            endDate: end,
            isPinned: pinned,
            isCompleted: completed,
            alertMode: alert,
            tags: tags,
            updatedAt: updated
        )
    }

    public static func encodeUnscheduled(_ note: UnscheduledNote) -> String {
        """
        ---
        id: \(note.id)
        created_at: \(formatISO(note.createdAt))
        ---

        \(note.text)
        """
    }

    public static func decodeUnscheduled(from markdown: String) -> UnscheduledNote? {
        let meta = parseFrontmatter(markdown)
        guard let id = meta["id"], !id.isEmpty else { return nil }
        let created = meta["created_at"].flatMap { parseISO($0) } ?? Date()
        let body = extractBody(markdown).trimmingCharacters(in: .whitespacesAndNewlines)
        guard !body.isEmpty else { return nil }
        return UnscheduledNote(id: id, text: body, createdAt: created)
    }

    public static func encodeSettings(themeMode: ThemeMode) -> String {
        """
        ---
        theme_mode: \(themeMode.rawValue)
        ---

        # Diemleaf Settings
        """
    }

    public static func decodeThemeMode(from markdown: String) -> ThemeMode {
        let meta = parseFrontmatter(markdown)
        return meta["theme_mode"].flatMap(ThemeMode.init(rawValue:)) ?? .system
    }

    private static func parseFrontmatter(_ markdown: String) -> [String: String] {
        let lines = markdown.components(separatedBy: .newlines)
        guard lines.first?.trimmingCharacters(in: .whitespaces) == "---" else { return [:] }
        var result: [String: String] = [:]
        for line in lines.dropFirst() {
            if line.trimmingCharacters(in: .whitespaces) == "---" { break }
            guard let colon = line.firstIndex(of: ":") else { continue }
            let key = String(line[..<colon]).trimmingCharacters(in: .whitespaces)
            let value = String(line[line.index(after: colon)...]).trimmingCharacters(in: .whitespaces)
            if !key.isEmpty {
                result[key] = value
            }
        }
        return result
    }

    private static func extractBody(_ markdown: String) -> String {
        let lines = markdown.components(separatedBy: .newlines)
        guard lines.first?.trimmingCharacters(in: .whitespaces) == "---" else { return markdown }
        var seenEnd = false
        var bodyLines: [String] = []
        for line in lines.dropFirst() {
            if !seenEnd {
                if line.trimmingCharacters(in: .whitespaces) == "---" {
                    seenEnd = true
                }
            } else {
                bodyLines.append(line)
            }
        }
        return bodyLines.joined(separator: "\n")
    }
}
