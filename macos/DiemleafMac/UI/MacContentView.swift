import AppKit
import SwiftUI
import UniformTypeIdentifiers

private enum MacToolbarItem: Equatable {
    case none
    case filter
    case search
    case sort
    case settings
}

private enum MacFilterView: String, Equatable {
    case none = "NONE"
    case today = "TODAY"
    case tomorrow = "TOMORROW"
    case next7Days = "NEXT_7_DAYS"
    case all = "ALL"
    case pinned = "PINNED"
    case tags = "TAGS"
    case unscheduled = "UNSCHEDULED"

    var isPersistable: Bool { self != .tags }
}

private enum MacUiPersistence {
    private static var defaults: UserDefaults { .standard }
    private static let activeTabKey = "diemleaf.macos.ui.activeTab"
    private static let calendarListViewKey = "diemleaf.macos.ui.calendarListView"
    private static let pinnedSortKey = "diemleaf.macos.ui.pinnedSort"
    private static let tagsSortKey = "diemleaf.macos.ui.tagsSort"

    private static func sortKey(for tab: PrimaryTab) -> String { "diemleaf.macos.ui.sort.\(tab.rawValue)" }
    private static func filterKey(for tab: PrimaryTab) -> String { "diemleaf.macos.ui.filter.\(tab.rawValue)" }
    private static func tagKey(for tab: PrimaryTab) -> String { "diemleaf.macos.ui.tag.\(tab.rawValue)" }

    static func loadActiveTab() -> PrimaryTab {
        defaults.string(forKey: activeTabKey).flatMap(PrimaryTab.init(rawValue:)) ?? .calendar
    }
    static func saveActiveTab(_ tab: PrimaryTab) { defaults.set(tab.rawValue, forKey: activeTabKey) }

    static func loadCalendarListView() -> Bool { defaults.bool(forKey: calendarListViewKey) }
    static func saveCalendarListView(_ enabled: Bool) { defaults.set(enabled, forKey: calendarListViewKey) }

    static func loadSort(for tab: PrimaryTab) -> DiemleafSortOption {
        defaults.string(forKey: sortKey(for: tab)).flatMap(DiemleafSortOption.init(rawValue:)) ?? .oldestToNewest
    }
    static func saveSort(_ option: DiemleafSortOption, for tab: PrimaryTab) {
        defaults.set(option.rawValue, forKey: sortKey(for: tab))
    }

    static func loadFilter(for tab: PrimaryTab) -> MacFilterView {
        defaults.string(forKey: filterKey(for: tab)).flatMap(MacFilterView.init(rawValue:)) ?? .none
    }
    static func saveFilter(_ filter: MacFilterView, for tab: PrimaryTab) {
        guard filter.isPersistable else { return }
        defaults.set(filter.rawValue, forKey: filterKey(for: tab))
    }

    static func loadTag(for tab: PrimaryTab) -> String? {
        let raw = defaults.string(forKey: tagKey(for: tab))?.trimmingCharacters(in: .whitespacesAndNewlines)
        return raw?.isEmpty == false ? raw : nil
    }
    static func saveTag(_ tag: String?, for tab: PrimaryTab) {
        let clean = tag?.trimmingCharacters(in: .whitespacesAndNewlines)
        if let clean, !clean.isEmpty {
            defaults.set(clean, forKey: tagKey(for: tab))
        } else {
            defaults.removeObject(forKey: tagKey(for: tab))
        }
    }

    static func loadPinnedSort() -> DiemleafSortOption {
        defaults.string(forKey: pinnedSortKey).flatMap(DiemleafSortOption.init(rawValue:)) ?? .oldestToNewest
    }
    static func savePinnedSort(_ option: DiemleafSortOption) { defaults.set(option.rawValue, forKey: pinnedSortKey) }

    static func loadTagsSort() -> DiemleafSortOption {
        defaults.string(forKey: tagsSortKey).flatMap(DiemleafSortOption.init(rawValue:)) ?? .aToZ
    }
    static func saveTagsSort(_ option: DiemleafSortOption) { defaults.set(option.rawValue, forKey: tagsSortKey) }
}

private enum MacSettingsSection: String, CaseIterable, Identifiable {
    case about = "About"
    case alarmHealth = "Alarm & Notification Health"
    case help = "Help"
    case howTo = "How To"
    case lightDarkMode = "Light or Dark Mode"
    case markdownVault = "Markdown Notes Folder & Live Sync"
    case offlinePortability = "Offline Data Portability"
    case privacySecurity = "Privacy & Security"
    case shortcutKeys = "Shortcut Keys"
    case zeroPii = "Zero-PII Local-First Privacy"

    var id: String { rawValue }
}

struct MacContentView: View {
    @Bindable var store: MarkdownVaultStore
    @Environment(\.colorScheme) private var colorScheme

    @State private var activeTab: PrimaryTab = MacUiPersistence.loadActiveTab()
    @State private var activeToolbar: MacToolbarItem = {
        let tab = MacUiPersistence.loadActiveTab()
        let f = MacUiPersistence.loadFilter(for: tab)
        let t = MacUiPersistence.loadTag(for: tab)
        return (f != .none || t != nil) ? .filter : .none
    }()
    @State private var activeFilterView: MacFilterView = MacUiPersistence.loadFilter(for: MacUiPersistence.loadActiveTab())
    @State private var sortOption: DiemleafSortOption = MacUiPersistence.loadSort(for: MacUiPersistence.loadActiveTab())
    @State private var pinnedSortOption: DiemleafSortOption = MacUiPersistence.loadPinnedSort()
    @State private var tagsSortOption: DiemleafSortOption = MacUiPersistence.loadTagsSort()

    @State private var calendarTagFilter: String? = MacUiPersistence.loadTag(for: .calendar)
    @State private var remindersTagFilter: String? = MacUiPersistence.loadTag(for: .reminders)
    @State private var integratedTagFilter: String? = MacUiPersistence.loadTag(for: .integrated)
    @State private var tagSearchQuery: String = ""

    @State private var selectedDate: Date = Calendar.current.startOfDay(for: Date())
    @State private var displayedMonth: Date = Calendar.current.startOfDay(for: Date())
    @State private var isCalendarListView: Bool = MacUiPersistence.loadCalendarListView()
    @State private var searchQuery: String = ""

    @State private var showQuickAdd: Bool = false
    @State private var quickAddPrefill: String = ""
    @State private var editingItem: ScheduleItem? = nil

    @State private var showMonthTimeTravel: Bool = false
    @State private var showYearTimeTravel: Bool = false
    @State private var timeTravelInput: String = ""
    @State private var timeTravelError: String? = nil

    @State private var settingsSearchOpen: Bool = false
    @State private var settingsQuery: String = ""
    @State private var expandedSettingsSection: MacSettingsSection? = nil
    @State private var helpShortcutGuideExpanded: Bool = false
    @State private var editingShortcutAction: DiemleafShortcutAction? = nil
    @State private var notificationStatus: String = "Checking..."
    @State private var portabilityStatus: String? = nil
    @State private var showIcsExporter: Bool = false
    @State private var showIcsImporter: Bool = false
    @State private var exportDocument: IcsDocument = IcsDocument(text: "")

