package com.crispvanelabs.diemleaf.feature.agenda

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafButtonStyles
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTapOutlinedButton
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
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
    private val filterScope = MutableStateFlow(TabFilterScope.INTEGRATED_ALL)

    val items: StateFlow<List<UnifiedListRowUi>> = combine(
        scheduleItemDao.observePinnedItems(),
        searchQuery,
        sortOption,
        filterScope,
        systemClockMonitor.clockState,
    ) { rows, activeQuery, activeSort, activeScope, clock ->
        val now = Instant.now()
        val dateTimeFmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        val dateFmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        val displayZone = clock.zoneId
        val parsedQuery = DiemleafMasterSearchEngine.parse(activeQuery)

        val matched = rows.mapIndexedNotNull { idx, details ->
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
            val doc = DiemleafSearchDocument.fromScheduleItem(
                item = domain,
                displayZone = displayZone,
                overrideDate = nextOcc?.startInstant?.atZone(displayZone)?.toLocalDate(),
                overrideIsCompleted = rowCompleted,
            )
            if (!parsedQuery.matches(doc)) return@mapIndexedNotNull null

            val start = nextOcc?.startInstant ?: domain.startInstant
            val end = nextOcc?.endInstant ?: domain.endInstant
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
                title = PlainTextSanitizer.sanitize(nextOcc?.title ?: domain.title),
                kind = domain.kind,
                scheduleLabel = scheduleLabel,
                sortEpochMs = start?.toEpochMilli() ?: (4_102_444_800_000L + idx),
                occurrenceEpochMs = nextOcc?.originalStartInstant?.toEpochMilli(),
                isCompleted = rowCompleted,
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

    fun setFilterScope(scope: TabFilterScope) {
        filterScope.value = scope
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

@Composable
fun PinnedListScreen(
    onOpenCalendarEvent: (String) -> Unit = {},
    onOpenReminder: (String) -> Unit = {},
    searchQuery: String = "",
    sortOption: DiemleafSortOption = DiemleafSortOption.OLDEST_TO_NEWEST,
    onSortOptionSelected: ((DiemleafSortOption) -> Unit)? = null,
    scope: TabFilterScope = TabFilterScope.INTEGRATED_ALL,
    modifier: Modifier = Modifier,
    viewModel: PinnedListViewModel = hiltViewModel(),
) {
    val rows by viewModel.items.collectAsStateWithLifecycle()
    var pinnedSortOption by rememberSaveable { mutableStateOf(sortOption) }
    var pinnedSortMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(sortOption) {
        pinnedSortOption = sortOption
    }
    LaunchedEffect(searchQuery) {
        viewModel.setSearchQuery(searchQuery)
    }
    LaunchedEffect(pinnedSortOption) {
        viewModel.setSortOption(pinnedSortOption)
    }
    LaunchedEffect(scope) {
        viewModel.setFilterScope(scope)
    }

    val scopeSubtitlePrefix = when (scope) {
        TabFilterScope.CALENDAR_ONLY -> "Starred calendar events"
        TabFilterScope.REMINDERS_ONLY -> "Starred reminders"
        TabFilterScope.INTEGRATED_ALL -> "Starred calendar events and reminders"
    }
    val scopeEmptyTitle = when {
        searchQuery.isNotBlank() -> "No matching pinned items"
        scope == TabFilterScope.CALENDAR_ONLY -> "No pinned calendar events yet"
        scope == TabFilterScope.REMINDERS_ONLY -> "No pinned reminders yet"
        else -> "No pinned items yet"
    }

    UnifiedScheduleListContent(
        title = "Pinned",
        subtitle = "$scopeSubtitlePrefix • ${pinnedSortOption.shortLabel}",
        emptyTitle = scopeEmptyTitle,
        emptyBody = "Tap Pinned inside any item, or toggle Pin in Quick Add, to keep important items right here.",
        rows = rows,
        onToggleCompleted = viewModel::onToggleCompleted,
        onTogglePinned = viewModel::onTogglePinned,
        onOpenCalendarEvent = onOpenCalendarEvent,
        onOpenReminder = onOpenReminder,
        headerTrailing = {
            Box {
                DiemleafTapOutlinedButton(
                    label = "Sort",
                    selected = pinnedSortMenuExpanded,
                    onClick = { pinnedSortMenuExpanded = true },
                )
                DropdownMenu(
                    expanded = pinnedSortMenuExpanded,
                    onDismissRequest = { pinnedSortMenuExpanded = false },
                    containerColor = MaterialTheme.colorScheme.surface,
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                ) {
                    DiemleafSortOption.entries.forEach { option ->
                        val isOptSelected = option == pinnedSortOption
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isOptSelected) "✓ ${option.menuLabel}" else option.menuLabel,
                                    fontWeight = if (isOptSelected) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                pinnedSortOption = option
                                onSortOptionSelected?.invoke(option)
                                pinnedSortMenuExpanded = false
                            },
                        )
                    }
                }
            }
        },
        modifier = modifier,
    )
}
