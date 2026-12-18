import Foundation

/// Deep-link routes opened by Diemleaf Home Screen & Lock Screen WidgetKit widgets.
public enum DiemleafDeepLink: String, CaseIterable, Equatable, Sendable {
    case quickAdd = "quickadd"
    case calendar = "calendar"
    case reminders = "reminders"
    case integrated = "integrated"
    case unscheduled = "unscheduled"
    case pinned = "pinned"

    public var url: URL {
        URL(string: "diemleaf://\(rawValue)")!
    }

    public static func parse(_ url: URL) -> DiemleafDeepLink? {
        guard url.scheme?.lowercased() == "diemleaf" else { return nil }
        let host = (url.host ?? "").lowercased()
        return DiemleafDeepLink(rawValue: host)
    }
}
