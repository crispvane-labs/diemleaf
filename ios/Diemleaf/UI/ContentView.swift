import SwiftUI

private enum ActiveToolbarItem: Equatable {
    case none
    case filter
    case search
    case sort
    case settings
}

struct ContentView: View {
    @Bindable var store: MarkdownVaultStore
    @Environment(\.colorScheme) private var colorScheme

    @State private var activeTab: PrimaryTab = .calendar
    @State private var activeToolbar: ActiveToolbarItem = .none
    @State private var selectedDate: Date = Calendar.current.startOfDay(for: Date())
    @State private var displayedMonth: Date = Calendar.current.startOfDay(for: Date())
    @State private var showQuickAdd: Bool = false
    @State private var editingItem: ScheduleItem? = nil
    @State private var searchQuery: String = ""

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
            QuickAddSheet(store: store)
        }
        .sheet(item: $editingItem) { item in
            ItemEditorSheet(store: store, item: item)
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
            .padding(.bottom, activeToolbar == .search ? 4 : 8)

            if activeToolbar == .search {
                HStack(spacing: 8) {
                    TextField("Search plain text...", text: $searchQuery)
                        .textInputAutocapitalization(.sentences)
                        .autocorrectionDisabled(false)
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
            activeToolbar = isSelected ? .none : item
        } label: {
            Text(isSelected ? "✓ \(title)" : title)
                .font(.subheadline)
                .lineLimit(1)
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(DiemleafTapButtonStyle(isSelected: isSelected))
    }

    @ViewBuilder
    private var mainContent: some View {
        if activeToolbar == .settings {
            settingsQuickPane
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

    private var calendarTabView: some View {
        let cal = Calendar.current
        let monthTitle = displayedMonth.formatted(.dateTime.month(.wide))
        let yearTitle = displayedMonth.formatted(.dateTime.year())
        let dayEvents = filteredItems(kind: .event).filter { item in
            guard let start = item.startDate else { return false }
            let dates = item.repeatRule.occurrences(startingAt: start, calendar: cal)
            return dates.contains { cal.isDate($0, inSameDayAs: selectedDate) }
        }

        return ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                if activeToolbar != .search {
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

                        Button(monthTitle) {}
                            .buttonStyle(DiemleafTapButtonStyle())
                        Button(yearTitle) {}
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

                Text(selectedDate.formatted(.dateTime.weekday(.wide).day().month(.wide)))
                    .font(.headline)

                if dayEvents.isEmpty {
                    Text("No events scheduled for this day.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .padding(.vertical, 8)
                } else {
                    ForEach(dayEvents) { item in
                        itemRow(item)
                    }
                }
            }
            .padding(16)
        }
    }

    private func monthGridView(for month: Date) -> some View {
        let cal = Calendar.current
        let range = cal.range(of: .day, in: .month, for: month) ?? 1..<31
        let firstOfMonth = cal.date(from: cal.dateComponents([.year, .month], from: month)) ?? month
        let weekdayOfFirst = cal.component(.weekday, from: firstOfMonth)
        let leadingBlanks = (weekdayOfFirst + 5) % 7 // Monday-first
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
                    Color.clear.frame(height: 40)
                }
                ForEach(Array(range), id: \.self) { day in
                    if let cellDate = cal.date(byAdding: .day, value: day - 1, to: firstOfMonth) {
                        let isSelected = cal.isDate(cellDate, inSameDayAs: selectedDate)
                        Button {
                            selectedDate = cellDate
                        } label: {
                            Text("\(day)")
                                .font(.subheadline)
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(DiemleafTapButtonStyle(isSelected: isSelected, cornerRadius: 8))
                    }
                }
            }
        }
    }

    private var remindersTabView: some View {
        let reminders = filteredItems(kind: .reminder)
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

                if !store.unscheduledNotes.isEmpty {
                    Text("Unscheduled (\(store.unscheduledNotes.count))")
                        .font(.headline)
                        .padding(.top, 12)
                    ForEach(store.unscheduledNotes) { note in
                        Text(note.text)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(12)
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

    private var integratedTabView: some View {
        let allScheduled = filteredItems(kind: nil)
        return ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                Text("All scheduled calendar events and reminders")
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

    private var settingsQuickPane: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                Text("Settings")
                    .font(.title2.bold())

                Text("Light or Dark Mode")
                    .font(.headline)

                HStack(spacing: 8) {
                    ForEach(ThemeMode.allCases) { mode in
                        let isSelected = store.themeMode == mode
                        Button {
                            store.setThemeMode(mode)
                        } label: {
                            Text(isSelected ? "✓ \(mode.label)" : mode.label)
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(DiemleafTapButtonStyle(isSelected: isSelected))
                    }
                }

                VStack(alignment: .leading, spacing: 6) {
                    Text("Single-Instance Markdown Vault")
                        .font(.headline)
                    Text("Folders: Calendar_Diemleaf, Reminders_Diemleaf, Unscheduled_Diemleaf, Settings_Diemleaf (100% offline, zero-PII).")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                .padding(14)
                .frame(maxWidth: .infinity, alignment: .leading)
                .overlay(
                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                        .stroke(DiemleafColors.outline(colorScheme), lineWidth: 1)
                )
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

    private func filteredItems(kind: ItemKind?) -> [ScheduleItem] {
        let base = kind == nil ? store.items : store.items.filter { $0.kind == kind }
        let q = searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !q.isEmpty else { return base }
        return base.filter { $0.title.lowercased().contains(q) }
    }
}

struct QuickAddSheet: View {
    @Bindable var store: MarkdownVaultStore
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme

    @State private var inputText: String = ""
    @State private var selectedKind: ItemKind = .reminder
    @State private var isPinned: Bool = false
    @State private var alertMode: AlertDeliveryMode = .notifyNoAlarm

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
                    Text("Save to Diemleaf")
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
