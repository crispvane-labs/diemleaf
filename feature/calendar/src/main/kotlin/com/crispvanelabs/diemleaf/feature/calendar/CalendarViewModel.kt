package com.crispvanelabs.diemleaf.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.RecurrenceExpander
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
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

data class CalendarDayEntryUi(
    val itemId: String,
    val title: String,
    val kind: ItemKind,
    val timeLabel: String,
    val tags: List<String>,
    val isCompleted: Boolean,
)

data class CalendarUiState(
    val displayedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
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
) : ViewModel() {

    private val zoneId: ZoneId = ZoneId.systemDefault()
    private val displayedMonth = MutableStateFlow(YearMonth.now(zoneId))
    private val selectedDate = MutableStateFlow(LocalDate.now(zoneId))
    private val selectedTag = MutableStateFlow<String?>(null)

    private val monthItemsFlow = displayedMonth.flatMapLatest { month ->
        val start = ZonedDateTime.of(month.atDay(1), LocalTime.MIN, zoneId).toInstant()
        val end = ZonedDateTime.of(month.atEndOfMonth(), LocalTime.MAX, zoneId).toInstant()
        scheduleItemDao.observeItemsForWindow(start.toEpochMilli(), end.toEpochMilli())
    }

    val uiState: StateFlow<CalendarUiState> = combine(
        displayedMonth,
        selectedDate,
        selectedTag,
        scheduleItemDao.observeAllTagNames(),
        monthItemsFlow,
    ) { month, selected, activeTag, knownTags, items ->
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
                            tags = domain.tags,
                            isCompleted = occ.isCompleted,
                        )
                    )
                }
            }
        }

        CalendarUiState(
            displayedMonth = month,
            selectedDate = selected,
            availableTags = knownTags,
            selectedTag = activeTag,
            datesWithItems = activeDates,
            selectedDayEntries = selectedDayList.sortedBy { it.first }.map { it.second },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CalendarUiState(
            displayedMonth = YearMonth.now(zoneId),
            selectedDate = LocalDate.now(zoneId),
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

    fun onSelectDate(date: LocalDate) {
        selectedDate.value = date
        val targetMonth = YearMonth.from(date)
        if (targetMonth != displayedMonth.value) {
            displayedMonth.value = targetMonth
        }
    }

    fun onSelectTag(tag: String?) {
        selectedTag.value = if (selectedTag.value == tag) null else tag
    }

    fun onJumpToday() {
        val today = LocalDate.now(zoneId)
        displayedMonth.value = YearMonth.from(today)
        selectedDate.value = today
    }

    fun onMarkCompleted(itemId: String) {
        viewModelScope.launch {
            scheduleItemDao.markCompleted(itemId, Instant.now().toEpochMilli())
            vaultSyncEngine.pushItemToMarkdownAsync(itemId)
        }
    }
}