    private var activeTagFilter: String? {
        switch activeTab {
        case .calendar: return calendarTagFilter
        case .reminders: return remindersTagFilter
        case .integrated: return integratedTagFilter
        }
    }

    private func setActiveTagFilter(_ value: String?) {
        switch activeTab {
        case .calendar: calendarTagFilter = value
        case .reminders: remindersTagFilter = value
        case .integrated: integratedTagFilter = value
        }
        MacUiPersistence.saveTag(value, for: activeTab)
    }

    private func setFilterView(_ next: MacFilterView) {
        activeFilterView = next
        if next.isPersistable {
            MacUiPersistence.saveFilter(next, for: activeTab)
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            topToolbar

            Divider()
                .background(DiemleafColors.outline(colorScheme))

            mainContent
                .frame(maxWidth: .infinity, maxHeight: .infinity)

            bottomDualBar
        }
        .background(DiemleafColors.surface(colorScheme))
        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
        .onReceive(NotificationCenter.default.publisher(for: .diemleafOpenHelpShortcutKeys)) { _ in
            activeToolbar = .settings
            expandedSettingsSection = .help
            helpShortcutGuideExpanded = true
        }
        .onReceive(NotificationCenter.default.publisher(for: .diemleafOpenSettingsShortcuts)) { _ in
            activeToolbar = .settings
            expandedSettingsSection = .shortcutKeys
        }
        .task {
            notificationStatus = await LocalNotificationScheduler.shared.authorizationStatusLabel()
        }
        .sheet(isPresented: $showQuickAdd) {
            MacQuickAddSheet(store: store, initialText: quickAddPrefill)
                .frame(minWidth: 520, minHeight: 520)
        }
        .sheet(item: $editingItem) { item in
            MacItemEditorSheet(store: store, item: item)
                .frame(minWidth: 580, minHeight: 620)
        }
        .sheet(item: $editingShortcutAction) { action in
            MacChangeShortcutSheet(store: store, action: action)
                .frame(minWidth: 460, minHeight: 280)
        }
        .sheet(isPresented: $showMonthTimeTravel) {
            timeTravelSheet(isYear: false)
                .frame(minWidth: 380, minHeight: 200)
        }
        .sheet(isPresented: $showYearTimeTravel) {
            timeTravelSheet(isYear: true)
                .frame(minWidth: 380, minHeight: 200)
        }
        .fileExporter(
            isPresented: $showIcsExporter,
            document: exportDocument,
            contentType: UTType(filenameExtension: "ics") ?? .plainText,
            defaultFilename: "diemleaf-backup.ics"
        ) { result in
            switch result {
            case .success:
                portabilityStatus = "Exported \(store.items.count) items to .ics"
            case .failure(let err):
                portabilityStatus = "Export failed: \(err.localizedDescription)"
            }
        }
        .fileImporter(
            isPresented: $showIcsImporter,
            allowedContentTypes: [UTType(filenameExtension: "ics") ?? .plainText, .plainText],
            allowsMultipleSelection: false
        ) { result in
            switch result {
            case .success(let urls):
                guard let url = urls.first else { return }
                let accessed = url.startAccessingSecurityScopedResource()
                defer { if accessed { url.stopAccessingSecurityScopedResource() } }
                do {
                    let raw = try String(contentsOf: url, encoding: .utf8)
                    let imported = try IcsCodec.importIcs(raw)
                    for item in imported {
                        store.saveItem(item)
                    }
                    portabilityStatus = "Imported \(imported.count) items from .ics"
                } catch {
                    portabilityStatus = "Import failed: \(error.localizedDescription)"
                }
            case .failure(let err):
                portabilityStatus = "Import cancelled: \(err.localizedDescription)"
            }
        }
    }

