import SwiftUI
import WidgetKit

struct DiemleafWidgetEntry: TimelineEntry {
    let date: Date
    let title: String
    let subtitle: String
    let iconName: String
    let route: String
}

struct DiemleafStaticProvider: TimelineProvider {
    let title: String
    let subtitle: String
    let iconName: String
    let route: String

    func placeholder(in context: Context) -> DiemleafWidgetEntry {
        DiemleafWidgetEntry(date: Date(), title: title, subtitle: subtitle, iconName: iconName, route: route)
    }

    func getSnapshot(in context: Context, completion: @escaping (DiemleafWidgetEntry) -> Void) {
        completion(DiemleafWidgetEntry(date: Date(), title: title, subtitle: subtitle, iconName: iconName, route: route))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<DiemleafWidgetEntry>) -> Void) {
        let now = Date()
        let entry = DiemleafWidgetEntry(date: now, title: title, subtitle: subtitle, iconName: iconName, route: route)
        let next = Calendar.current.date(byAdding: .minute, value: 30, to: now) ?? now.addingTimeInterval(1800)
        completion(Timeline(entries: [entry], policy: .after(next)))
    }
}

struct DiemleafWidgetCardView: View {
    let entry: DiemleafWidgetEntry
    let isQuickAdd: Bool
    @Environment(\.widgetFamily) private var family
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let fg: Color = colorScheme == .dark ? .white : .black
        let bg: Color = colorScheme == .dark ? .black : .white
        let url = URL(string: "diemleaf://\(entry.route)")

        Group {
            switch family {
            case .accessoryCircular:
                ZStack {
                    AccessoryWidgetBackground()
                    Image(systemName: entry.iconName)
                        .font(.title3.weight(.semibold))
                }
            case .accessoryRectangular:
                HStack(spacing: 6) {
                    Image(systemName: entry.iconName)
                        .font(.headline)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(entry.title)
                            .font(.caption.bold())
                            .lineLimit(1)
                        Text(entry.subtitle)
                            .font(.caption2)
                            .lineLimit(1)
                    }
                    Spacer(minLength: 0)
                }
            default:
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        Image(systemName: entry.iconName)
                            .font(.title3.weight(.semibold))
                            .foregroundStyle(isQuickAdd ? .white : fg)
                        Spacer()
                        Text("Diemleaf")
                            .font(.caption2.weight(.semibold))
                            .foregroundStyle(isQuickAdd ? .white.opacity(0.85) : fg.opacity(0.7))
                    }
                    Spacer(minLength: 0)
                    Text(entry.title)
                        .font(.headline)
                        .foregroundStyle(isQuickAdd ? .white : fg)
                        .lineLimit(1)
                    Text(entry.subtitle)
                        .font(.caption)
                        .foregroundStyle(isQuickAdd ? .white.opacity(0.9) : fg.opacity(0.8))
                        .lineLimit(2)
                }
                .padding(14)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
                .containerBackground(for: .widget) {
                    if isQuickAdd {
                        Color(red: 0.0, green: 122.0 / 255.0, blue: 1.0)
                    } else {
                        bg
                    }
                }
            }
        }
        .widgetURL(url)
    }
}

struct QuickAddWidget: Widget {
    let kind = "DiemleafQuickAddWidget"
    var body: some WidgetConfiguration {
        StaticConfiguration(
            kind: kind,
            provider: DiemleafStaticProvider(
                title: "Quick Add",
                subtitle: "Tap + to add event or reminder",
                iconName: "plus",
                route: "quickadd"
            )
        ) { entry in
            DiemleafWidgetCardView(entry: entry, isQuickAdd: true)
        }
        .configurationDisplayName("Quick Add")
        .description("Add a Calendar event, Reminder, or Unscheduled note in plain English.")
        .supportedFamilies([.systemSmall, .systemMedium, .accessoryCircular, .accessoryRectangular])
    }
}

struct CalendarViewWidget: Widget {
    let kind = "DiemleafCalendarWidget"
    var body: some WidgetConfiguration {
        StaticConfiguration(
            kind: kind,
            provider: DiemleafStaticProvider(
                title: "Calendar View",
                subtitle: "Open your monthly Calendar",
                iconName: "calendar",
                route: "calendar"
            )
        ) { entry in
            DiemleafWidgetCardView(entry: entry, isQuickAdd: false)
        }
        .configurationDisplayName("Calendar View")
        .description("Jump straight to your Diemleaf Calendar tab.")
        .supportedFamilies([.systemSmall, .systemMedium, .accessoryCircular, .accessoryRectangular])
    }
}

struct RemindersViewWidget: Widget {
    let kind = "DiemleafRemindersWidget"
    var body: some WidgetConfiguration {
        StaticConfiguration(
            kind: kind,
            provider: DiemleafStaticProvider(
                title: "Reminders View",
                subtitle: "Open your Reminders list",
                iconName: "checkmark.circle",
                route: "reminders"
            )
        ) { entry in
            DiemleafWidgetCardView(entry: entry, isQuickAdd: false)
        }
        .configurationDisplayName("Reminders View")
        .description("Jump straight to your Diemleaf Reminders tab.")
        .supportedFamilies([.systemSmall, .systemMedium, .accessoryCircular, .accessoryRectangular])
    }
}

struct IntegratedViewWidget: Widget {
    let kind = "DiemleafIntegratedWidget"
    var body: some WidgetConfiguration {
        StaticConfiguration(
            kind: kind,
            provider: DiemleafStaticProvider(
                title: "Integrated View",
                subtitle: "Events & Reminders together",
                iconName: "list.bullet.rectangle",
                route: "integrated"
            )
        ) { entry in
            DiemleafWidgetCardView(entry: entry, isQuickAdd: false)
        }
        .configurationDisplayName("Integrated View")
        .description("Open your combined Calendar events and Reminders schedule.")
        .supportedFamilies([.systemSmall, .systemMedium, .accessoryCircular, .accessoryRectangular])
    }
}

struct UnscheduledViewWidget: Widget {
    let kind = "DiemleafUnscheduledWidget"
    var body: some WidgetConfiguration {
        StaticConfiguration(
            kind: kind,
            provider: DiemleafStaticProvider(
                title: "Unscheduled View",
                subtitle: "Plain-text untimed notes",
                iconName: "tray",
                route: "unscheduled"
            )
        ) { entry in
            DiemleafWidgetCardView(entry: entry, isQuickAdd: false)
        }
        .configurationDisplayName("Unscheduled View")
        .description("Review Unscheduled plain-text notes ready to schedule.")
        .supportedFamilies([.systemSmall, .systemMedium, .accessoryCircular, .accessoryRectangular])
    }
}

struct PinnedViewWidget: Widget {
    let kind = "DiemleafPinnedWidget"
    var body: some WidgetConfiguration {
        StaticConfiguration(
            kind: kind,
            provider: DiemleafStaticProvider(
                title: "Pinned View",
                subtitle: "Starred Calendar & Reminders",
                iconName: "star.fill",
                route: "pinned"
            )
        ) { entry in
            DiemleafWidgetCardView(entry: entry, isQuickAdd: false)
        }
        .configurationDisplayName("Pinned View")
        .description("Jump straight to your Pinned events and reminders.")
        .supportedFamilies([.systemSmall, .systemMedium, .accessoryCircular, .accessoryRectangular])
    }
}

@main
struct DiemleafWidgetsBundle: WidgetBundle {
    var body: some Widget {
        QuickAddWidget()
        CalendarViewWidget()
        RemindersViewWidget()
        IntegratedViewWidget()
        UnscheduledViewWidget()
        PinnedViewWidget()
    }
}
