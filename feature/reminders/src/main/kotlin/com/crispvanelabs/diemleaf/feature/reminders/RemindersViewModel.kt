package com.crispvanelabs.diemleaf.feature.reminders

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.Priority
import com.crispvanelabs.diemleaf.core.scheduling.ImmediateAlarmCoordinator
import com.crispvanelabs.diemleaf.core.scheduling.RecurrenceHorizonWorker
import com.crispvanelabs.diemleaf.core.scheduling.SystemClockMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

enum class ReminderFilter(val label: String) {
    ALL("All"),
    INBOX("Inbox"),
    SCHEDULED("Scheduled"),
    TIME_BLOCKED("Time-Blocked"),
    HIGH_PRIORITY("High Priority"),
}

data class ReminderRowUi(
    val id: String,
    val title: String,
    val kind: ItemKind,
    val dueLabel: String,
    val priority: Priority,
    val isFlagged: Boolean,
)

data class RemindersUiState(
    val activeFilter: ReminderFilter = ReminderFilter.ALL,
    val selectedTag: String? = null,
    val reminders: List<ReminderRowUi> = emptyList(),
)

@HiltViewModel
class RemindersViewModel @Inject constructor(
    private val scheduleItemDao: ScheduleItemDao,
    private val vaultSyncEngine: MarkdownVaultSyncEngine,
    private val systemClockMonitor: SystemClockMonitor,
    private val immediateAlarmCoordinator: ImmediateAlarmCoordinator,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val activeFilter = MutableStateFlow(ReminderFilter.ALL)
    private val selectedTag = MutableStateFlow<String?>(null)

    val uiState: StateFlow<RemindersUiState> = combine(
        activeFilter,
        selectedTag,
        systemClockMonitor.clockState,
        scheduleItemDao.observeActiveReminders(),
    ) { filter, activeTag, clock, rawItems ->
        val fmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        val filtered = rawItems
            .map { it.toDomain() }
            .filter { item ->
                if (activeTag != null && activeTag !in item.tags) return@filter false
                when (filter) {
                    ReminderFilter.ALL -> true
                    ReminderFilter.INBOX -> item.startInstant == null
                    ReminderFilter.SCHEDULED -> item.startInstant != null
                    ReminderFilter.TIME_BLOCKED -> item.kind == ItemKind.TIME_BLOCK
                    ReminderFilter.HIGH_PRIORITY -> item.priority == Priority.HIGH || item.isFlagged
                }
            }
            .map { item ->
                val start = item.startInstant
                val dueLabel = if (start != null) {
                    start.atZone(clock.zoneId).format(fmt)
                } else {
                    "No due date"
                }
                ReminderRowUi(
                    id = item.id,
                    title = item.title,
                    kind = item.kind,
                    dueLabel = dueLabel,
                    priority = item.priority,
                    isFlagged = item.isFlagged,
                )
            }

        RemindersUiState(
            activeFilter = filter,
            selectedTag = activeTag,
            reminders = filtered,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RemindersUiState(),
    )

    fun setTagFilter(tag: String?) {
        selectedTag.value = tag
    }

    fun onSelectFilter(filter: ReminderFilter) {
        activeFilter.value = filter
    }

    fun onMarkCompleted(itemId: String) {
        viewModelScope.launch {
            scheduleItemDao.markCompleted(itemId, Instant.now().toEpochMilli())
            vaultSyncEngine.pushItemToMarkdownAsync(itemId)
            immediateAlarmCoordinator.rescheduleAllNow()
        }
    }

    fun onConfirmDelete(itemId: String) {
        viewModelScope.launch {
            vaultSyncEngine.deleteItemEverywhere(itemId)
        }
    }

    /**
     * Converts a reminder into a 30-minute Calendar Time-Block starting at the
     * next whole hour without duplicating the record.
     */
    fun onTimeBlockNextHour(itemId: String) {
        viewModelScope.launch {
            val zone = systemClockMonitor.refreshNow().zoneId
            val nextHour = ZonedDateTime.now(zone)
                .plusHours(1)
                .withMinute(0)
                .withSecond(0)
                .withNano(0)
            val startMs = nextHour.toInstant().toEpochMilli()
            val endMs = nextHour.plusMinutes(30).toInstant().toEpochMilli()
            val nowMs = Instant.now().toEpochMilli()

            scheduleItemDao.convertToTimeBlock(
                id = itemId,
                startEpochMs = startMs,
                endEpochMs = endMs,
                zoneId = zone.id,
                updatedAtMs = nowMs,
            )
            vaultSyncEngine.pushItemToMarkdownAsync(itemId)
            immediateAlarmCoordinator.rescheduleAllNow()
            RecurrenceHorizonWorker.enqueueImmediate(appContext)
        }
    }
}
