package com.crispvanelabs.diemleaf.feature.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafButtonStyles
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTapIconButton
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.ItemStatus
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

private val UNIFIED_STAR_YELLOW = Color(0xFF8A6A00)

data class UnifiedListRowUi(
    val id: String,
    val title: String,
    val kind: ItemKind,
    val scheduleLabel: String,
    val sortEpochMs: Long,
    val occurrenceEpochMs: Long? = null,
    val isCompleted: Boolean,
    val isPinned: Boolean,
)

@HiltViewModel
class IntegratedListViewModel @Inject constructor(
    private val scheduleItemDao: ScheduleItemDao,
    private val vaultSyncEngine: MarkdownVaultSyncEngine,
    private val systemClockMonitor: SystemClockMonitor,
    private val immediateAlarmCoordinator: ImmediateAlarmCoordinator,
) : ViewModel() {

    private val selectedTag = MutableStateFlow<String?>(null)
    private val searchQuery = MutableStateFlow("")
    private val sortOption = MutableStateFlow(DiemleafSortOption.OLDEST_TO_NEWEST)

    val items: StateFlow<List<UnifiedListRowUi>> = combine(
        scheduleItemDao.observeAllScheduledItems(),
        selectedTag,
        searchQuery,
        sortOption,
        systemClockMonitor.clockState,
    ) { rows, activeTag, activeQuery, activeSort, clock ->
        val now = Instant.now()
        val dateTimeFmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        val dateFmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        val displayZone = clock.zoneId
        val parsedQuery = DiemleafMasterSearchEngine.parse(activeQuery)

        val matched = rows.mapIndexedNotNull { idx, details ->
            val domain = details.toDomain()
            if (activeTag != null && activeTag !in domain.tags) return@mapIndexedNotNull null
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
                start == null -> "Scheduled"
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

    fun setTagFilter(tag: String?) {
        selectedTag.value = tag
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = PlainTextSanitizer.sanitize(query)
    }

    fun setSortOption(option: DiemleafSortOption) {
        sortOption.value = option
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
fun IntegratedListScreen(
    onOpenCalendarEvent: (String) -> Unit = {},
    onOpenReminder: (String) -> Unit = {},
    selectedTagFilter: String? = null,
    searchQuery: String = "",
    sortOption: DiemleafSortOption = DiemleafSortOption.OLDEST_TO_NEWEST,
    modifier: Modifier = Modifier,
    viewModel: IntegratedListViewModel = hiltViewModel(),
) {
    val rows by viewModel.items.collectAsStateWithLifecycle()

    LaunchedEffect(selectedTagFilter) {
        viewModel.setTagFilter(selectedTagFilter)
    }
    LaunchedEffect(searchQuery) {
        viewModel.setSearchQuery(searchQuery)
    }
    LaunchedEffect(sortOption) {
        viewModel.setSortOption(sortOption)
    }

    val tagSuffix = selectedTagFilter?.let { " • #$it" }.orEmpty()

    UnifiedScheduleListContent(
        title = null,
        subtitle = "All scheduled calendar events and reminders$tagSuffix • ${sortOption.shortLabel}",
        emptyTitle = if (searchQuery.isNotBlank()) "No matching scheduled items" else "No scheduled items yet",
        emptyBody = if (searchQuery.isNotBlank()) {
            "Adjust or clear your Master Search query above to view all scheduled items."
        } else {
            "Tap Quick Add to add a calendar event or scheduled reminder. Everything appears together here in list view."
        },
        rows = rows,
        onToggleCompleted = viewModel::onToggleCompleted,
        onTogglePinned = viewModel::onTogglePinned,
        onOpenCalendarEvent = onOpenCalendarEvent,
        onOpenReminder = onOpenReminder,
        modifier = modifier,
    )
}

@Composable
internal fun UnifiedScheduleListContent(
    title: String? = null,
    subtitle: String,
    emptyTitle: String,
    emptyBody: String,
    rows: List<UnifiedListRowUi>,
    onToggleCompleted: (String, Boolean, Long?) -> Unit,
    onTogglePinned: (String, Boolean) -> Unit,
    onOpenCalendarEvent: (String) -> Unit = {},
    onOpenReminder: (String) -> Unit = {},
    headerTrailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (!title.isNullOrBlank()) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (headerTrailing != null) {
                    Spacer(modifier = Modifier.width(12.dp))
                    headerTrailing()
                }
            }
        }

        if (rows.isEmpty()) {
            item(key = "empty") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(text = emptyTitle, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = emptyBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(rows, key = { it.id }) { row ->
                val isCalendarEvent = row.kind == ItemKind.EVENT || row.kind == ItemKind.TIME_BLOCK
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (isCalendarEvent) onOpenCalendarEvent(row.id)
                            else onOpenReminder(row.id)
                        },
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (row.kind == ItemKind.EVENT || row.kind == ItemKind.TIME_BLOCK) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.onSurface),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        if (row.kind == ItemKind.EVENT) {
                            Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarMonth,
                                    contentDescription = "Calendar event",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        } else {
                            Checkbox(
                                checked = row.isCompleted,
                                onCheckedChange = { checked ->
                                    onToggleCompleted(row.id, checked, row.occurrenceEpochMs)
                                },
                                modifier = Modifier.size(48.dp),
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = row.title,
                                style = MaterialTheme.typography.bodyLarge,
                                textDecoration = if (row.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                            )
                            Text(
                                text = row.scheduleLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        DiemleafTapIconButton(
                            onClick = { onTogglePinned(row.id, row.isPinned) },
                            modifier = Modifier.size(48.dp),
                        ) { isPressed ->
                            Icon(
                                imageVector = if (row.isPinned) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                contentDescription = if (row.isPinned) "Unpin item" else "Pin item",
                                tint = when {
                                    isPressed -> androidx.compose.material3.LocalContentColor.current
                                    row.isPinned -> UNIFIED_STAR_YELLOW
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
