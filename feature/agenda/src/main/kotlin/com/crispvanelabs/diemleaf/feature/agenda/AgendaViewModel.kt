package com.crispvanelabs.diemleaf.feature.agenda

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.ItemStatus
import com.crispvanelabs.diemleaf.core.model.RecurrenceExpander
import com.crispvanelabs.diemleaf.core.model.TabFilterScope
import com.crispvanelabs.diemleaf.core.model.search.DiemleafMasterSearchEngine
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSearchDocument
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSortOption
import com.crispvanelabs.diemleaf.core.model.util.PlainTextSanitizer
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
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

enum class AgendaWindowMode {
    TODAY,
    TOMORROW,
    NEXT_7_DAYS,
    ALL,
}

data class AgendaEntryUi(
    val itemId: String,
    val title: String,
    val kind: ItemKind,
    val timeLabel: String,
    val sortEpochMs: Long,
    val occurrenceEpochMs: Long? = null,
    val isCompleted: Boolean,
    val isOverdue: Boolean,
    val isFloating: Boolean,
    val isPinned: Boolean,
)

data class AgendaUiState(
    val dateHeader: String = "",
    val scheduledEntries: List<AgendaEntryUi> = emptyList(),
    val floatingReminders: List<AgendaEntryUi> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AgendaViewModel @Inject constructor(
    private val scheduleItemDao: ScheduleItemDao,
    private val vaultSyncEngine: MarkdownVaultSyncEngine,
    private val systemClockMonitor: SystemClockMonitor,
    private val immediateAlarmCoordinator: ImmediateAlarmCoordinator,
) : ViewModel() {

    private val initialToday = systemClockMonitor.clockState.value.today
    private val searchQuery = MutableStateFlow("")
    private val sortOption = MutableStateFlow(DiemleafSortOption.OLDEST_TO_NEWEST)
    private val filterScope = MutableStateFlow(TabFilterScope.INTEGRATED_ALL)
    private val windowMode = MutableStateFlow(AgendaWindowMode.TODAY)

    val uiState: StateFlow<AgendaUiState> = combine(
        systemClockMonitor.clockState,
        windowMode,
    ) { clock, activeWindowMode -> clock to activeWindowMode }
        .flatMapLatest { (clock, activeWindowMode) ->
        val zoneId = clock.zoneId
        val windowStartDate = when (activeWindowMode) {
            AgendaWindowMode.TODAY, AgendaWindowMode.NEXT_7_DAYS, AgendaWindowMode.ALL -> clock.today
            AgendaWindowMode.TOMORROW -> clock.today.plusDays(1)
        }
        val windowEndDate = when (activeWindowMode) {
            AgendaWindowMode.TODAY, AgendaWindowMode.ALL -> clock.today
            AgendaWindowMode.TOMORROW -> clock.today.plusDays(1)
            AgendaWindowMode.NEXT_7_DAYS -> clock.today.plusDays(6)
        }
        val windowStart = ZonedDateTime.of(windowStartDate, LocalTime.MIN, zoneId).toInstant()
        val windowEnd = ZonedDateTime.of(windowEndDate, LocalTime.MAX, zoneId).toInstant()
        val shortDateFmt = DateTimeFormatter.ofPattern("EEE, d MMM")
        val dateTimeFmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        val dateFmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

        val scheduledSourceFlow = if (activeWindowMode == AgendaWindowMode.ALL) {
            scheduleItemDao.observeAllScheduledItems()
        } else {
            scheduleItemDao.observeItemsForWindow(windowStart.toEpochMilli(), windowEnd.toEpochMilli())
        }

        combine(
            scheduledSourceFlow,
            scheduleItemDao.observeFloatingInboxReminders(),
            searchQuery,
            sortOption,
            filterScope,
        ) { windowItems, floatingItems, activeQuery, activeSort, activeScope ->
            val now = Instant.now()
            val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            val parsedQuery = DiemleafMasterSearchEngine.parse(activeQuery)

            val scheduledRaw = if (activeWindowMode == AgendaWindowMode.ALL) {
                windowItems.mapIndexedNotNull { idx, details ->
                    val domain = details.toDomain()
                    if (!activeScope.matches(domain.kind)) return@mapIndexedNotNull null
                    val isRecurring = !domain.rrule.isNullOrBlank()
                    val exceptions = details.exceptions.map { it.toDomain() }
                    val nextOcc = if (isRecurring) {
                        RecurrenceExpander.nextUncompletedOccurrence(
                            item = domain,
                            referenceInstant = now,
                            exceptions = exceptions,
                        )
                    } else {
                        null
                    }
                    val rowCompleted = if (isRecurring) false else domain.status == ItemStatus.COMPLETED
                    val start = nextOcc?.startInstant ?: domain.startInstant
                    val end = nextOcc?.endInstant ?: domain.endInstant
                    val doc = DiemleafSearchDocument.fromScheduleItem(
                        item = domain.copy(title = nextOcc?.title ?: domain.title),
                        displayZone = zoneId,
                        overrideDate = start?.atZone(zoneId)?.toLocalDate(),
                        overrideIsCompleted = rowCompleted,
                    )
                    if (!parsedQuery.matches(doc)) return@mapIndexedNotNull null

                    val timeLabel = when {
                        start == null -> "Scheduled"
                        domain.isAllDay -> "${start.atZone(zoneId).toLocalDate().format(dateFmt)} • All day"
                        end != null -> {
                            val startStr = start.atZone(zoneId).format(dateTimeFmt)
                            val endStr = end.atZone(zoneId).toLocalTime().format(timeFmt)
                            "$startStr - $endStr"
                        }
                        else -> start.atZone(zoneId).format(dateTimeFmt)
                    }
                    val isOverdue = !rowCompleted &&
                        domain.kind != ItemKind.EVENT &&
                        !domain.isAllDay &&
                        start != null &&
                        start.isBefore(now)

                    AgendaEntryUi(
                        itemId = domain.id,
                        title = PlainTextSanitizer.sanitize(nextOcc?.title ?: domain.title),
                        kind = domain.kind,
                        timeLabel = timeLabel,
                        sortEpochMs = start?.toEpochMilli() ?: (4_102_444_800_000L + idx),
                        occurrenceEpochMs = nextOcc?.originalStartInstant?.toEpochMilli(),
                        isCompleted = rowCompleted,
                        isOverdue = isOverdue,
                        isFloating = false,
                        isPinned = domain.isFlagged,
                    )
                }
            } else {
                windowItems.flatMap { details ->
                    val domain = details.toDomain()
                    if (!activeScope.matches(domain.kind)) return@flatMap emptyList()
                    val exceptions = details.exceptions.map { it.toDomain() }
                    RecurrenceExpander.expand(
                        item = domain,
                        windowStart = windowStart,
                        windowEnd = windowEnd,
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

                        val end = occ.endInstant
                        val baseTimeLabel = when {
                            occ.isAllDay -> "All day"
                            end != null -> {
                                val startStr = occ.startInstant.atZone(zoneId).toLocalTime().format(timeFmt)
                                val endStr = end.atZone(zoneId).toLocalTime().format(timeFmt)
                                "$startStr - $endStr"
                            }
                            else -> occ.startInstant.atZone(zoneId).toLocalTime().format(timeFmt)
                        }
                        val timeLabel = if (activeWindowMode == AgendaWindowMode.NEXT_7_DAYS) {
                            "${occDate.format(shortDateFmt)} • $baseTimeLabel"
                        } else {
                            baseTimeLabel
                        }
                        val isOverdue = !occ.isCompleted &&
                            occ.kind != ItemKind.EVENT &&
                            !occ.isAllDay &&
                            occ.startInstant.isBefore(now)

                        AgendaEntryUi(
                            itemId = occ.itemId,
                            title = PlainTextSanitizer.sanitize(occ.title),
                            kind = occ.kind,
                            timeLabel = timeLabel,
                            sortEpochMs = occ.startInstant.toEpochMilli(),
                            occurrenceEpochMs = occ.originalStartInstant.toEpochMilli(),
                            isCompleted = occ.isCompleted,
                            isOverdue = isOverdue,
                            isFloating = false,
                            isPinned = domain.isFlagged,
                        )
                    }
                }
            }

            val includeFloating = activeScope != TabFilterScope.CALENDAR_ONLY &&
                (activeWindowMode == AgendaWindowMode.TODAY || activeWindowMode == AgendaWindowMode.ALL)
            val floatingRaw = if (!includeFloating) {
                emptyList()
            } else {
                floatingItems.mapIndexedNotNull { idx, details ->
                    val domain = details.toDomain()
                    if (!activeScope.matches(domain.kind)) return@mapIndexedNotNull null
                    val doc = DiemleafSearchDocument.fromScheduleItem(domain, displayZone = zoneId)
                    if (!parsedQuery.matches(doc)) return@mapIndexedNotNull null
                    AgendaEntryUi(
                        itemId = domain.id,
                        title = PlainTextSanitizer.sanitize(domain.title),
                        kind = domain.kind,
                        timeLabel = "Anytime",
                        sortEpochMs = 4_102_444_800_000L + idx,
                        occurrenceEpochMs = null,
                        isCompleted = false,
                        isOverdue = false,
                        isFloating = true,
                        isPinned = domain.isFlagged,
                    )
                }
            }

            val scheduledSorted = activeSort.sortList(scheduledRaw, { it.title }, { it.sortEpochMs })
            val floatingSorted = activeSort.sortList(floatingRaw, { it.title }, { it.sortEpochMs })
            val totalCount = scheduledSorted.size + floatingSorted.size

            val dateHeader = when (activeWindowMode) {
                AgendaWindowMode.NEXT_7_DAYS ->
                    "${windowStartDate.format(shortDateFmt)} – ${windowEndDate.format(shortDateFmt)}"
                AgendaWindowMode.ALL ->
                    if (totalCount == 1) "1 item" else "$totalCount items"
                AgendaWindowMode.TODAY, AgendaWindowMode.TOMORROW ->
                    windowStartDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))
            }

            AgendaUiState(
                dateHeader = dateHeader,
                scheduledEntries = scheduledSorted,
                floatingReminders = floatingSorted,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AgendaUiState(
            dateHeader = initialToday.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
        ),
    )

    fun setSearchQuery(query: String) {
        searchQuery.value = PlainTextSanitizer.sanitize(query)
    }

    fun setSortOption(option: DiemleafSortOption) {
        sortOption.value = option
    }

    fun setFilterScope(scope: TabFilterScope) {
        filterScope.value = scope
    }

    fun setWindowMode(mode: AgendaWindowMode) {
        windowMode.value = mode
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

    fun onTogglePinned(itemId: String, currentlyPinned: Boolean) {
        viewModelScope.launch {
            scheduleItemDao.setPinned(itemId, !currentlyPinned, Instant.now().toEpochMilli())
            vaultSyncEngine.pushItemToMarkdownAsync(itemId)
        }
    }
}