    private var topToolbar: some View {
        VStack(spacing: 8) {
            HStack(spacing: 10) {
                toolbarButton("Filter", item: .filter)
                toolbarButton("Search", item: .search)
                toolbarButton("Sort", item: .sort)
                toolbarButton("Settings", item: .settings)
            }
            .padding(.horizontal, 16)
            .padding(.top, 12)
            .padding(.bottom, (activeToolbar == .none || activeToolbar == .settings) ? 10 : 4)

            if activeToolbar == .filter {
                let hasActiveFilter = activeFilterView != .none || activeTagFilter != nil
                VStack(spacing: 8) {
                    HStack(spacing: 8) {
                        filterChip("Today", target: .today)
                        filterChip("Tomorrow", target: .tomorrow)
                        filterChip("7 days", target: .next7Days)
                        filterChip("All", target: .all)
                    }
                    HStack(spacing: 8) {
                        filterChip("Pinned", target: .pinned)
                        filterChip("Tags", target: .tags)
                        filterChip("Unscheduled", target: .unscheduled)
                        if hasActiveFilter {
                            Button {
                                setFilterView(.none)
                                setActiveTagFilter(nil)
                                activeToolbar = .none
                            } label: {
                                Text("Show All (Clear Filter)")
                                    .frame(maxWidth: .infinity)
                            }
                            .buttonStyle(DiemleafTapButtonStyle())
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 10)
            } else if activeToolbar == .sort {
                HStack(spacing: 8) {
                    ForEach(DiemleafSortOption.allCases) { opt in
                        let selected = sortOption == opt
                        Button {
                            sortOption = opt
                            MacUiPersistence.saveSort(opt, for: activeTab)
                        } label: {
                            Text(selected ? "✓ \(opt.label)" : opt.label)
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(DiemleafTapButtonStyle(isSelected: selected))
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 10)
            } else if activeToolbar == .search {
                HStack(spacing: 8) {
                    TextField("Search plain text...", text: $searchQuery)
                        .textFieldStyle(.plain)
                        .padding(10)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                        )
                        .onChange(of: searchQuery) { _, newValue in
                            let clean = DiemleafPlainText.sanitize(newValue)
                            if clean != newValue { searchQuery = clean }
                        }
                    if !searchQuery.isEmpty {
                        Button("Clear") { searchQuery = "" }
                            .buttonStyle(DiemleafTapButtonStyle())
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 10)
            }
        }
    }

    private func toolbarButton(_ title: String, item: MacToolbarItem) -> some View {
        let isSelected = activeToolbar == item
        return Button {
            if isSelected {
                activeToolbar = .none
                if item == .filter && activeFilterView == .tags {
                    activeFilterView = MacUiPersistence.loadFilter(for: activeTab)
                }
            } else {
                activeToolbar = item
                if item != .filter && activeFilterView == .tags {
                    activeFilterView = MacUiPersistence.loadFilter(for: activeTab)
                }
            }
        } label: {
            Text(isSelected ? "✓ \(title)" : title)
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(DiemleafTapButtonStyle(isSelected: isSelected))
    }

    private func filterChip(_ title: String, target: MacFilterView) -> some View {
        let selected = activeFilterView == target
        return Button {
            if target == .today && activeTab == .calendar {
                let today = Calendar.current.startOfDay(for: Date())
                selectedDate = today
                displayedMonth = today
                setFilterView(selected ? .none : .today)
            } else {
                setFilterView(selected ? .none : target)
            }
        } label: {
            Text(selected ? "✓ \(title)" : title)
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(DiemleafTapButtonStyle(isSelected: selected))
    }

    @ViewBuilder
    private var mainContent: some View {
        if activeToolbar == .settings {
            settingsPaneView
        } else if activeFilterView == .pinned {
            pinnedSectionView
        } else if activeFilterView == .tags {
            tagsFullScreenPane
        } else if activeFilterView == .unscheduled {
            unscheduledPaneView
        } else if activeFilterView == .today && activeTab != .calendar {
            todayFilteredView
        } else if activeFilterView == .tomorrow {
            windowFilteredView(mode: .tomorrow)
        } else if activeFilterView == .next7Days {
            windowFilteredView(mode: .next7Days)
        } else if activeFilterView == .all {
            windowFilteredView(mode: .all)
        } else {
            switch activeTab {
            case .calendar: calendarTabView
            case .reminders: remindersTabView
            case .integrated: integratedTabView
            }
        }
    }

    private var calendarTabView: some View {
        let cal = Calendar.current
        let monthTitle = displayedMonth.formatted(.dateTime.month(.wide))
        let yearTitle = displayedMonth.formatted(.dateTime.year())
        let events = scopedItemsForActiveTab()
        let visibleEvents: [ScheduleItem] = activeToolbar == .search || isCalendarListView
            ? events
            : events.filter { item in
                guard let start = item.startDate else { return false }
                let dates = item.repeatRule.occurrences(startingAt: start, calendar: cal)
                return dates.contains { cal.isDate($0, inSameDayAs: selectedDate) }
            }

        return ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                if activeToolbar != .search {
                    Button {
                        isCalendarListView.toggle()
                        MacUiPersistence.saveCalendarListView(isCalendarListView)
                    } label: {
                        Text(isCalendarListView ? "✓ Calendar List" : "Calendar List")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle(isSelected: isCalendarListView))
                    .accessibilityLabel("Calendar List")

                    if isCalendarListView {
                        Text("All Calendar Events (\(visibleEvents.count)) • \(sortOption.label)")
                            .font(.headline)
                    } else {
                    HStack(spacing: 10) {
                        Button {
                            if let prev = cal.date(byAdding: .month, value: -1, to: displayedMonth) {
                                displayedMonth = prev
                            }
                        } label: {
                            Image(systemName: "chevron.left")
                        }
                        .buttonStyle(DiemleafTapButtonStyle())

                        Spacer()

                        Button(monthTitle) {
                            timeTravelInput = ""
                            timeTravelError = nil
                            showMonthTimeTravel = true
                        }
                        .buttonStyle(DiemleafTapButtonStyle())

                        Button(yearTitle) {
                            timeTravelInput = ""
                            timeTravelError = nil
                            showYearTimeTravel = true
                        }
                        .buttonStyle(DiemleafTapButtonStyle())

                        Spacer()

                        Button {
                            if let next = cal.date(byAdding: .month, value: 1, to: displayedMonth) {
                                displayedMonth = next
                            }
                        } label: {
                            Image(systemName: "chevron.right")
                        }
                        .buttonStyle(DiemleafTapButtonStyle())
                    }

                    monthGridView(for: displayedMonth)

                    Text(selectedDate.formatted(.dateTime.weekday(.wide).day().month(.wide)))
                        .font(.headline)
                    }
                }

                if visibleEvents.isEmpty {
                    Text(activeToolbar == .search || isCalendarListView ? "No matching calendar events." : "No events scheduled for this day.")
                        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
                        .padding(.vertical, 8)
                } else {
                    ForEach(visibleEvents) { item in
                        itemRow(item)
                    }
                }
            }
            .padding(20)
        }
    }

    private func monthGridView(for month: Date) -> some View {
        let cal = Calendar.current
        let range = cal.range(of: .day, in: .month, for: month) ?? 1..<31
        let firstOfMonth = cal.date(from: cal.dateComponents([.year, .month], from: month)) ?? month
        let weekdayOfFirst = cal.component(.weekday, from: firstOfMonth)
        let leadingBlanks = (weekdayOfFirst + 5) % 7
        let weekdays = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"]
        let columns = Array(repeating: GridItem(.flexible(), spacing: 8), count: 7)

        return VStack(spacing: 8) {
            LazyVGrid(columns: columns, spacing: 8) {
                ForEach(weekdays, id: \.self) { label in
                    Text(label)
                        .font(.caption.weight(.semibold))
                        .frame(maxWidth: .infinity)
                }
            }
            LazyVGrid(columns: columns, spacing: 8) {
                ForEach(0..<leadingBlanks, id: \.self) { _ in
                    Color.clear.frame(height: 36)
                }
                ForEach(Array(range), id: \.self) { day in
                    if let cellDate = cal.date(byAdding: .day, value: day - 1, to: firstOfMonth) {
                        let isSelected = cal.isDate(cellDate, inSameDayAs: selectedDate)
                        Button {
                            selectedDate = cellDate
                        } label: {
                            Text("\(day)")
                                .frame(maxWidth: .infinity, minHeight: 44)
                        }
                        .buttonStyle(DiemleafTapButtonStyle(isSelected: isSelected, cornerRadius: 8))
                        .accessibilityLabel(cellDate.formatted(.dateTime.weekday(.wide).day().month(.wide).year()))
                        .accessibilityAddTraits(isSelected ? .isSelected : [])
                    }
                }
            }
        }
    }

    private var remindersTabView: some View {
        let reminders = scopedItemsForActiveTab()
        return ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                if reminders.isEmpty {
                    Text("No reminders yet. Click + to add one in plain English.")
                        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
                        .padding(.vertical, 12)
                } else {
                    ForEach(reminders) { item in
                        itemRow(item)
                    }
                }
            }
            .padding(20)
        }
    }

    private var integratedTabView: some View {
        let allScheduled = scopedItemsForActiveTab()
        return ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                Text("All scheduled calendar events and reminders • \(sortOption.label)")
                    .font(.caption)
                    .foregroundStyle(DiemleafColors.onSurface(colorScheme))
                if allScheduled.isEmpty {
                    Text("No scheduled calendar events or reminders yet.")
                        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
                        .padding(.vertical, 12)
                } else {
                    ForEach(allScheduled) { item in
                        itemRow(item)
                    }
                }
            }
            .padding(20)
        }
    }

