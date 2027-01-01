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
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafButtonStyles
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTapIconButton
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.TabFilterScope
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSortOption

private val AGENDA_STAR_YELLOW = Color(0xFF8A6A00)

@Composable
fun AgendaScreen(
    onOpenCalendarEvent: (String) -> Unit = {},
    onOpenReminder: (String) -> Unit = {},
    searchQuery: String = "",
    sortOption: DiemleafSortOption = DiemleafSortOption.OLDEST_TO_NEWEST,
    scope: TabFilterScope = TabFilterScope.INTEGRATED_ALL,
    windowMode: AgendaWindowMode = AgendaWindowMode.TODAY,
    modifier: Modifier = Modifier,
    viewModel: AgendaViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(searchQuery) {
        viewModel.setSearchQuery(searchQuery)
    }
    LaunchedEffect(sortOption) {
        viewModel.setSortOption(sortOption)
    }
    LaunchedEffect(scope) {
        viewModel.setFilterScope(scope)
    }
    LaunchedEffect(windowMode) {
        viewModel.setWindowMode(windowMode)
    }

    val headerTitle = when (windowMode) {
        AgendaWindowMode.TODAY -> "Today"
        AgendaWindowMode.TOMORROW -> "Tomorrow"
        AgendaWindowMode.NEXT_7_DAYS -> "Next 7 days"
        AgendaWindowMode.ALL -> "All items"
    }

    val scopeLabel = when (scope) {
        TabFilterScope.CALENDAR_ONLY -> if (windowMode == AgendaWindowMode.TODAY) "Calendar Events" else "Calendar List"
        TabFilterScope.REMINDERS_ONLY -> if (windowMode == AgendaWindowMode.TODAY) "Reminders" else "Reminders List"
        TabFilterScope.INTEGRATED_ALL -> if (windowMode == AgendaWindowMode.TODAY) "Calendar Events & Reminders" else "Integrated List"
    }

    val emptyStateTitle = when (windowMode) {
        AgendaWindowMode.TODAY -> "Your day is clear"
        AgendaWindowMode.TOMORROW -> when (scope) {
            TabFilterScope.CALENDAR_ONLY -> "No calendar events tomorrow"
            TabFilterScope.REMINDERS_ONLY -> "No reminders tomorrow"
            TabFilterScope.INTEGRATED_ALL -> "Nothing scheduled for tomorrow"
        }
        AgendaWindowMode.NEXT_7_DAYS -> when (scope) {
            TabFilterScope.CALENDAR_ONLY -> "No calendar events in the next 7 days"
            TabFilterScope.REMINDERS_ONLY -> "No reminders in the next 7 days"
            TabFilterScope.INTEGRATED_ALL -> "Nothing scheduled in the next 7 days"
        }
        AgendaWindowMode.ALL -> when (scope) {
            TabFilterScope.CALENDAR_ONLY -> "No calendar events yet"
            TabFilterScope.REMINDERS_ONLY -> "No reminders yet"
            TabFilterScope.INTEGRATED_ALL -> "No items yet"
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = "${state.dateHeader} • $scopeLabel",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.scheduledEntries.isEmpty() && state.floatingReminders.isEmpty()) {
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
                        Text(
                            text = emptyStateTitle,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Tap + to add a calendar event or reminder with natural language. Everything stays private on your device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (state.scheduledEntries.isNotEmpty()) {
            item(key = "scheduled_header") {
                Text(
                    text = "Timeline",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .semantics { heading() },
                )
            }
            items(
                items = state.scheduledEntries,
                key = { "sched-${it.itemId}-${it.sortEpochMs}" },
            ) { entry ->
                AgendaEntryCard(
                    entry = entry,
                    onToggleCompleted = { checked ->
                        viewModel.onToggleCompleted(entry.itemId, checked, entry.occurrenceEpochMs)
                    },
                    onTogglePinned = { viewModel.onTogglePinned(entry.itemId, entry.isPinned) },
                    onOpenCalendarEvent = { onOpenCalendarEvent(entry.itemId) },
                    onOpenReminder = { onOpenReminder(entry.itemId) },
                )
            }
        }

        if (state.floatingReminders.isNotEmpty()) {
            item(key = "inbox_header") {
                Text(
                    text = "Anytime Reminders",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .semantics { heading() },
                )
            }
            items(
                items = state.floatingReminders,
                key = { "float-${it.itemId}" },
            ) { entry ->
                AgendaEntryCard(
                    entry = entry,
                    onToggleCompleted = { checked ->
                        viewModel.onToggleCompleted(entry.itemId, checked, null)
                    },
                    onTogglePinned = { viewModel.onTogglePinned(entry.itemId, entry.isPinned) },
                    onOpenCalendarEvent = { onOpenCalendarEvent(entry.itemId) },
                    onOpenReminder = { onOpenReminder(entry.itemId) },
                )
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun AgendaEntryCard(
    entry: AgendaEntryUi,
    onToggleCompleted: (Boolean) -> Unit,
    onTogglePinned: () -> Unit,
    onOpenCalendarEvent: () -> Unit = {},
    onOpenReminder: () -> Unit = {},
) {
    val isCalendarEvent = entry.kind == ItemKind.EVENT || entry.kind == ItemKind.TIME_BLOCK
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (isCalendarEvent) onOpenCalendarEvent() else onOpenReminder()
            }
            .semantics(mergeDescendants = true) {},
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
            if (entry.kind == ItemKind.EVENT || entry.kind == ItemKind.TIME_BLOCK) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(40.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.onSurface),
                )
                Spacer(modifier = Modifier.width(10.dp))
            }

            if (entry.kind == ItemKind.EVENT) {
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
                    checked = entry.isCompleted,
                    onCheckedChange = onToggleCompleted,
                    modifier = Modifier.size(48.dp),
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (entry.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = entry.timeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (entry.kind == ItemKind.TIME_BLOCK) {
                        Text(
                            text = "Time-blocked",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (entry.isOverdue) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = "Overdue",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Overdue",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            DiemleafTapIconButton(
                onClick = onTogglePinned,
                modifier = Modifier.size(48.dp),
            ) { isPressed ->
                Icon(
                    imageVector = if (entry.isPinned) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = if (entry.isPinned) "Unpin item" else "Pin item",
                    tint = when {
                        isPressed -> androidx.compose.material3.LocalContentColor.current
                        entry.isPinned -> AGENDA_STAR_YELLOW
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}
