package com.crispvanelabs.diemleaf.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.RecurrenceExpander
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
    val isCompleted: Boolean,
    val isPinned: Boolean,
)

data class CalendarUiState(
    val displayedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val availableTags: List<String> = emptyList(),
    val selectedTag: String? = null,
    val datesWithItems: Set<LocalDate> = emptySet(),
    val selectedDayEntries: List<CalendarDayEntryUi> = emptyList(),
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

    private val monthItemsFlow = combine(
        displayedMonth,
        systemClockMonitor.clockState,
    ) { month, clock -> month to clock.zoneId }
        .flatMapLatest { (month, zoneId) ->
            val start = ZonedDateTime.of(month.atDay(1), LocalTime.MIN, zoneId).toInstant()
            val end = ZonedDateTime.of(month.atEndOfMonth(), LocalTime.MAX, zoneId).toInstant()
            scheduleItemDao.observeItemsForWindow(start.toEpochMilli(), end.toEpochMilli())
        }

    val uiState: StateFlow<CalendarUiState> = combine(
        displayedMonth,
        selectedDate,
        selectedTag,
        systemClockMonitor.clockState,
        combine(scheduleItemDao.observeAllTagNames(), monthItemsFlow) { tags, items -> tags to items },
    ) { month, selected, activeTag, clock, (knownTags, items) ->
        val zoneId = clock.zoneId
        val monthStart = ZonedDateTime.of(month.atDay(1), LocalTime.MIN, zoneId).toInstant()
        val monthEnd = ZonedDateTime.of(month.atEndOfMonth(), LocalTime.MAX, zoneId).toInstant()
        val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

        val activeDates = mutableSetOf<LocalDate>()
        val selectedDayList = mutableListOf<Pair<Instant, CalendarDayEntryUi>>()

        items.forEach { details ->
            val domain = details.toDomain()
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
                activeDates.add(occDate)
                if (occDate == selected) {
                    val end = occ.endInstant
                    val timeLabel = when {
                        occ.isAllDay -> "All day"
                        end != null -> {
                            val s = occ.startInstant.atZone(zoneId).toLocalTime().format(timeFmt)
                            val e = end.atZone(zoneId).toLocalTime().format(timeFmt)
                            "$s – $e"
                        }
                        else -> occ.startInstant.atZone(zoneId).toLocalTime().format(timeFmt)
                    }
                    selectedDayList.add(
                        occ.startInstant to CalendarDayEntryUi(
                            itemId = occ.itemId,
                            title = occ.title,
                            kind = occ.kind,
                            timeLabel = timeLabel,
                            isCompleted = occ.isCompleted,
                            isPinned = domain.isFlagged,
                        )
                    )
                }
            }
        }

        CalendarUiState(
            displayedMonth = month,
            selectedDate = selected,
            today = clock.today,
            availableTags = knownTags,
            selectedTag = activeTag,
            datesWithItems = activeDates,
            selectedDayEntries = selectedDayList.sortedBy { it.first }.map { it.second },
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
        val todayYm = YearMonth.from(systemClockMonitor.refreshNow().today)
        val parsedYm = MonthYearJumpParser.parseMonthJump(
            rawInput = rawInput,
            currentDisplayed = displayedMonth.value,
            todayMonth = todayYm,
        ) ?: return false
        val clampedDay = selectedDate.value.dayOfMonth.coerceAtMost(parsedYm.lengthOfMonth())
        displayedMonth.value = parsedYm
        selectedDate.value = parsedYm.atDay(clampedDay)
        return true
    }

    fun onJumpToYearInput(rawInput: String): Boolean {
        val todayYear = systemClockMonitor.refreshNow().today.year
        val parsedYear = MonthYearJumpParser.parseYearJump(
            rawInput = rawInput,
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

    fun onSelectTag(tag: String?) {
        selectedTag.value = if (tag == null || selectedTag.value == tag) null else tag
    }

    fun onJumpToday() {
        val today = systemClockMonitor.refreshNow().today
        displayedMonth.value = YearMonth.from(today)
        selectedDate.value = today
    }

    fun onMarkCompleted(itemId: String) {
        viewModelScope.launch {
            scheduleItemDao.markCompleted(itemId, Instant.now().toEpochMilli())
            vaultSyncEngine.pushItemToMarkdownAsync(itemId)
            immediateAlarmCoordinator.rescheduleAllNow()
        }
    }
}