    private var pinnedSectionView: some View {
        let scoped = scopedItemsForActiveTab().filter { $0.isPinned }
        let sorted = pinnedSortOption.sortItems(scoped)
        return ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    Text("Pinned (\(activeTab.rawValue))")
                        .font(.headline)
                    Spacer()
                    Menu {
                        ForEach(DiemleafSortOption.allCases) { opt in
                            Button(pinnedSortOption == opt ? "✓ \(opt.label)" : opt.label) {
                                pinnedSortOption = opt
                                MacUiPersistence.savePinnedSort(opt)
                            }
                        }
                    } label: {
                        Text("Sort: \(pinnedSortOption.label)")
                    }
                    .buttonStyle(DiemleafTapButtonStyle())
                }
                if sorted.isEmpty {
                    Text("No pinned items in \(activeTab.rawValue).")
                        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
                } else {
                    ForEach(sorted) { item in itemRow(item) }
                }
            }
            .padding(20)
        }
    }

    private var tagsFullScreenPane: some View {
        let summaries = scopedTagSummaries()
        let filtered = summaries.filter { summary in
            let q = tagSearchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
            return q.isEmpty || summary.name.lowercased().contains(q)
        }
        let sorted: [TagSummary] = {
            switch tagsSortOption {
            case .aToZ: return filtered.sorted { $0.name < $1.name }
            case .zToA: return filtered.sorted { $0.name > $1.name }
            case .newestToOldest, .dateTimeDescending: return filtered.sorted { $0.latestUpdatedAt > $1.latestUpdatedAt }
            case .oldestToNewest, .dateTimeAscending: return filtered.sorted { $0.latestUpdatedAt < $1.latestUpdatedAt }
            }
        }()

        return ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                Text("Tags (\(activeTab.rawValue))")
                    .font(.title3.bold())
                TextField("Master Search Tags", text: $tagSearchQuery)
                    .textFieldStyle(.plain)
                    .padding(10)
                    .overlay(
                        RoundedRectangle(cornerRadius: 10, style: .continuous)
                            .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                    )
                Menu {
                    ForEach(DiemleafSortOption.allCases) { opt in
                        Button(tagsSortOption == opt ? "✓ \(opt.label)" : opt.label) {
                            tagsSortOption = opt
                            MacUiPersistence.saveTagsSort(opt)
                        }
                    }
                } label: {
                    Text("Sort: \(tagsSortOption.label)")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(DiemleafTapButtonStyle())

                Button {
                    activeFilterView = MacUiPersistence.loadFilter(for: activeTab)
                } label: {
                    Text("Back").frame(maxWidth: .infinity)
                }
                .buttonStyle(DiemleafTapButtonStyle())

                Button {
                    setActiveTagFilter(nil)
                } label: {
                    HStack {
                        Text(activeTagFilter == nil ? "✓ All tags (no tag filter)" : "All tags (no tag filter)")
                        Spacer()
                        Text("\(summaries.count) total").font(.caption)
                    }
                }
                .buttonStyle(DiemleafTapButtonStyle(isSelected: activeTagFilter == nil))

                ForEach(sorted) { summary in
                    let selected = activeTagFilter == summary.name
                    Button {
                        setActiveTagFilter(selected ? nil : summary.name)
                    } label: {
                        HStack {
                            Text(selected ? "✓ #\(summary.name)" : "#\(summary.name)")
                            Spacer()
                            Text("\(summary.count)").font(.caption)
                        }
                    }
                    .buttonStyle(DiemleafTapButtonStyle(isSelected: selected))
                }
            }
            .padding(20)
        }
    }

    private var unscheduledPaneView: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                Text("Unscheduled (\(store.unscheduledNotes.count))")
                    .font(.headline)
                if store.unscheduledNotes.isEmpty {
                    Text("No unscheduled notes yet.")
                        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
                } else {
                    ForEach(store.unscheduledNotes) { note in
                        HStack {
                            Text(note.text)
                                .frame(maxWidth: .infinity, alignment: .leading)
                            Button("Send to Quick Add") {
                                quickAddPrefill = note.text
                                showQuickAdd = true
                            }
                            .buttonStyle(DiemleafTapButtonStyle())
                            Button("Delete") {
                                store.deleteUnscheduledNote(id: note.id)
                            }
                            .buttonStyle(DiemleafTapButtonStyle(isDestructive: true))
                        }
                        .padding(12)
                        .overlay(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                        )
                    }
                }
            }
            .padding(20)
        }
    }

    private var todayFilteredView: some View {
        let cal = Calendar.current
        let today = Date()
        let items = scopedItemsForActiveTab().filter { item in
            guard let start = item.startDate else { return false }
            let dates = item.repeatRule.occurrences(startingAt: start, calendar: cal)
            return dates.contains { cal.isDate($0, inSameDayAs: today) }
        }
        return ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                Text("Today (\(activeTab.rawValue))").font(.headline)
                if items.isEmpty {
                    Text("Nothing scheduled for today in \(activeTab.rawValue).")
                        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
                } else {
                    ForEach(items) { item in itemRow(item) }
                }
            }
            .padding(20)
        }
    }

    private func windowFilteredView(mode: MacFilterView) -> some View {
        let cal = Calendar.current
        let startOfToday = cal.startOfDay(for: Date())
        let startOfTomorrow = cal.date(byAdding: .day, value: 1, to: startOfToday) ?? startOfToday
        let endOf7Days = cal.date(byAdding: .day, value: 6, to: startOfToday) ?? startOfToday
        let endOf7DaysMax = cal.date(byAdding: DateComponents(day: 7, second: -1), to: startOfToday) ?? endOf7Days

        let scoped = scopedItemsForActiveTab()
        let items: [ScheduleItem] = {
            switch mode {
            case .tomorrow:
                return scoped.filter { item in
                    guard let start = item.startDate else { return false }
                    let dates = item.repeatRule.occurrences(startingAt: start, calendar: cal)
                    return dates.contains { cal.isDate($0, inSameDayAs: startOfTomorrow) }
                }
            case .next7Days:
                return scoped.filter { item in
                    guard let start = item.startDate else { return false }
                    let dates = item.repeatRule.occurrences(startingAt: start, calendar: cal)
                    return dates.contains { $0 >= startOfToday && $0 <= endOf7DaysMax }
                }
            case .all:
                return scoped
            default:
                return scoped
            }
        }()

        let headerTitle: String = {
            switch mode {
            case .tomorrow: return "Tomorrow"
            case .next7Days: return "Next 7 days"
            case .all: return "All items"
            default: return "Today"
            }
        }()

        let scopeListLabel: String = {
            switch activeTab {
            case .calendar: return "Calendar List"
            case .reminders: return "Reminders List"
            case .integrated: return "Integrated List"
            }
        }()

        let subtitlePrefix: String = {
            switch mode {
            case .tomorrow:
                return startOfTomorrow.formatted(.dateTime.weekday(.wide).day().month(.wide))
            case .next7Days:
                let s = startOfToday.formatted(.dateTime.weekday(.abbreviated).day().month(.abbreviated))
                let e = endOf7Days.formatted(.dateTime.weekday(.abbreviated).day().month(.abbreviated))
                return "\(s) – \(e)"
            case .all:
                return items.count == 1 ? "1 item" : "\(items.count) items"
            default:
                return startOfToday.formatted(.dateTime.weekday(.wide).day().month(.wide))
            }
        }()

        let emptyText: String = {
            switch (mode, activeTab) {
            case (.tomorrow, .calendar): return "No calendar events tomorrow."
            case (.tomorrow, .reminders): return "No reminders tomorrow."
            case (.tomorrow, .integrated): return "Nothing scheduled for tomorrow."
            case (.next7Days, .calendar): return "No calendar events in the next 7 days."
            case (.next7Days, .reminders): return "No reminders in the next 7 days."
            case (.next7Days, .integrated): return "Nothing scheduled in the next 7 days."
            case (.all, .calendar): return "No calendar events yet."
            case (.all, .reminders): return "No reminders yet."
            default: return "No items yet."
            }
        }()

        return ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(headerTitle)
                        .font(.title2.bold())
                    Text("\(subtitlePrefix) • \(scopeListLabel)")
                        .font(.subheadline)
                        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
                }
                if items.isEmpty {
                    Text(emptyText)
                        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
                        .padding(.vertical, 8)
                } else {
                    let occDate: Date? = (mode == .tomorrow) ? startOfTomorrow : startOfToday
                    ForEach(items) { item in itemRow(item, occurrenceDate: occDate) }
                }
            }
            .padding(20)
        }
    }

    private var settingsPaneView: some View {
        let sortedSections = MacSettingsSection.allCases
            .sorted { $0.rawValue.lowercased() < $1.rawValue.lowercased() }
            .filter { sec in
                let q = settingsQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
                return q.isEmpty || sec.rawValue.lowercased().contains(q)
            }

        return ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                Text("Settings")
                    .font(.title2.bold())

                settingsAccordionButton("Search Settings", isExpanded: settingsSearchOpen) {
                    settingsSearchOpen.toggle()
                }
                if settingsSearchOpen {
                    TextField("Search Settings, Help & Shortcut Keys", text: $settingsQuery)
                        .textFieldStyle(.plain)
                        .padding(10)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                        )
                }

                ForEach(sortedSections) { section in
                    let isExpanded = expandedSettingsSection == section
                    settingsAccordionButton(section.rawValue, isExpanded: isExpanded) {
                        expandedSettingsSection = isExpanded ? nil : section
                    }
                    if isExpanded {
                        VStack(alignment: .leading, spacing: 10) {
                            settingsSectionBody(section)
                        }
                        .padding(14)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .overlay(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                        )
                    }
                }
            }
            .padding(20)
        }
    }

    private func settingsAccordionButton(_ title: String, isExpanded: Bool, onTap: @escaping () -> Void) -> some View {
        Button(action: onTap) {
            HStack {
                Text(isExpanded ? "✓ \(title)" : title)
                Spacer()
                Image(systemName: isExpanded ? "chevron.up" : "chevron.down")
            }
        }
        .buttonStyle(DiemleafTapButtonStyle(isSelected: isExpanded, cornerRadius: 12))
    }

    @ViewBuilder
    private func settingsSectionBody(_ section: MacSettingsSection) -> some View {
        switch section {
        case .about:
            Text("Diemleaf — Integrated Plain-Text Calendar & Reminders (macOS)\nVersion: 1.0.0 (Build 2027-01-01)\nBundle: com.crispvanelabs.diemleaf\nSandbox: App Sandbox Enabled (Zero Network Entitlements)\nStorage: Single-Instance Markdown Vault (Bi-Directional Live Sync)")
                .font(.caption)

        case .alarmHealth:
            Text("Local Notification Status: \(notificationStatus)")
                .font(.caption)
            Button {
                Task {
                    _ = await LocalNotificationScheduler.shared.requestAuthorization()
                    notificationStatus = await LocalNotificationScheduler.shared.authorizationStatusLabel()
                }
            } label: {
                Text("Request / Refresh Notification Permission")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(DiemleafTapButtonStyle())

        case .help:
            settingsAccordionButton("Shortcut Keys", isExpanded: helpShortcutGuideExpanded) {
                helpShortcutGuideExpanded.toggle()
            }
            if helpShortcutGuideExpanded {
                VStack(alignment: .leading, spacing: 8) {
                    Text("Shortcut Keys Guide (Alphabetical A to Z)")
                        .font(.subheadline.bold())
                    Text("Vanilla installation assigns no shortcut keys to any element. Use Settings -> Shortcut Keys to assign or change shortcut keys.")
                        .font(.caption)
                        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
                    ForEach(Array(DiemleafShortcutAction.alphabeticalEntries.enumerated()), id: \.element.id) { idx, action in
                        if idx > 0 { Divider().background(DiemleafColors.outline(colorScheme)) }
                        let assigned = store.shortcuts[action]
                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(action.displayName).font(.subheadline.weight(.semibold))
                                Text("\(action.area) — \(action.description)")
                                    .font(.caption)
                                    .foregroundStyle(DiemleafColors.onSurface(colorScheme))
                            }
                            Spacer()
                            Text(assigned ?? "Not assigned")
                                .font(.caption.monospaced())
                                .fontWeight(assigned != nil ? .bold : .regular)
                        }
                    }
                    Button {
                        expandedSettingsSection = .shortcutKeys
                    } label: {
                        Text("Customize in Settings -> Shortcut Keys").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle())
                }
                .padding(12)
                .overlay(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                )
            }

        case .howTo:
            Text("1. Click the blue + button to add events or reminders using plain English words ('two thirty pm', 'forty five minutes', 'Thu').\n2. Leave out date/time to save directly into Unscheduled_Diemleaf.\n3. Click any event or reminder to edit start/end, plain-English duration, time zone, repeat rules, alerts, tags, or pin.\n4. Use the macOS Help menu bar -> Shortcut Keys anytime to review assigned shortcuts.")
                .font(.caption)

        case .lightDarkMode:
            HStack(spacing: 8) {
                ForEach(ThemeMode.allCases) { mode in
                    let selected = store.themeMode == mode
                    Button {
                        store.setThemeMode(mode)
                    } label: {
                        Text(selected ? "✓ \(mode.label)" : mode.label)
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle(isSelected: selected))
                }
            }

        case .markdownVault:
            Text("Active Folder: \(store.rootURL.lastPathComponent)\nSingle-instance folders: Calendar_Diemleaf/ • Reminders_Diemleaf/ • Unscheduled_Diemleaf/ • Settings_Diemleaf/settings.md\nBi-directional live sync active (\(store.lastPollMicros) us check) — checks and reuses existing local or iCloud Drive, Google Drive, OneDrive, or Dropbox folders without duplicating.")
                .font(.caption)
            HStack(spacing: 10) {
                Button {
                    if let picked = MacVaultBookmarkManager.shared.chooseFolderViaOpenPanel() {
                        store.switchRootFolder(to: picked)
                    }
                } label: {
                    Text("Choose Folder").frame(maxWidth: .infinity)
                }
                .buttonStyle(DiemleafTapButtonStyle())

                Button {
                    store.syncNow()
                } label: {
                    Text("Sync Now").frame(maxWidth: .infinity)
                }
                .buttonStyle(DiemleafTapButtonStyle())

                Button {
                    MacVaultBookmarkManager.shared.clearSavedFolder()
                    store.resetToDefaultLocalFolder()
                } label: {
                    Text("Reset to Local").frame(maxWidth: .infinity)
                }
                .buttonStyle(DiemleafTapButtonStyle())
            }

        case .offlinePortability:
            HStack(spacing: 10) {
                Button {
                    exportDocument = IcsDocument(text: IcsCodec.export(store.items))
                    showIcsExporter = true
                } label: {
                    Text("Export .ics").frame(maxWidth: .infinity)
                }
                .buttonStyle(DiemleafTapButtonStyle())

                Button {
                    showIcsImporter = true
                } label: {
                    Text("Import .ics").frame(maxWidth: .infinity)
                }
                .buttonStyle(DiemleafTapButtonStyle())
            }
            if let status = portabilityStatus {
                Text(status).font(.caption)
            }

        case .privacySecurity:
            Text("macOS App Sandbox enabled with zero network entitlements, zero telemetry, zero analytics, and plain-text-only input hardening.")
                .font(.caption)

        case .shortcutKeys:
            let assignedCount = store.shortcuts.count
            let totalCount = DiemleafShortcutAction.alphabeticalEntries.count
            Text("Assigned: \(assignedCount) of \(totalCount) elements. Default vanilla setup leaves all shortcut keys unassigned.")
                .font(.caption)
                .foregroundStyle(DiemleafColors.onSurface(colorScheme))
            Button {
                store.clearAllShortcuts()
            } label: {
                Text("Clear All Shortcuts (Vanilla Default)").frame(maxWidth: .infinity)
            }
            .buttonStyle(DiemleafTapButtonStyle())
            .disabled(assignedCount == 0)

            ForEach(Array(DiemleafShortcutAction.alphabeticalEntries.enumerated()), id: \.element.id) { idx, action in
                if idx > 0 { Divider().background(DiemleafColors.outline(colorScheme)) }
                let assigned = store.shortcuts[action]
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(action.displayName).font(.subheadline.weight(.semibold))
                        Text(assigned ?? "Not assigned").font(.caption.monospaced())
                    }
                    Spacer()
                    Button("Change") { editingShortcutAction = action }
                        .buttonStyle(DiemleafTapButtonStyle())
                }
            }

        case .zeroPii:
            Text("Zero personal information, schedule entries, or device identifiers ever leave your Mac.")
                .font(.caption)
        }
    }

    private func itemRow(_ item: ScheduleItem, occurrenceDate: Date? = nil) -> some View {
        let rowCompleted = item.isCompleted(on: occurrenceDate ?? Date())
        return HStack(spacing: 12) {
            Button {
                store.toggleComplete(id: item.id, occurrenceDate: occurrenceDate)
            } label: {
                Image(systemName: item.kind == .reminder
                      ? (rowCompleted ? "checkmark.square.fill" : "square")
                      : "calendar")
                    .font(.title3)
            }
            .buttonStyle(.plain)

            Button {
                editingItem = item
            } label: {
                VStack(alignment: .leading, spacing: 3) {
                    Text(item.title)
                        .font(.body.weight(.medium))
                        .strikethrough(rowCompleted)
                    if let start = item.startDate {
                        Text(start.formatted(date: .abbreviated, time: .shortened))
                            .font(.caption)
                            .foregroundStyle(DiemleafColors.onSurface(colorScheme))
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .buttonStyle(.plain)

            Button {
                store.togglePin(id: item.id)
            } label: {
                Image(systemName: item.isPinned ? "star.fill" : "star")
                    .foregroundStyle(item.isPinned ? DiemleafColors.starYellow : DiemleafColors.onSurface(colorScheme))
            }
            .buttonStyle(.plain)
        }
        .padding(12)
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
        )
    }

    private var bottomDualBar: some View {
        VStack(spacing: 8) {
            Divider().background(DiemleafColors.outline(colorScheme))

            Button {
                quickAddPrefill = ""
                showQuickAdd = true
            } label: {
                Image(systemName: "plus")
                    .font(.title2.weight(.semibold))
                    .accessibilityLabel("Quick Add")
            }
            .buttonStyle(DiemleafQuickAddButtonStyle())
            .padding(.top, 6)

            HStack(spacing: 10) {
                ForEach(PrimaryTab.allCases) { tab in
                    let isSelected = activeTab == tab
                    Button {
                        activeTab = tab
                        MacUiPersistence.saveActiveTab(tab)
                        let restoredFilter = MacUiPersistence.loadFilter(for: tab)
                        activeFilterView = restoredFilter
                        sortOption = MacUiPersistence.loadSort(for: tab)
                        let restoredTag = MacUiPersistence.loadTag(for: tab)
                        if activeToolbar == .settings {
                            activeToolbar = (restoredFilter != .none || restoredTag != nil) ? .filter : .none
                        } else if activeToolbar != .search && activeToolbar != .sort {
                            activeToolbar = (restoredFilter != .none || restoredTag != nil) ? .filter : .none
                        }
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: tab.systemImage)
                            Text(isSelected ? "✓ \(tab.rawValue)" : tab.rawValue)
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle(isSelected: isSelected, cornerRadius: 12))
                }
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 12)
        }
        .background(DiemleafColors.surface(colorScheme))
    }

    private func timeTravelSheet(isYear: Bool) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(isYear ? "Jump to Year" : "Jump to Month").font(.headline)
            TextField(isYear ? "e.g. 2027" : "e.g. March, Mar, or 3", text: $timeTravelInput)
                .textFieldStyle(.plain)
                .padding(10)
                .overlay(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                )
            if let err = timeTravelError {
                Text(err).font(.caption).foregroundStyle(DiemleafColors.deleteRed)
            }
            HStack(spacing: 10) {
                Button("Cancel") {
                    showMonthTimeTravel = false
                    showYearTimeTravel = false
                }
                .buttonStyle(DiemleafTapButtonStyle())

                Button("Time Travel") {
                    let cal = Calendar.current
                    var comps = cal.dateComponents([.year, .month, .day], from: displayedMonth)
                    comps.day = 1
                    if isYear {
                        if let year = TimeTravelParser.parseYear(timeTravelInput) {
                            comps.year = year
                            if let target = cal.date(from: comps) {
                                displayedMonth = target; selectedDate = target
                            }
                            showYearTimeTravel = false
                        } else {
                            timeTravelError = "Enter a valid year between 1900 and 2300."
                        }
                    } else {
                        if let month = TimeTravelParser.parseMonth(timeTravelInput) {
                            comps.month = month
                            if let target = cal.date(from: comps) {
                                displayedMonth = target; selectedDate = target
                            }
                            showMonthTimeTravel = false
                        } else {
                            timeTravelError = "Enter a month name or number (e.g. March, Mar, or 3)."
                        }
                    }
                }
                .buttonStyle(DiemleafTapButtonStyle())
            }
        }
        .padding(20)
        .background(DiemleafColors.surface(colorScheme))
        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
    }

    private func scopedItemsForActiveTab() -> [ScheduleItem] {
        let base: [ScheduleItem] = {
            switch activeTab {
            case .calendar: return store.items.filter { $0.kind == .event }
            case .reminders: return store.items.filter { $0.kind == .reminder }
            case .integrated: return store.items
            }
        }()
        let tagFiltered = activeTagFilter.map { tag in
            base.filter { $0.tags.contains(tag) }
        } ?? base
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let tokens = q.split(whereSeparator: { $0.isWhitespace }).map(String.init)
        let searched = q.isEmpty ? tagFiltered : tagFiltered.filter { item in
            let haystack = ([item.title] + item.tags).joined(separator: " ").lowercased()
            return tokens.allSatisfy { haystack.contains($0) }
        }
        return sortOption.sortItems(searched)
    }

    private func scopedTagSummaries() -> [TagSummary] {
        let base: [ScheduleItem] = {
            switch activeTab {
            case .calendar: return store.items.filter { $0.kind == .event }
            case .reminders: return store.items.filter { $0.kind == .reminder }
            case .integrated: return store.items
            }
        }()
        var counts: [String: (Int, Date)] = [:]
        for item in base {
            for tag in item.tags {
                let prev = counts[tag]
                counts[tag] = ((prev?.0 ?? 0) + 1, max(prev?.1 ?? .distantPast, item.updatedAt))
            }
        }
        return counts.map { TagSummary(name: $0.key, count: $0.value.0, latestUpdatedAt: $0.value.1) }
    }
}

