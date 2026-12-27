package com.crispvanelabs.diemleaf.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.RecurrenceExpander
import com.crispvanelabs.diemleaf.core.model.TabFilterScope
import com.crispvanelabs.diemleaf.core.model.search.DiemleafMasterSearchEngine
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSearchDocument
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSortOption
import com.crispvanelabs.diemleaf.core.model.util.PlainTextSanitizer
import com.crispvanelabs.diemleaf.core.nlp.MonthYearJumpParser
import com.crispvanelabs.diemleaf.core.scheduling.ImmediateAlarmCoordinator
import com.crispvanelabs.diemleaf.core.scheduling.SystemClockMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

data class CalendarDayEntryUi(
    val itemId: String,
    val title: String,
    val kind: ItemKind,
    val timeLabel: String,
    val sortEpochMs: Long,
    val occurrenceEpochMs: Long? = null,
    val isCompleted: Boolean,
    val isPinned: Boolean,
)

data class CalendarUiState(
    val displayedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val isCalendarListView: Boolean = false,
    val availableTags: List<String> = emptyList(),
    val selectedTag: String? = null,
    val searchQuery: String = "",
    val sortOption: DiemleafSortOption = DiemleafSortOption.OLDEST_TO_NEWEST,
    val datesWithItems: Set<LocalDate> = emptySet(),
    val selectedDayEntries: List<CalendarDayEntryUi> = emptyList(),
    val globalSearchMatches: List<CalendarDayEntryUi> = emptyList(),
)

