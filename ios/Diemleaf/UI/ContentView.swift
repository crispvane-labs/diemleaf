import SwiftUI

private enum ActiveToolbarItem: Equatable {
    case none
    case filter
    case search
    case sort
    case settings
}

private enum FilterSubView: Equatable {
    case none
    case today
    case pinned
    case tags
    case unscheduled
}

struct ContentView: View {
    @Bindable var store: MarkdownVaultStore
    @Environment(\.colorScheme) private var colorScheme

    @State private var activeTab: PrimaryTab = .calendar
    @State private var activeToolbar: ActiveToolbarItem = .none
    @State private var activeFilterView: FilterSubView = .none
    @State private var sortOption: DiemleafSortOption = .newestToOldest
    @State private var pinnedSortOption: DiemleafSortOption = .newestToOldest
    @State private var tagsSortOption: DiemleafSortOption = .aToZ

    @State private var calendarTagFilter: String? = nil
    @State private var remindersTagFilter: String? = nil
    @State private var integratedTagFilter: String? = nil
    @State private var tagSearchQuery: String = ""

    @State private var selectedDate: Date = Calendar.current.startOfDay(for: Date())
    @State private var displayedMonth: Date = Calendar.current.startOfDay(for: Date())
    @State private var isCalendarListView: Bool = false
    @State private var showQuickAdd: Bool = false
    @State private var quickAddPrefill: String = ""
    @State private var editingItem: ScheduleItem? = nil
    @State private var searchQuery: String = ""