private struct MacQuickAddSheet: View {
    @Bindable var store: MarkdownVaultStore
    let initialText: String
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme

    @State private var inputText: String
    @State private var selectedKind: ItemKind = .reminder
    @State private var isPinned: Bool = false
    @State private var alertMode: AlertDeliveryMode = .notifyNoAlarm
    @State private var manualStartDate: Date? = nil
    @State private var showDateTimePicker: Bool = false
    @State private var pickerDraftDate: Date = Date()

    init(store: MarkdownVaultStore, initialText: String = "") {
        self.store = store
        self.initialText = initialText
        _inputText = State(initialValue: initialText)
    }

    var body: some View {
        let draft = DiemleafPlainText.parseQuickAdd(inputText)
        let trimmed = inputText.trimmingCharacters(in: .whitespacesAndNewlines)
        let effectiveStart = manualStartDate ?? draft.startDate
        let effectiveHasSchedule = manualStartDate != nil || draft.hasExplicitSchedule
        let effectiveEnd: Date? = {
            guard let start = effectiveStart else { return nil }
            let mins = draft.durationMinutes ?? 60
            return start.addingTimeInterval(TimeInterval(mins * 60))
        }()

        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 10) {
                    Button {
                        dismiss()
                    } label: {
                        Text("Back").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle())

                    Button {
                        inputText = ""
                        manualStartDate = nil
                        showDateTimePicker = false
                    } label: {
                        Text("Clear").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle())
                    .disabled(trimmed.isEmpty && manualStartDate == nil)

                    Button {
                        let resolvedTitle = draft.title.isEmpty ? trimmed : draft.title
                        if effectiveHasSchedule, let start = effectiveStart {
                            store.saveItem(
                                ScheduleItem(
                                    kind: selectedKind,
                                    title: resolvedTitle,
                                    startDate: start,
                                    endDate: selectedKind == .event ? effectiveEnd : nil,
                                    isPinned: isPinned,
                                    alertMode: alertMode
                                )
                            )
                        } else {
                            store.saveUnscheduledNote(resolvedTitle)
                        }
                        dismiss()
                    } label: {
                        Text("Diemleaf").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle())
                    .disabled(trimmed.isEmpty)
                }