private data class CalendarFilterControls(
    val selectedTag: String?,
    val searchQuery: String,
    val sortOption: DiemleafSortOption,
    val isCalendarListView: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val scheduleItemDao: ScheduleItemDao,
    private val vaultSyncEngine: MarkdownVaultSyncEngine,
    private val systemClockMonitor: SystemClockMonitor,
    private val immediateAlarmCoordinator: ImmediateAlarmCoordinator,
) : ViewModel() {

    private val initialClock = systemClockMonitor.clockState.value
    private val displayedMonth = MutableStateFlow(YearMonth.from(initialClock.today))
    private val selectedDate = MutableStateFlow(initialClock.today)
    private val selectedTag = MutableStateFlow<String?>(null)
    private val searchQuery = MutableStateFlow("")
    private val sortOption = MutableStateFlow(DiemleafSortOption.OLDEST_TO_NEWEST)
    private val isCalendarListView = MutableStateFlow(false)

    private val monthItemsFlow = combine(
        displayedMonth,
        systemClockMonitor.clockState,
    ) { month, clock -> month to clock.zoneId }
        .flatMapLatest { (month, zoneId) ->
            val start = ZonedDateTime.of(month.atDay(1), LocalTime.MIN, zoneId).toInstant()
            val end = ZonedDateTime.of(month.atEndOfMonth(), LocalTime.MAX, zoneId).toInstant()
            scheduleItemDao.observeItemsForWindow(start.toEpochMilli(), end.toEpochMilli())
        }

    private val filterControlsFlow = combine(
        selectedTag,
        searchQuery,
        sortOption,
        isCalendarListView,
    ) { tag, query, sort, listView ->
        CalendarFilterControls(
            selectedTag = tag,
            searchQuery = query,
            sortOption = sort,
            isCalendarListView = listView,
        )
    }

    private val dataBundleFlow = combine(
        scheduleItemDao.observeAllTagNames(),
        monthItemsFlow,
        scheduleItemDao.observeAllScheduledItems(),
    ) { tags, monthItems, allScheduled -> Triple(tags, monthItems, allScheduled) }

    val uiState: StateFlow<CalendarUiState> = combine(
        displayedMonth,
        selectedDate,
        filterControlsFlow,
        systemClockMonitor.clockState,
        dataBundleFlow,
    ) { month, selected, controls, clock, (knownTags, items, allScheduled) ->
        val activeTag = controls.selectedTag
        val activeQuery = controls.searchQuery
        val activeSort = controls.sortOption
        val calendarListActive = controls.isCalendarListView
        val zoneId = clock.zoneId
        val monthStart = ZonedDateTime.of(month.atDay(1), LocalTime.MIN, zoneId).toInstant()
        val monthEnd = ZonedDateTime.of(month.atEndOfMonth(), LocalTime.MAX, zoneId).toInstant()
        val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        val dateTimeFmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        val dateFmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        val parsedQuery = DiemleafMasterSearchEngine.parse(activeQuery)

        val activeDates = mutableSetOf<LocalDate>()
        val selectedDayList = mutableListOf<CalendarDayEntryUi>()

        items.forEach { details ->
            val domain = details.toDomain()
            if (!TabFilterScope.CALENDAR_ONLY.matches(domain.kind)) return@forEach
            if (activeTag != null && activeTag !in domain.tags) return@forEach

            val exceptions = details.exceptions.map { it.toDomain() }
            val occurrences = RecurrenceExpander.expand(
                item = domain,
                windowStart = monthStart,
                windowEnd = monthEnd,
                exceptions = exceptions,
            )
            occurrences.forEach { occ ->
                val occDate = occ.startInstant.atZone(zoneId).toLocalDate()
                val doc = DiemleafSearchDocument.fromScheduleItem(
                    item = domain.copy(title = occ.title),
                    displayZone = zoneId,
                    overrideDate = occDate,
                    overrideIsCompleted = occ.isCompleted,
                )
                if (!parsedQuery.matches(doc)) return@forEach

                activeDates.add(occDate)
                if (occDate == selected) {
                    val end = occ.endInstant
                    val timeLabel = when {
                        occ.isAllDay -> "All day"
                        end != null -> {
                            val s = occ.startInstant.atZone(zoneId).toLocalTime().format(timeFmt)
                            val e = end.atZone(zoneId).toLocalTime().format(timeFmt)
                            "$s - $e"
                        }
                        else -> occ.startInstant.atZone(zoneId).toLocalTime().format(timeFmt)
                    }
                    selectedDayList.add(
                        CalendarDayEntryUi(
                            itemId = occ.itemId,
                            title = PlainTextSanitizer.sanitize(occ.title),
                            kind = occ.kind,
                            timeLabel = timeLabel,
                            sortEpochMs = occ.startInstant.toEpochMilli(),
                            occurrenceEpochMs = occ.originalStartInstant.toEpochMilli(),
                            isCompleted = occ.isCompleted,
                            isPinned = domain.isFlagged,
                        )
                    )
                }
            }
        }

        val listWindowStart = clock.today.minusYears(1).atStartOfDay(zoneId).toInstant()
        val listWindowEnd = clock.today.plusYears(2).atTime(LocalTime.MAX).atZone(zoneId).toInstant()
        val globalMatches = allScheduled.flatMap { details ->
            val domain = details.toDomain()
            if (!TabFilterScope.CALENDAR_ONLY.matches(domain.kind)) return@flatMap emptyList()
            if (activeTag != null && activeTag !in domain.tags) return@flatMap emptyList()
            val exceptions = details.exceptions.map { it.toDomain() }
            val occurrences = if (domain.rrule.isNullOrBlank()) {
                val start = domain.startInstant
                val label = when {
                    start == null -> "Scheduled"
                    domain.isAllDay -> "${start.atZone(zoneId).toLocalDate().format(dateFmt)} • All day"
                    else -> start.atZone(zoneId).format(dateTimeFmt)
                }
                val doc = DiemleafSearchDocument.fromScheduleItem(domain, displayZone = zoneId)
                if (!parsedQuery.matches(doc)) return@flatMap emptyList()
                listOf(
                    CalendarDayEntryUi(
                        itemId = domain.id,
                        title = PlainTextSanitizer.sanitize(domain.title),
                        kind = domain.kind,
                        timeLabel = label,
                        sortEpochMs = start?.toEpochMilli()
                            ?: DiemleafSortOption.UNDATED_SORT_EPOCH_MS,
                        occurrenceEpochMs = null,
                        isCompleted = domain.status == com.crispvanelabs.diemleaf.core.model.ItemStatus.COMPLETED,
                        isPinned = domain.isFlagged,
                    ),
                )
            } else {
                RecurrenceExpander.expand(
                    item = domain,
                    windowStart = listWindowStart,
                    windowEnd = listWindowEnd,
                    exceptions = exceptions,
                ).mapNotNull { occ ->
                    val occDate = occ.startInstant.atZone(zoneId).toLocalDate()
                    val doc = DiemleafSearchDocument.fromScheduleItem(
                        item = domain.copy(title = occ.title),
                        displayZone = zoneId,
                        overrideDate = occDate,
                        overrideIsCompleted = occ.isCompleted,
                    )
                    if (!parsedQuery.matches(doc)) return@mapNotNull null
                    val label = if (occ.isAllDay) {
                        "${occDate.format(dateFmt)} • All day"
                    } else {
                        occ.startInstant.atZone(zoneId).format(dateTimeFmt)
                    }
                    CalendarDayEntryUi(
                        itemId = occ.itemId,
                        title = PlainTextSanitizer.sanitize(occ.title),
                        kind = occ.kind,
                        timeLabel = label,
                        sortEpochMs = occ.startInstant.toEpochMilli(),
                        occurrenceEpochMs = occ.originalStartInstant.toEpochMilli(),
                        isCompleted = occ.isCompleted,
                        isPinned = domain.isFlagged,
                    )
                }
            }
            occurrences
        }.let { list -> activeSort.sortList(list, { it.title }, { it.sortEpochMs }) }

        CalendarUiState(
            displayedMonth = month,
            selectedDate = selected,
            today = clock.today,
            isCalendarListView = calendarListActive,
            availableTags = knownTags,
            selectedTag = activeTag,
            searchQuery = activeQuery,
            sortOption = activeSort,
            datesWithItems = activeDates,
            selectedDayEntries = activeSort.sortList(selectedDayList, { it.title }, { it.sortEpochMs }),
            globalSearchMatches = globalMatches,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CalendarUiState(
            displayedMonth = YearMonth.from(initialClock.today),
            selectedDate = initialClock.today,
            today = initialClock.today,
        ),
    )

    fun onPreviousMonth() {
        val next = displayedMonth.value.minusMonths(1)
        displayedMonth.value = next
        selectedDate.value = next.atDay(1)
    }

    fun onNextMonth() {
        val next = displayedMonth.value.plusMonths(1)
        displayedMonth.value = next
        selectedDate.value = next.atDay(1)
    }

    fun onJumpToMonthInput(rawInput: String): Boolean {
        val clean = PlainTextSanitizer.sanitize(rawInput)
        val todayYm = YearMonth.from(systemClockMonitor.refreshNow().today)
        val parsedYm = MonthYearJumpParser.parseMonthJump(
            rawInput = clean,
            currentDisplayed = displayedMonth.value,
            todayMonth = todayYm,
        ) ?: return false
        val clampedDay = selectedDate.value.dayOfMonth.coerceAtMost(parsedYm.lengthOfMonth())
        displayedMonth.value = parsedYm
        selectedDate.value = parsedYm.atDay(clampedDay)
        return true
    }

    fun onJumpToYearInput(rawInput: String): Boolean {
        val clean = PlainTextSanitizer.sanitize(rawInput)
        val todayYear = systemClockMonitor.refreshNow().today.year
        val parsedYear = MonthYearJumpParser.parseYearJump(
            rawInput = clean,
            currentDisplayedYear = displayedMonth.value.year,
            todayYear = todayYear,
        ) ?: return false
        val targetYm = YearMonth.of(parsedYear, displayedMonth.value.month)
        val clampedDay = selectedDate.value.dayOfMonth.coerceAtMost(targetYm.lengthOfMonth())
        displayedMonth.value = targetYm
        selectedDate.value = targetYm.atDay(clampedDay)
        return true
    }

    fun onSelectDate(date: LocalDate) {
        selectedDate.value = date
        val targetMonth = YearMonth.from(date)
        if (targetMonth != displayedMonth.value) {
            displayedMonth.value = targetMonth
        }
    }

    fun setTagFilter(tag: String?) {
        selectedTag.value = tag
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = PlainTextSanitizer.sanitize(query)
    }

    fun setSortOption(option: DiemleafSortOption) {
        sortOption.value = option
    }

    fun onToggleCalendarListView() {
        isCalendarListView.value = !isCalendarListView.value
    }

    fun setCalendarListView(enabled: Boolean) {
        isCalendarListView.value = enabled
    }

    fun onJumpToday() {
        val today = systemClockMonitor.refreshNow().today
        isCalendarListView.value = false
        displayedMonth.value = YearMonth.from(today)
        selectedDate.value = today
    }

    fun onMarkCompleted(itemId: String, occurrenceEpochMs: Long? = null) {
        onToggleCompleted(itemId = itemId, completed = true, occurrenceEpochMs = occurrenceEpochMs)
    }

    fun onToggleCompleted(itemId: String, completed: Boolean, occurrenceEpochMs: Long? = null) {
        viewModelScope.launch {
            scheduleItemDao.setItemOrOccurrenceCompleted(
                id = itemId,
                completed = completed,
                atMs = Instant.now().toEpochMilli(),
                occurrenceEpochMs = occurrenceEpochMs,
            )
            vaultSyncEngine.pushItemToMarkdownAsync(itemId)
            immediateAlarmCoordinator.rescheduleAllNow()
        }
    }
}
