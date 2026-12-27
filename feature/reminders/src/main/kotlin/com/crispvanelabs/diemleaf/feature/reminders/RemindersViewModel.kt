package com.crispvanelabs.diemleaf.feature.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.RecurrenceExpander
import com.crispvanelabs.diemleaf.core.model.search.DiemleafMasterSearchEngine
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSearchDocument
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSortOption
import com.crispvanelabs.diemleaf.core.model.util.PlainTextSanitizer
import com.crispvanelabs.diemleaf.core.scheduling.ImmediateAlarmCoordinator
import com.crispvanelabs.diemleaf.core.scheduling.SystemClockMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

data class ReminderRowUi(
    val id: String,
    val title: String,
    val kind: ItemKind,
    val dueLabel: String,
    val sortEpochMs: Long,
    val occurrenceEpochMs: Long? = null,
    val isFlagged: Boolean,
)

data class RemindersUiState(
    val selectedTag: String? = null,
    val searchQuery: String = "",
    val sortOption: DiemleafSortOption = DiemleafSortOption.OLDEST_TO_NEWEST,
    val reminders: List<ReminderRowUi> = emptyList(),
)

@HiltViewModel
class RemindersViewModel @Inject constructor(
    private val scheduleItemDao: ScheduleItemDao,
    private val vaultSyncEngine: MarkdownVaultSyncEngine,
    private val systemClockMonitor: SystemClockMonitor,
    private val immediateAlarmCoordinator: ImmediateAlarmCoordinator,
) : ViewModel() {

    private val selectedTag = MutableStateFlow<String?>(null)
    private val searchQuery = MutableStateFlow("")
    private val sortOption = MutableStateFlow(DiemleafSortOption.OLDEST_TO_NEWEST)

    private val queryAndSortFlow = combine(
        searchQuery,
        sortOption,
    ) { q, s -> q to s }

    val uiState: StateFlow<RemindersUiState> = combine(
        selectedTag,
        queryAndSortFlow,
        systemClockMonitor.clockState,
        scheduleItemDao.observeActiveReminders(),
    ) { activeTag, (activeQuery, activeSort), clock, rawItems ->
        val now = Instant.now()
        val fmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        val parsedQuery = DiemleafMasterSearchEngine.parse(activeQuery)

        val filtered = rawItems
            .mapIndexed { idx, details ->
                val item = details.toDomain()
                val exceptions = details.exceptions.map { it.toDomain() }
                val nextOcc = if (!item.rrule.isNullOrBlank()) {
                    RecurrenceExpander.nextUncompletedOccurrence(
                        item = item,
                        referenceInstant = now,
                        exceptions = exceptions,
                    )
                } else {
                    null
                }
                Triple(idx, item, nextOcc)
            }
            .filter { (_, item, nextOcc) ->
                if (activeTag != null && activeTag !in item.tags) return@filter false
                val overrideDate = nextOcc?.startInstant?.atZone(clock.zoneId)?.toLocalDate()
                val doc = DiemleafSearchDocument.fromScheduleItem(
                    item = item,
                    displayZone = clock.zoneId,
                    overrideDate = overrideDate,
                    overrideIsCompleted = false,
                )
                parsedQuery.matches(doc)
            }
            .map { (idx, item, nextOcc) ->
                val start = nextOcc?.startInstant ?: item.startInstant
                val dueLabel = if (start != null) {
                    start.atZone(clock.zoneId).format(fmt)
                } else {
                    "No due date"
                }
                val sortKey = start?.toEpochMilli() ?: (4_102_444_800_000L + idx)
                ReminderRowUi(
                    id = item.id,
                    title = PlainTextSanitizer.sanitize(nextOcc?.title ?: item.title),
                    kind = item.kind,
                    dueLabel = dueLabel,
                    sortEpochMs = sortKey,
                    occurrenceEpochMs = nextOcc?.originalStartInstant?.toEpochMilli(),
                    isFlagged = item.isFlagged,
                )
            }

        val sorted = activeSort.sortList(filtered, { it.title }, { it.sortEpochMs })

        RemindersUiState(
            selectedTag = activeTag,
            searchQuery = activeQuery,
            sortOption = activeSort,
            reminders = sorted,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RemindersUiState(),
    )

    fun setTagFilter(tag: String?) {
        selectedTag.value = tag
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = PlainTextSanitizer.sanitize(query)
    }

    fun setSortOption(option: DiemleafSortOption) {
        sortOption.value = option
    }

    fun onMarkCompleted(itemId: String, occurrenceEpochMs: Long? = null) {
        viewModelScope.launch {
            scheduleItemDao.completeItemOrOccurrence(
                id = itemId,
                completedAtMs = Instant.now().toEpochMilli(),
                occurrenceEpochMs = occurrenceEpochMs,
            )
            vaultSyncEngine.pushItemToMarkdownAsync(itemId)
            immediateAlarmCoordinator.rescheduleAllNow()
        }
    }

    fun onConfirmDelete(itemId: String) {
        viewModelScope.launch {
            vaultSyncEngine.deleteItemEverywhere(itemId)
        }
    }
}
