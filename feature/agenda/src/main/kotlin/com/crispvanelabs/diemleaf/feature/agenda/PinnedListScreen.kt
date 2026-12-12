package com.crispvanelabs.diemleaf.feature.agenda

import androidx.compose.runtime.Composable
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
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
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
) : ViewModel() {

    val items: StateFlow<List<UnifiedListRowUi>> = scheduleItemDao.observePinnedItems()
        .map { rows ->
            val dateTimeFmt = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            val dateFmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

            rows.map { details ->
                val domain = details.toDomain()
                val start = domain.startInstant
                val end = domain.endInstant
                val scheduleLabel = when {
                    start == null -> "Anytime reminder"
                    domain.isAllDay -> "${start.atZone(domain.zoneId).toLocalDate().format(dateFmt)} • All day"
                    end != null -> {
                        val s = start.atZone(domain.zoneId).format(dateTimeFmt)
                        val e = end.atZone(domain.zoneId).toLocalTime().format(timeFmt)
                        "$s – $e"
                    }
                    else -> start.atZone(domain.zoneId).format(dateTimeFmt)
                }
                UnifiedListRowUi(
                    id = domain.id,
                    title = domain.title,
                    kind = domain.kind,
                    scheduleLabel = scheduleLabel,
                    isCompleted = domain.status == ItemStatus.COMPLETED,
                    isPinned = domain.isFlagged,
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun onMarkCompleted(itemId: String) {
        viewModelScope.launch {
            scheduleItemDao.markCompleted(itemId, Instant.now().toEpochMilli())
            vaultSyncEngine.pushItemToMarkdownAsync(itemId)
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
    modifier: Modifier = Modifier,
    viewModel: PinnedListViewModel = hiltViewModel(),
) {
    val rows by viewModel.items.collectAsStateWithLifecycle()

    UnifiedScheduleListContent(
        title = "Pinned",
        subtitle = "Starred calendar events and reminders",
        emptyTitle = "No pinned items yet",
        emptyBody = "Tap the Star icon on any calendar event or reminder—or toggle Pin in Quick-Add—to keep important items right here.",
        rows = rows,
        onMarkCompleted = viewModel::onMarkCompleted,
        onTogglePinned = viewModel::onTogglePinned,
        onOpenCalendarEvent = onOpenCalendarEvent,
        modifier = modifier,
    )
}
