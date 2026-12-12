package com.crispvanelabs.diemleaf.feature.agenda

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.RecurrenceExpander
import com.crispvanelabs.diemleaf.core.scheduling.ImmediateAlarmCoordinator
import com.crispvanelabs.diemleaf.core.scheduling.SystemClockMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

data class AgendaEntryUi(
    val itemId: String,
    val title: String,
    val kind: ItemKind,
    val timeLabel: String,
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

    val uiState: StateFlow<AgendaUiState> = systemClockMonitor.clockState.flatMapLatest { clock ->
        val zoneId = clock.zoneId
        val today = clock.today
        val windowStart = ZonedDateTime.of(today, LocalTime.MIN, zoneId).toInstant()
        val windowEnd = ZonedDateTime.of(today, LocalTime.MAX, zoneId).toInstant()

        combine(
            scheduleItemDao.observeItemsForWindow(windowStart.toEpochMilli(), windowEnd.toEpochMilli()),
            scheduleItemDao.observeFloatingInboxReminders(),
        ) { windowItems, floatingItems ->
            val now = Instant.now()
            val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

            val scheduled = windowItems.flatMap { details ->
                val domain = details.toDomain()
                val exceptions = details.exceptions.map { it.toDomain() }
                RecurrenceExpander.expand(
                    item = domain,
                    windowStart = windowStart,
                    windowEnd = windowEnd,
                    exceptions = exceptions,
                ).map { occ ->
                    val end = occ.endInstant
                    val timeLabel = when {
                        occ.isAllDay -> "All day"
                        end != null -> {
                            val startStr = occ.startInstant.atZone(zoneId).toLocalTime().format(timeFmt)
                            val endStr = end.atZone(zoneId).toLocalTime().format(timeFmt)
                            "$startStr – $endStr"
                        }
                        else -> occ.startInstant.atZone(zoneId).toLocalTime().format(timeFmt)
                    }
                    val isOverdue = !occ.isCompleted &&
                        occ.kind != ItemKind.EVENT &&
                        !occ.isAllDay &&
                        occ.startInstant.isBefore(now)

                    occ.startInstant to AgendaEntryUi(
                        itemId = occ.itemId,
                        title = occ.title,
                        kind = occ.kind,
                        timeLabel = timeLabel,
                        isCompleted = occ.isCompleted,
                        isOverdue = isOverdue,
                        isFloating = false,
                        isPinned = domain.isFlagged,
                    )
                }
            }
                .sortedBy { it.first }
                .map { it.second }

            val floating = floatingItems.map { details ->
                val domain = details.toDomain()
                AgendaEntryUi(
                    itemId = domain.id,
                    title = domain.title,
                    kind = domain.kind,
                    timeLabel = "Anytime",
                    isCompleted = false,
                    isOverdue = false,
                    isFloating = true,
                    isPinned = domain.isFlagged,
                )
            }

            AgendaUiState(
                dateHeader = today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                scheduledEntries = scheduled,
                floatingReminders = floating,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AgendaUiState(
            dateHeader = initialToday.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
        ),
    )

    fun onMarkCompleted(itemId: String) {
        viewModelScope.launch {
            scheduleItemDao.markCompleted(itemId, Instant.now().toEpochMilli())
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