                TextField("Quick Add (e.g. Math study Thursday two thirty pm for forty five minutes)", text: $inputText, axis: .vertical)
                    .textFieldStyle(.plain)
                    .lineLimit(3...5)
                    .padding(12)
                    .overlay(
                        RoundedRectangle(cornerRadius: 10, style: .continuous)
                            .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                    )
                    .onChange(of: inputText) { _, newValue in
                        let clean = DiemleafPlainText.sanitize(newValue)
                        if clean != newValue { inputText = clean }
                    }

                HStack(spacing: 8) {
                    Button { selectedKind = .reminder } label: {
                        Text(selectedKind == .reminder ? "✓ Reminder" : "Reminder").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle(isSelected: selectedKind == .reminder))

                    Button { selectedKind = .event } label: {
                        Text(selectedKind == .event ? "✓ Calendar Event" : "Calendar Event").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle(isSelected: selectedKind == .event))

                    Button { isPinned.toggle() } label: {
                        Text(isPinned ? "✓ Pin" : "Pin")
                    }
                    .buttonStyle(DiemleafTapButtonStyle(isSelected: isPinned))
                }

                Button {
                    pickerDraftDate = effectiveStart ?? Date()
                    showDateTimePicker.toggle()
                } label: {
                    HStack {
                        if let start = effectiveStart {
                            let dur = draft.durationMinutes.map { " (\($0) min)" } ?? ""
                            let sourceLabel = manualStartDate != nil ? "Selected schedule" : "Detected schedule"
                            Text("\(sourceLabel): \(start.formatted(date: .abbreviated, time: .shortened))\(dur)")
                        } else {
                            Text("No date or time detected — click to pick date & time, or click Diemleaf to save to Unscheduled")
                        }
                        Spacer()
                        Image(systemName: showDateTimePicker ? "chevron.up" : "calendar")
                    }
                    .font(.caption)
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .buttonStyle(DiemleafTapButtonStyle(isSelected: showDateTimePicker))

                if showDateTimePicker {
                    VStack(alignment: .leading, spacing: 10) {
                        DatePicker(
                            "Date & Time",
                            selection: $pickerDraftDate,
                            displayedComponents: [.date, .hourAndMinute]
                        )
                        .datePickerStyle(.graphical)
                        .onChange(of: pickerDraftDate) { _, newDate in
                            manualStartDate = newDate
                        }
                        HStack(spacing: 8) {
                            Button {
                                manualStartDate = pickerDraftDate
                                showDateTimePicker = false
                            } label: {
                                Text("Apply Date & Time").frame(maxWidth: .infinity)
                            }
                            .buttonStyle(DiemleafTapButtonStyle())

                            if manualStartDate != nil {
                                Button {
                                    manualStartDate = nil
                                    showDateTimePicker = false
                                } label: {
                                    Text("Reset to Auto").frame(maxWidth: .infinity)
                                }
                                .buttonStyle(DiemleafTapButtonStyle())
                            }
                        }
                    }
                    .padding(12)
                    .overlay(
                        RoundedRectangle(cornerRadius: 10, style: .continuous)
                            .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                    )
                }

                Text("Alerts").font(.headline)
                VStack(spacing: 8) {
                    ForEach(AlertDeliveryMode.allCases) { mode in
                        let selected = alertMode == mode
                        Button { alertMode = mode } label: {
                            Text(selected ? "✓ \(mode.label)" : mode.label)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        .buttonStyle(DiemleafTapButtonStyle(isSelected: selected))
                    }
                }
            }
            .padding(20)
        }
        .background(DiemleafColors.surface(colorScheme))
        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
    }
}

