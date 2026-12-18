import Foundation
import UserNotifications

/// Local-first, zero-network iPhone notification scheduler powered by UNUserNotificationCenter.
/// Maps all 4 Diemleaf AlertDeliveryMode options cleanly.
public actor LocalNotificationScheduler {
    public static let shared = LocalNotificationScheduler()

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
        center.removePendingNotificationRequests(withIdentifiers: [item.id])

        guard !item.isCompleted,
              item.alertMode != .none,
              let fireDate = item.startDate,
              fireDate > Date() else {
            return
        }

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
        let request = UNNotificationRequest(identifier: item.id, content: content, trigger: trigger)
        try? await center.add(request)
    }

    public func cancel(id: String) {
        UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: [id])
    }
}
