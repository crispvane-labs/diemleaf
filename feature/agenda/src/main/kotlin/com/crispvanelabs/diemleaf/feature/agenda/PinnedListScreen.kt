package com.crispvanelabs.diemleaf.feature.agenda

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.ItemStatus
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

@HiltViewModel
class PinnedListViewModel @Inject constructor(
    private val scheduleItemDao: ScheduleItemDao,
    private val vaultSyncEngine: MarkdownVaultSyncEngine,
    private val systemClockMonitor: SystemClockMonitor,
    private val immediateAlarmCoordinator: ImmediateAlarmCoordinator,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val sortOption = MutableStateFlow(DiemleafSortOption.OLDEST_TO_NEWEST)

    val items: StateFlow<List<UnifiedListRowUi>> = combine(
        scheduleItemDao.observePinnedItems(),
        searchQuery,
        sortOption,
        systemClockMonitor.clockState,
    ) { rows, activeQuery, activeSort, clock ->
        val dateTimeFmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        val dateFmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        val displayZone = clock.zoneId
        val parsedQuery = DiemleafMasterSearchEngine.parse(activeQuery)

        val matched = rows.mapIndexedNotNull { idx, details ->
            val domain = details.toDomain()
            val doc = DiemleafSearchDocument.fromScheduleItem(domain, displayZone = displayZone)
            if (!parsedQuery.matches(doc)) return@mapIndexedNotNull null

            val start = domain.startInstant
            val end = domain.endInstant
            val scheduleLabel = when {
                start == null -> "Anytime reminder"
                domain.isAllDay -> "${start.atZone(displayZone).toLocalDate().format(dateFmt)} • All day"
                end != null -> {
                    val s = start.atZone(displayZone).format(dateTimeFmt)
                    val e = end.atZone(displayZone).toLocalTime().format(timeFmt)
                    "$s - $e"
                }
                else -> start.atZone(displayZone).format(dateTimeFmt)
            }
            UnifiedListRowUi(
                id = domain.id,
                title = PlainTextSanitizer.sanitize(domain.title),
                kind = domain.kind,
                scheduleLabel = scheduleLabel,
                sortEpochMs = start?.toEpochMilli() ?: (4_102_444_800_000L + idx),
                isCompleted = domain.status == ItemStatus.COMPLETED,
                isPinned = domain.isFlagged,
            )
        }
        activeSort.sortList(matched, { it.title }, { it.sortEpochMs })
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun setSearchQuery(query: String) {
        searchQuery.value = PlainTextSanitizer.sanitize(query)
    }

    fun setSortOption(option: DiemleafSortOption) {
        sortOption.value = option
    }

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

@Composable
fun PinnedListScreen(
    onOpenCalendarEvent: (String) -> Unit = {},
    onOpenReminder: (String) -> Unit = {},
    searchQuery: String = "",
    sortOption: DiemleafSortOption = DiemleafSortOption.OLDEST_TO_NEWEST,
    modifier: Modifier = Modifier,
    viewModel: PinnedListViewModel = hiltViewModel(),
) {
    val rows by viewModel.items.collectAsStateWithLifecycle()

    LaunchedEffect(searchQuery) {
        viewModel.setSearchQuery(searchQuery)
    }
    LaunchedEffect(sortOption) {
        viewModel.setSortOption(sortOption)
    }

    UnifiedScheduleListContent(
        title = "Pinned",
        subtitle = "Starred calendar events and reminders • ${sortOption.shortLabel}",
        emptyTitle = if (searchQuery.isNotBlank()) "No matching pinned items" else "No pinned items yet",
        emptyBody = "Tap Pinned inside any calendar event or reminder, or toggle Pin in Quick Add, to keep important items right here.",
        rows = rows,
        onMarkCompleted = viewModel::onMarkCompleted,
        onTogglePinned = viewModel::onTogglePinned,
        onOpenCalendarEvent = onOpenCalendarEvent,
        onOpenReminder = onOpenReminder,
        modifier = modifier,
    )
}