    @State private var showMonthTimeTravel: Bool = false
    @State private var showYearTimeTravel: Bool = false
    @State private var timeTravelInput: String = ""
    @State private var timeTravelError: String? = nil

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
        .background(DiemleafColors.surface(colorScheme).ignoresSafeArea())
        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
        .sheet(isPresented: $showQuickAdd) {
            QuickAddSheet(store: store, initialText: quickAddPrefill)
        }
        .sheet(item: $editingItem) { item in
            ItemEditorSheet(store: store, item: item)
        }
        .sheet(isPresented: $showMonthTimeTravel) {
            timeTravelSheet(isYear: false)
        }
        .sheet(isPresented: $showYearTimeTravel) {
            timeTravelSheet(isYear: true)
        }
        .onOpenURL { url in
            guard let link = DiemleafDeepLink.parse(url) else { return }
            switch link {
            case .quickAdd:
                quickAddPrefill = ""
                showQuickAdd = true
            case .calendar:
                activeTab = .calendar
                activeFilterView = .none
                activeToolbar = .none
            case .reminders:
                activeTab = .reminders
                activeFilterView = .none
                activeToolbar = .none
            case .integrated:
                activeTab = .integrated
                activeFilterView = .none
                activeToolbar = .none
            case .unscheduled:
                activeToolbar = .filter
                activeFilterView = .unscheduled
            case .pinned:
                activeToolbar = .filter
                activeFilterView = .pinned
            }
        }
    }

    private var topToolbar: some View {
        VStack(spacing: 8) {
            HStack(spacing: 8) {
                toolbarButton("Filter", item: .filter)
                toolbarButton("Search", item: .search)
                toolbarButton("Sort", item: .sort)
                toolbarButton("Settings", item: .settings)
            }
            .padding(.horizontal, 12)
            .padding(.top, 8)
            .padding(.bottom, (activeToolbar == .none || activeToolbar == .settings) ? 8 : 4)

            if activeToolbar == .filter {
                HStack(spacing: 6) {
                    filterChip("Today", target: .today)
                    filterChip("Pinned", target: .pinned)
                    filterChip("Tags", target: .tags)
                    filterChip("Unscheduled", target: .unscheduled)
                }
                .padding(.horizontal, 12)
                .padding(.bottom, 8)
            } else if activeToolbar == .sort {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach(DiemleafSortOption.allCases) { opt in
                            let selected = sortOption == opt
                            Button {
                                sortOption = opt
                            } label: {
                                Text(selected ? "✓ \(opt.label)" : opt.label)
                                    .font(.caption)
                            }
                            .buttonStyle(DiemleafTapButtonStyle(isSelected: selected))
                        }
                    }
                    .padding(.horizontal, 12)
                }
                .padding(.bottom, 8)
            } else if activeToolbar == .search {
                HStack(spacing: 8) {
                    TextField("Search plain text...", text: $searchQuery)
                        .textInputAutocapitalization(.sentences)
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
                .padding(.horizontal, 12)
                .padding(.bottom, 8)
            }
        }
    }

    private func toolbarButton(_ title: String, item: ActiveToolbarItem) -> some View {
        let isSelected = activeToolbar == item
        return Button {
            if isSelected {
                activeToolbar = .none
                if item == .filter || item == .settings {
                    activeFilterView = .none
                }
            } else {
                activeToolbar = item
                if item != .filter {
                    activeFilterView = .none
                }
            }
        } label: {
            Text(isSelected ? "✓ \(title)" : title)
                .font(.subheadline)
                .lineLimit(1)
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(DiemleafTapButtonStyle(isSelected: isSelected))
    }

    private func filterChip(_ title: String, target: FilterSubView) -> some View {
        let selected = activeFilterView == target
        return Button {
            if target == .today && activeTab == .calendar {
                let today = Calendar.current.startOfDay(for: Date())
                selectedDate = today
                displayedMonth = today
                activeFilterView = selected ? .none : .today
            } else {
                activeFilterView = selected ? .none : target
            }
        } label: {
            Text(selected ? "✓ \(title)" : title)
                .font(.caption)
                .lineLimit(1)
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(DiemleafTapButtonStyle(isSelected: selected))
    }

    @ViewBuilder
    private var mainContent: some View {
        if activeToolbar == .settings {
            SettingsPaneView(store: store)
        } else if activeFilterView == .pinned {
            pinnedSectionView
        } else if activeFilterView == .tags {
            tagsFullScreenPane
        } else if activeFilterView == .unscheduled {
            unscheduledPaneView
        } else if activeFilterView == .today && activeTab != .calendar {
            todayFilteredView
        } else {
            switch activeTab {
            case .calendar:
                calendarTabView
            case .reminders:
                remindersTabView
            case .integrated:
                integratedTabView
            }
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
                            }
                        }
                    } label: {
                        Text("Sort: \(pinnedSortOption.label)")
                            .font(.caption)
                    }
                    .buttonStyle(DiemleafTapButtonStyle())
                }

                if sorted.isEmpty {
                    Text("No pinned items in \(activeTab.rawValue).")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .padding(.vertical, 12)
                } else {
                    ForEach(sorted) { item in
                        itemRow(item)
                    }
                }
            }
            .padding(16)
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
                    .textInputAutocapitalization(.never)
                    .padding(12)
                    .overlay(
                        RoundedRectangle(cornerRadius: 10, style: .continuous)
                            .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                    )
                    .onChange(of: tagSearchQuery) { _, newValue in
                        let clean = DiemleafPlainText.sanitize(newValue)
                        if clean != newValue { tagSearchQuery = clean }
                    }

                Menu {
                    ForEach(DiemleafSortOption.allCases) { opt in
                        Button(tagsSortOption == opt ? "✓ \(opt.label)" : opt.label) {
                            tagsSortOption = opt
                        }
                    }
                } label: {
                    Text("Sort: \(tagsSortOption.label)")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(DiemleafTapButtonStyle())

                Button {
                    activeFilterView = .none
                } label: {
                    Text("Back")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(DiemleafTapButtonStyle())

                Button {
                    setActiveTagFilter(nil)
                } label: {
                    HStack {
                        Text(activeTagFilter == nil ? "✓ All tags (no tag filter)" : "All tags (no tag filter)")
                        Spacer()
                        Text("\(summaries.count) total")
                            .font(.caption)
                    }
                }
                .buttonStyle(DiemleafTapButtonStyle(isSelected: activeTagFilter == nil))

                if sorted.isEmpty {
                    Text("No tags in \(activeTab.rawValue) yet.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .padding(.vertical, 8)
                } else {
                    ForEach(sorted) { summary in
                        let selected = activeTagFilter == summary.name
                        Button {
                            setActiveTagFilter(selected ? nil : summary.name)
                        } label: {
                            HStack {
                                Text(selected ? "✓ #\(summary.name)" : "#\(summary.name)")
                                Spacer()
                                Text("\(summary.count)")
                                    .font(.caption)
                            }
                        }
                        .buttonStyle(DiemleafTapButtonStyle(isSelected: selected))
                    }
                }
            }
            .padding(16)
        }
    }

    private var unscheduledPaneView: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                Text("Unscheduled (\(store.unscheduledNotes.count))")
                    .font(.headline)

                if store.unscheduledNotes.isEmpty {
                    Text("No unscheduled notes. Type plain text in Quick Add without a date or time to save here.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(store.unscheduledNotes) { note in
                        VStack(alignment: .leading, spacing: 8) {
                            Text(note.text)
                                .font(.body)
                            HStack(spacing: 8) {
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
                        }
                        .padding(12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .overlay(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                        )
                    }
                }
            }
            .padding(16)
        }
    }

    private var todayFilteredView: some View {
        let cal = Calendar.current
        let today = Date()
        let items = scopedItemsForActiveTab().filter { item in
            guard let start = item.startDate else { return false }
            return cal.isDate(start, inSameDayAs: today)
        }
        return ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                Text("Today (\(activeTab.rawValue))")
                    .font(.headline)
                if items.isEmpty {
                    Text("Nothing scheduled for today in \(activeTab.rawValue).")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(items) { item in
                        itemRow(item)
                    }
                }
            }
            .padding(16)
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
                    HStack(spacing: 8) {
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
                    }
                }

                if activeToolbar != .search && !isCalendarListView {
                    Text(selectedDate.formatted(.dateTime.weekday(.wide).day().month(.wide)))
                        .font(.headline)
                }

                if visibleEvents.isEmpty {
                    Text(activeToolbar == .search || isCalendarListView ? "No matching calendar events." : "No events scheduled for this day.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .padding(.vertical, 8)
                } else {
                    ForEach(visibleEvents) { item in
                        itemRow(item)
                    }
                }
            }
            .padding(16)
        }
    }

    private func timeTravelSheet(isYear: Bool) -> some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(isYear ? "Jump to Year" : "Jump to Month")
                .font(.title3.bold())
            TextField(isYear ? "e.g. 2027" : "e.g. March, Mar, or 3", text: $timeTravelInput)
                .textInputAutocapitalization(.sentences)
                .padding(12)
                .overlay(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                )
            if let err = timeTravelError {
                Text(err)
                    .font(.caption)
                    .foregroundStyle(DiemleafColors.deleteRed)
            }
            HStack(spacing: 10) {
                Button {
                    showMonthTimeTravel = false
                    showYearTimeTravel = false
                } label: {
                    Text("Cancel")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(DiemleafTapButtonStyle())

                Button {
                    let cal = Calendar.current
                    var comps = cal.dateComponents([.year, .month, .day], from: displayedMonth)
                    comps.day = 1
                    if isYear {
                        if let year = TimeTravelParser.parseYear(timeTravelInput) {
                            comps.year = year
                            if let target = cal.date(from: comps) {
                                displayedMonth = target
                                selectedDate = target
                            }
                            showYearTimeTravel = false
                        } else {
                            timeTravelError = "Enter a valid year between 1900 and 2300."
                        }
                    } else {
                        if let month = TimeTravelParser.parseMonth(timeTravelInput) {
                            comps.month = month
                            if let target = cal.date(from: comps) {
                                displayedMonth = target
                                selectedDate = target
                            }
                            showMonthTimeTravel = false
                        } else {
                            timeTravelError = "Enter a month name or number (e.g. March, Mar, or 3)."
                        }
                    }
                } label: {
                    Text("Time Travel")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(DiemleafTapButtonStyle())
            }
            Spacer()
        }
        .padding(20)
        .background(DiemleafColors.surface(colorScheme).ignoresSafeArea())
        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
    }

    private func monthGridView(for month: Date) -> some View {
        let cal = Calendar.current
        let range = cal.range(of: .day, in: .month, for: month) ?? 1..<31
        let firstOfMonth = cal.date(from: cal.dateComponents([.year, .month], from: month)) ?? month
        let weekdayOfFirst = cal.component(.weekday, from: firstOfMonth)
        let leadingBlanks = (weekdayOfFirst + 5) % 7
        let weekdays = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"]
        let columns = Array(repeating: GridItem(.flexible(), spacing: 6), count: 7)

        return VStack(spacing: 8) {
            LazyVGrid(columns: columns, spacing: 6) {
                ForEach(weekdays, id: \.self) { label in
                    Text(label)
                        .font(.caption.weight(.semibold))
                        .frame(maxWidth: .infinity)
                }
            }

            LazyVGrid(columns: columns, spacing: 6) {
                ForEach(0..<leadingBlanks, id: \.self) { _ in
                    Color.clear.frame(height: 44)
                }
                ForEach(Array(range), id: \.self) { day in
                    if let cellDate = cal.date(byAdding: .day, value: day - 1, to: firstOfMonth) {
                        let isSelected = cal.isDate(cellDate, inSameDayAs: selectedDate)
                        Button {
                            selectedDate = cellDate
                        } label: {
                            Text("\(day)")
                                .font(.subheadline)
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
                    Text("No reminders yet. Tap + to add one in plain English.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .padding(.vertical, 12)
                } else {
                    ForEach(reminders) { item in
                        itemRow(item)
                    }
                }
            }
            .padding(16)
        }
    }

    private var integratedTabView: some View {
        let allScheduled = scopedItemsForActiveTab()
        return ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                Text("All scheduled calendar events and reminders • \(sortOption.label)")
                    .font(.caption)
                    .foregroundStyle(.secondary)

                if allScheduled.isEmpty {
                    Text("No scheduled calendar events or reminders yet.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .padding(.vertical, 12)
                } else {
                    ForEach(allScheduled) { item in
                        itemRow(item)
                    }
                }
            }
            .padding(16)
        }
    }

    private func itemRow(_ item: ScheduleItem) -> some View {
        HStack(spacing: 12) {
            Button {
                store.toggleComplete(id: item.id)
            } label: {
                Image(systemName: item.kind == .reminder
                      ? (item.isCompleted ? "checkmark.square.fill" : "square")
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
                        .strikethrough(item.isCompleted)
                    if let start = item.startDate {
                        Text(start.formatted(date: .abbreviated, time: .shortened))
                            .font(.caption)
                            .foregroundStyle(.secondary)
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
        .padding(14)
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
        )
    }

    private var bottomDualBar: some View {
        VStack(spacing: 8) {
            Divider()
                .background(DiemleafColors.outline(colorScheme))

            // Centered ergonomic blue '+' Quick Add button (no divider below it)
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

            // Persistent active bottom tab bar (Calendar, Reminders, Integrated)
            HStack(spacing: 8) {
                ForEach(PrimaryTab.allCases) { tab in
                    let isSelected = activeTab == tab
                    Button {
                        activeTab = tab
                        activeFilterView = .none
                        if activeToolbar == .settings {
                            activeToolbar = .none
                        }
                    } label: {
                        VStack(spacing: 4) {
                            Image(systemName: tab.systemImage)
                                .font(.body)
                            Text(isSelected ? "✓ \(tab.rawValue)" : tab.rawValue)
                                .font(.caption)
                                .lineLimit(1)
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle(isSelected: isSelected, cornerRadius: 14))
                }
            }
            .padding(.horizontal, 10)
            .padding(.bottom, 8)
        }
        .background(DiemleafColors.surface(colorScheme))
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

struct QuickAddSheet: View {
    @Bindable var store: MarkdownVaultStore
    let initialText: String
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme

    @State private var inputText: String
    @State private var selectedKind: ItemKind = .reminder
    @State private var isPinned: Bool = false
    @State private var alertMode: AlertDeliveryMode = .notifyNoAlarm

    init(store: MarkdownVaultStore, initialText: String = "") {
        self.store = store
        self.initialText = initialText
        _inputText = State(initialValue: initialText)
    }

    var body: some View {
        let draft = DiemleafPlainText.parseQuickAdd(inputText)
        let trimmed = inputText.trimmingCharacters(in: .whitespacesAndNewlines)

        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Text("Quick Add")
                        .font(.title2.bold())
                    Spacer()
                    Button("Back") { dismiss() }
                        .buttonStyle(DiemleafTapButtonStyle())
                }

                TextField("Event or reminder (e.g. Math study Thursday two thirty pm for forty five minutes)", text: $inputText, axis: .vertical)
                    .lineLimit(3...5)
                    .textInputAutocapitalization(.sentences)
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
                    Button {
                        selectedKind = .reminder
                    } label: {
                        Text(selectedKind == .reminder ? "✓ Reminder" : "Reminder")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle(isSelected: selectedKind == .reminder))

                    Button {
                        selectedKind = .event
                    } label: {
                        Text(selectedKind == .event ? "✓ Calendar Event" : "Calendar Event")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(DiemleafTapButtonStyle(isSelected: selectedKind == .event))

                    Button {
                        isPinned.toggle()
                    } label: {
                        Text(isPinned ? "✓ Pin" : "Pin")
                    }
                    .buttonStyle(DiemleafTapButtonStyle(isSelected: isPinned))
                }

                if !trimmed.isEmpty {
                    if let start = draft.startDate {
                        let dur = draft.durationMinutes.map { " (\($0) min)" } ?? ""
                        Text("Detected schedule: \(start.formatted(date: .abbreviated, time: .shortened))\(dur)")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    } else {
                        Text("No date or time detected — tapping Save sends this note to Unscheduled_Diemleaf.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }

                Text("Alerts")
                    .font(.headline)

                VStack(spacing: 8) {
                    ForEach(AlertDeliveryMode.allCases) { mode in
                        let isSelected = alertMode == mode
                        Button {
                            alertMode = mode
                        } label: {
                            Text(isSelected ? "✓ \(mode.label)" : mode.label)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        .buttonStyle(DiemleafTapButtonStyle(isSelected: isSelected))
                    }
                }

                Button {
                    if draft.hasExplicitSchedule {
                        store.saveItem(
                            ScheduleItem(
                                kind: selectedKind,
                                title: draft.title,
                                startDate: draft.startDate,
                                endDate: draft.endDate,
                                isPinned: isPinned,
                                alertMode: alertMode
                            )
                        )
                    } else {
                        store.saveUnscheduledNote(draft.title)
                    }
                    dismiss()
                } label: {
                    Text("Save")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(DiemleafTapButtonStyle())
                .disabled(trimmed.isEmpty)
            }
            .padding(20)
        }
        .background(DiemleafColors.surface(colorScheme).ignoresSafeArea())
        .foregroundStyle(DiemleafColors.onSurface(colorScheme))
    }
}
