import Foundation
import UserNotifications

/// Local-first, zero-network iPhone notification scheduler powered by UNUserNotificationCenter.
/// Maps all 4 Diemleaf AlertDeliveryMode options cleanly.
public actor LocalNotificationScheduler {
    public static let shared = LocalNotificationScheduler()
    private let maxPendingPerItem = 32

    public func requestAuthorization() async -> Bool {
        let center = UNUserNotificationCenter.current()
        return (try? await center.requestAuthorization(options: [.alert, .sound, .badge])) ?? false
    }

    public func authorizationStatusLabel() async -> String {
        let settings = await UNUserNotificationCenter.current().notificationSettings()
        switch settings.authorizationStatus {
        case .authorized: return "Authorized (local alerts active)"
        case .provisional: return "Provisional"
        case .ephemeral: return "Ephemeral"
        case .denied: return "Denied (enable in iPhone Settings -> Notifications)"
        case .notDetermined: return "Not requested yet"
        @unknown default: return "Unknown"
        }
    }

    public func schedule(for item: ScheduleItem) async {
        let center = UNUserNotificationCenter.current()
        let pending = await center.pendingNotificationRequests()
        let staleIds = pending.map(\.identifier).filter { $0 == item.id || $0.hasPrefix("\(item.id)#") }
        center.removePendingNotificationRequests(withIdentifiers: staleIds + [item.id])

        guard !item.isCompleted,
              item.alertMode != .none,
              let startDate = item.startDate else {
            return
        }

        let occurrences: [Date]
        if item.repeatRule.frequency == .none {
            occurrences = [startDate]
        } else {
            occurrences = item.repeatRule.occurrences(startingAt: startDate, windowLimit: maxPendingPerItem)
        }

        for fireDate in occurrences where fireDate > Date() {
            let content = UNMutableNotificationContent()
            content.title = item.kind == .event ? "Calendar Event" : "Reminder"
            content.body = item.title
            switch item.alertMode {
            case .none:
                return
            case .notifyNoAlarm:
                content.sound = nil
            case .notifyWithAlarm, .notifyWithAlarmAndVibration:
                content.sound = .default
            }

            let comps = Calendar.current.dateComponents([.year, .month, .day, .hour, .minute, .second], from: fireDate)
            let trigger = UNCalendarNotificationTrigger(dateMatching: comps, repeats: false)
            let identifier = item.repeatRule.frequency == .none
                ? item.id
                : "\(item.id)#\(Int(fireDate.timeIntervalSince1970))"
            let request = UNNotificationRequest(identifier: identifier, content: content, trigger: trigger)
            try? await center.add(request)
        }
    }

    public func cancel(id: String) {
        let center = UNUserNotificationCenter.current()
        Task {
            let pending = await center.pendingNotificationRequests()
            let ids = pending.map(\.identifier).filter { $0 == id || $0.hasPrefix("\(id)#") }
            center.removePendingNotificationRequests(withIdentifiers: ids + [id])
        }
    }
}