private struct MacItemEditorSheet: View {
    @Bindable var store: MarkdownVaultStore
    let originalItem: ScheduleItem
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme

    @State private var title: String
    @State private var isPinned: Bool
    @State private var startDate: Date
    @State private var endDate: Date
    @State private var durationPlainEnglish: String = ""
    @State private var alertMode: AlertDeliveryMode
    @State private var tags: [String]
    @State private var tagInput: String = ""
    @State private var showConfirmDelete: Bool = false

    init(store: MarkdownVaultStore, item: ScheduleItem) {
        self.store = store
        self.originalItem = item
        _title = State(initialValue: item.title)
        _isPinned = State(initialValue: item.isPinned)
        let start = item.startDate ?? Date()
        _startDate = State(initialValue: start)
        _endDate = State(initialValue: item.endDate ?? start.addingTimeInterval(3600))
        _alertMode = State(initialValue: item.alertMode)
        _tags = State(initialValue: item.tags)
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Text(originalItem.kind == .event ? "Edit Calendar Event" : "Edit Reminder")
                        .font(.title2.bold())
                    Spacer()
                    Button("Close") { dismiss() }
                        .buttonStyle(DiemleafTapButtonStyle())
                }

                HStack(spacing: 10) {
                    if showConfirmDelete {
                        Button {
                            store.deleteItem(id: originalItem.id)
                            dismiss()
                        } label: {
                            Text("Confirm Deletion").frame(maxWidth: .infinity)
                        }
                        .buttonStyle(DiemleafTapButtonStyle(isDestructive: true))
                    } else {
                        Button { showConfirmDelete = true } label: {
                            Text("Delete").frame(maxWidth: .infinity)
                        }
                        .buttonStyle(DiemleafTapButtonStyle(isDestructive: true))
                    }

                    Button { isPinned.toggle() } label: {
                        HStack(spacing: 6) {
                            Image(systemName: isPinned ? "star.fill" : "star")
                                .foregroundStyle(isPinned ? DiemleafColors.starYellow : DiemleafColors.onSurface(colorScheme))
                            Text(isPinned ? "✓ Pinned" : "Pinned")
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle(isSelected: isPinned))

                    Button {
                        var updated = originalItem
                        updated.title = DiemleafPlainText.sanitize(title).trimmingCharacters(in: .whitespacesAndNewlines)
                        updated.isPinned = isPinned
                        updated.startDate = startDate
                        updated.endDate = originalItem.kind == .event ? max(startDate, endDate) : nil
                        updated.alertMode = alertMode
                        updated.tags = tags
                        store.saveItem(updated)
                        dismiss()
                    } label: {
                        Text("Save").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle())
                    .disabled(title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }

                TextField("Title", text: $title)
                    .textFieldStyle(.plain)
                    .padding(10)
                    .overlay(
                        RoundedRectangle(cornerRadius: 10, style: .continuous)
                            .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                    )

                DatePicker("Start", selection: $startDate)
                if originalItem.kind == .event {
                    TextField("Duration in plain English (e.g. one hour, forty five minutes)", text: $durationPlainEnglish)
                        .textFieldStyle(.plain)
                        .padding(10)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                        )
                        .onChange(of: durationPlainEnglish) { _, newValue in
                            if let mins = DiemleafPlainText.parseDurationMinutes(from: newValue) {
                                endDate = startDate.addingTimeInterval(TimeInterval(mins * 60))
                            }
                        }
                    DatePicker("End", selection: $endDate, in: startDate...)
                }

                Text("Alerts").font(.headline)
                ForEach(AlertDeliveryMode.allCases) { mode in
                    let selected = alertMode == mode
                    Button { alertMode = mode } label: {
                        Text(selected ? "✓ \(mode.label)" : mode.label)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    .buttonStyle(DiemleafTapButtonStyle(isSelected: selected))
                }

                Text("Tags").font(.headline)
                HStack(spacing: 8) {
                    TextField("Add tag", text: $tagInput)
                        .textFieldStyle(.plain)
                        .padding(10)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                        )
                    Button("Add") {
                        let clean = tagInput.trimmingCharacters(in: .whitespacesAndNewlines)
                            .replacingOccurrences(of: "#", with: "")
                            .lowercased()
                        if !clean.isEmpty && !tags.contains(clean) { tags.append(clean) }
                        tagInput = ""
                    }
                    .buttonStyle(DiemleafTapButtonStyle())
                }
                if !tags.isEmpty {
                    HStack(spacing: 8) {
                        ForEach(tags, id: \.self) { tag in
                            Button("✓ #\(tag)") { tags.removeAll { $0 == tag } }
                                .buttonStyle(DiemleafTapButtonStyle(isSelected: true))
                        }
                    }
                }
            }
            .padding(20)
        }
        .background(DiemleafColors.surface(colorScheme))
        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
    }
}

