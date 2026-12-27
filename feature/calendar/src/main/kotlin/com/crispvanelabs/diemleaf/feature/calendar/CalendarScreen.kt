package com.crispvanelabs.diemleaf.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafButtonStyles
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafKeyboardDismissScope
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafPlainText
import com.crispvanelabs.diemleaf.core.designsystem.dismissKeyboardOnOutsideInteraction
import com.crispvanelabs.diemleaf.core.designsystem.registerDiemleafTextFieldBounds
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTapIconButton
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTapOutlinedButton
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSortOption
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val PINNED_STAR_YELLOW = Color(0xFF8A6A00)

@Composable
fun CalendarScreen(
    onOpenCalendarEvent: (String) -> Unit = {},
    onOpenReminder: (String) -> Unit = {},
    todayJumpSignal: Int = 0,
    onTodayJumpConsumed: () -> Unit = {},
    selectedTagFilter: String? = null,
    searchQuery: String = "",
    isSearchMode: Boolean = false,
    sortOption: DiemleafSortOption = DiemleafSortOption.OLDEST_TO_NEWEST,
    isCalendarListView: Boolean? = null,
    onCalendarListViewChanged: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(isCalendarListView) {
        if (isCalendarListView != null) {
            viewModel.setCalendarListView(isCalendarListView)
        }
    }

    LaunchedEffect(todayJumpSignal) {
        if (todayJumpSignal > 0) {
            viewModel.onJumpToday()
            onCalendarListViewChanged?.invoke(false)
            onTodayJumpConsumed()
        }
    }

    LaunchedEffect(selectedTagFilter) {
        viewModel.setTagFilter(selectedTagFilter)
    }

    LaunchedEffect(searchQuery) {
        viewModel.setSearchQuery(searchQuery)
    }

    LaunchedEffect(sortOption) {
        viewModel.setSortOption(sortOption)
    }

    var showMonthJumpDialog by remember { mutableStateOf(false) }
    var monthJumpText by remember { mutableStateOf("") }
    var monthJumpError by remember { mutableStateOf<String?>(null) }

    var showYearJumpDialog by remember { mutableStateOf(false) }
    var yearJumpText by remember { mutableStateOf("") }
    var yearJumpError by remember { mutableStateOf<String?>(null) }

    val monthButtonLabel = state.displayedMonth.format(DateTimeFormatter.ofPattern("MMMM"))
    val yearButtonLabel = state.displayedMonth.year.toString()

    val showSearchListOnly = isSearchMode || state.searchQuery.isNotBlank()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!showSearchListOnly) {
        item(key = "calendar_list_toggle") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DiemleafTapOutlinedButton(
                    label = "Calendar List",
                    selected = state.isCalendarListView,
                    onClick = {
                        val next = !state.isCalendarListView
                        viewModel.setCalendarListView(next)
                        onCalendarListViewChanged?.invoke(next)
                    },
                    textStyle = MaterialTheme.typography.titleMedium,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ViewList,
                            contentDescription = null,
                        )
                    },
                )
            }
        }

        if (state.isCalendarListView) {
            item(key = "calendar_list_header") {
                val activeTagSuffix = state.selectedTag?.let { " • Filtered by #$it" }.orEmpty()
                Text(
                    text = "All Calendar Events (${state.globalSearchMatches.size}) • ${state.sortOption.shortLabel}$activeTagSuffix",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .semantics { heading() },
                )
            }
            if (state.globalSearchMatches.isEmpty()) {
                item(key = "calendar_list_empty") {
                    Text(
                        text = if (state.selectedTag != null) {
                            "No calendar events matching #${state.selectedTag}."
                        } else {
                            "No calendar events scheduled yet."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            } else {
                items(
                    items = state.globalSearchMatches,
                    key = { "clist-${it.itemId}-${it.sortEpochMs}" },
                ) { entry ->
                    CalendarEntryRowCard(
                        entry = entry,
                        onOpenCalendarEvent = onOpenCalendarEvent,
                        onOpenReminder = onOpenReminder,
                        onToggleCompleted = { id, completed, epoch ->
                            viewModel.onToggleCompleted(id, completed, epoch)
                        },
                    )
                }
            }
        } else {
        item(key = "month_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                DiemleafTapIconButton(
                    onClick = viewModel::onPreviousMonth,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                        contentDescription = "Previous month",
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DiemleafTapOutlinedButton(
                        label = monthButtonLabel,
                        onClick = {
                            monthJumpText = ""
                            monthJumpError = null
                            showMonthJumpDialog = true
                        },
                        textStyle = MaterialTheme.typography.titleMedium,
                    )

                    DiemleafTapOutlinedButton(
                        label = yearButtonLabel,
                        onClick = {
                            yearJumpText = ""
                            yearJumpError = null
                            showYearJumpDialog = true
                        },
                        textStyle = MaterialTheme.typography.titleMedium,
                    )
                }

                DiemleafTapIconButton(
                    onClick = viewModel::onNextMonth,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = "Next month",
                    )
                }
            }
        }

        item(key = "weekday_labels") {
            Row(modifier = Modifier.fillMaxWidth()) {
                DayOfWeek.entries.forEach { dow ->
                    Text(
                        text = dow.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item(key = "month_grid") {
            val firstDay = state.displayedMonth.atDay(1)
            val leadingEmpty = firstDay.dayOfWeek.value - 1
            val daysInMonth = state.displayedMonth.lengthOfMonth()
            val totalCells = ((leadingEmpty + daysInMonth + 6) / 7) * 7

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (week in 0 until (totalCells / 7)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (col in 0 until 7) {
                            val cellIndex = week * 7 + col
                            val dayNum = cellIndex - leadingEmpty + 1
                            if (dayNum in 1..daysInMonth) {
                                val cellDate = state.displayedMonth.atDay(dayNum)
                                val isSelected = cellDate == state.selectedDate
                                val isToday = cellDate == state.today
                                val hasItems = cellDate in state.datesWithItems
                                val cellShape = RoundedCornerShape(10.dp)

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(cellShape)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surface
                                        )
                                        .then(
                                            when {
                                                isSelected -> Modifier.border(
                                                    width = 2.dp,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    shape = cellShape,
                                                )
                                                isToday -> Modifier.border(
                                                    width = 1.5.dp,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    shape = cellShape,
                                                )
                                                else -> Modifier
                                            }
                                        )
                                        .clickable { viewModel.onSelectDate(cellDate) }
                                        .semantics {
                                            val parts = buildList {
                                                add(cellDate.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")))
                                                if (isToday) add("Today")
                                                if (isSelected) add("Selected")
                                                if (hasItems) add("Has events")
                                            }
                                            contentDescription = parts.joinToString(", ")
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val cellFg = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Text(
                                            text = dayNum.toString(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                            color = cellFg,
                                        )
                                        if (hasItems) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(cellFg),
                                            )
                                        }
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f).height(48.dp))
                            }
                        }
                    }
                }
            }
        }

        item(key = "selected_day_header") {
            val activeTagSuffix = state.selectedTag?.let { " • Filtered by #$it" }.orEmpty()
            Text(
                text = "${state.selectedDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))}$activeTagSuffix",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .semantics { heading() },
            )
        }

        if (state.selectedDayEntries.isEmpty()) {
            item(key = "day_empty") {
                Text(
                    text = if (state.selectedTag != null) {
                        "No events matching #${state.selectedTag} on this day."
                    } else {
                        "No events or reminders scheduled for this day."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        } else {
            items(
                items = state.selectedDayEntries,
                key = { "${it.itemId}-${it.sortEpochMs}" },
            ) { entry ->
                CalendarEntryRowCard(
                    entry = entry,
                    onOpenCalendarEvent = onOpenCalendarEvent,
                    onOpenReminder = onOpenReminder,
                    onToggleCompleted = { id, completed, epoch ->
                        viewModel.onToggleCompleted(id, completed, epoch)
                    },
                )
            }
        }
        }
        } else {
            item(key = "global_search_header") {
                val headingText = if (state.searchQuery.isNotBlank()) {
                    "All Matching Calendar & Scheduled Items (${state.globalSearchMatches.size}) • ${state.sortOption.shortLabel}"
                } else {
                    "All Calendar & Scheduled Items (${state.globalSearchMatches.size}) • ${state.sortOption.shortLabel}"
                }
                Text(
                    text = headingText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .semantics { heading() },
                )
            }
            if (state.globalSearchMatches.isEmpty()) {
                item(key = "global_search_empty") {
                    Text(
                        text = if (state.searchQuery.isNotBlank()) {
                            "No scheduled items matched search query."
                        } else {
                            "No scheduled calendar events or reminders yet."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(
                    items = state.globalSearchMatches,
                    key = { "gsearch-${it.itemId}-${it.sortEpochMs}" },
                ) { entry ->
                    val isCalendarEvent = entry.kind == ItemKind.EVENT || entry.kind == ItemKind.TIME_BLOCK
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (isCalendarEvent) onOpenCalendarEvent(entry.itemId)
                                else onOpenReminder(entry.itemId)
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = entry.timeLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (entry.isPinned) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = "Pinned",
                                    tint = PINNED_STAR_YELLOW,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Edit item",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 6.dp),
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

    // Jump to Month dialog — rectangular rounded-corner 'Cancel' & 'Time Travel' buttons
    if (showMonthJumpDialog) {
        DiemleafKeyboardDismissScope { dialogRegistry ->
        AlertDialog(
            onDismissRequest = { showMonthJumpDialog = false },
            modifier = Modifier.dismissKeyboardOnOutsideInteraction(dialogRegistry),
            title = { Text("Jump to Month", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = monthJumpText,
                        onValueChange = {
                            monthJumpText = DiemleafPlainText.sanitize(it)
                            monthJumpError = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .registerDiemleafTextFieldBounds(),
                        label = { Text("Month (words or number)") },
                        placeholder = { Text("e.g. March, three, 3, next month") },
                        keyboardOptions = DiemleafPlainText.sentenceKeyboardOptions(),
                        singleLine = true,
                    )
                    monthJumpError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                DiemleafTapOutlinedButton(
                    label = "Time Travel",
                    onClick = {
                        if (viewModel.onJumpToMonthInput(monthJumpText)) {
                            showMonthJumpDialog = false
                        } else {
                            monthJumpError = "Enter a month name (e.g. March), English word (three), or number (1–12)."
                        }
                    },
                )
            },
            dismissButton = {
                DiemleafTapOutlinedButton(
                    label = "Cancel",
                    onClick = { showMonthJumpDialog = false },
                )
            },
        )
        }
    }

    // Jump to Year dialog — rectangular rounded-corner 'Cancel' & 'Time Travel' buttons
    if (showYearJumpDialog) {
        DiemleafKeyboardDismissScope { dialogRegistry ->
        AlertDialog(
            onDismissRequest = { showYearJumpDialog = false },
            modifier = Modifier.dismissKeyboardOnOutsideInteraction(dialogRegistry),
            title = { Text("Jump to Year", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = yearJumpText,
                        onValueChange = {
                            yearJumpText = DiemleafPlainText.sanitize(it)
                            yearJumpError = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .registerDiemleafTextFieldBounds(),
                        label = { Text("Year (words or number)") },
                        placeholder = { Text("e.g. 2027, twenty twenty seven, next year") },
                        keyboardOptions = DiemleafPlainText.sentenceKeyboardOptions(),
                        singleLine = true,
                    )
                    yearJumpError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                DiemleafTapOutlinedButton(
                    label = "Time Travel",
                    onClick = {
                        if (viewModel.onJumpToYearInput(yearJumpText)) {
                            showYearJumpDialog = false
                        } else {
                            yearJumpError = "Enter a valid year between 1970 and 2200 in words or digits."
                        }
                    },
                )
            },
            dismissButton = {
                DiemleafTapOutlinedButton(
                    label = "Cancel",
                    onClick = { showYearJumpDialog = false },
                )
            },
        )
        }
    }
}

@Composable
private fun CalendarEntryRowCard(
    entry: CalendarDayEntryUi,
    onOpenCalendarEvent: (String) -> Unit,
    onOpenReminder: (String) -> Unit,
    onToggleCompleted: (String, Boolean, Long?) -> Unit,
) {
    val isCalendarEvent = entry.kind == ItemKind.EVENT || entry.kind == ItemKind.TIME_BLOCK
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                if (isCalendarEvent) {
                    onOpenCalendarEvent(entry.itemId)
                } else {
                    onOpenReminder(entry.itemId)
                }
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
                    onCheckedChange = { checked ->
                        onToggleCompleted(entry.itemId, checked, entry.occurrenceEpochMs)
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
                    text = entry.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (entry.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                )
                Text(
                    text = entry.timeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (entry.isPinned) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = "Pinned",
                    tint = PINNED_STAR_YELLOW,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = "Edit item",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
}