private struct MacChangeShortcutSheet: View {
    @Bindable var store: MarkdownVaultStore
    let action: DiemleafShortcutAction
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @State private var inputText: String

    init(store: MarkdownVaultStore, action: DiemleafShortcutAction) {
        self.store = store
        self.action = action
        _inputText = State(initialValue: store.shortcuts[action] ?? "")
    }

    var body: some View {
        let normalized = ShortcutKeyCodec.normalize(inputText)
        let isValid = inputText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || !normalized.isEmpty

        VStack(alignment: .leading, spacing: 12) {
            Text("Change Shortcut Key — \(action.displayName)").font(.headline)
            TextField("e.g. Cmd+K, Ctrl+1, F2 (blank = Not assigned)", text: $inputText)
                .textFieldStyle(.plain)
                .padding(10)
                .overlay(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                )
            HStack(spacing: 10) {
                Button("Cancel") { dismiss() }
                    .buttonStyle(DiemleafTapButtonStyle())
                if store.shortcuts[action] != nil {
                    Button("Clear") {
                        store.clearShortcut(action)
                        dismiss()
                    }
                    .buttonStyle(DiemleafTapButtonStyle())
                }
                Button("Save") {
                    store.setShortcut(action, raw: normalized)
                    dismiss()
                }
                .buttonStyle(DiemleafTapButtonStyle())
                .disabled(!isValid)
            }
        }
        .padding(20)
        .background(DiemleafColors.surface(colorScheme))
        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
    }
}
