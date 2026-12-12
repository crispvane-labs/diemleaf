package com.crispvanelabs.diemleaf.feature.reminders

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafButtonStyles
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.Priority
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSortOption

private val STAR_YELLOW = Color(0xFFFFC107)

@Composable
fun RemindersScreen(
    onOpenReminder: (String) -> Unit = {},
    onOpenCalendarEvent: (String) -> Unit = {},
    selectedTagFilter: String? = null,
    searchQuery: String = "",
    sortOption: DiemleafSortOption = DiemleafSortOption.OLDEST_TO_NEWEST,
    modifier: Modifier = Modifier,
    viewModel: RemindersViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(selectedTagFilter) {
        viewModel.setTagFilter(selectedTagFilter)
    }

    LaunchedEffect(searchQuery) {
        viewModel.setSearchQuery(searchQuery)
    }

    LaunchedEffect(sortOption) {
        viewModel.setSortOption(sortOption)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            val tagSuffix = state.selectedTag?.let { " • #$it" }.orEmpty()
            Text(
                text = "Reminders$tagSuffix",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
        }

        item(key = "filters") {
            val isLightMode = DiemleafButtonStyles.isLightTheme()
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(ReminderFilter.entries, key = { it.name }) { filter ->
                    val isSelected = filter == state.activeFilter
                    // Tapping/selecting inverts the button colour:
                    // - Light Mode selected: White background, Black text, Black outline (+ "✓ " tick)
                    //   Light Mode unselected: macOS Black background, White text, White outline
                    // - Dark Mode selected: Black background, White text, White outline (+ "✓ " tick)
                    //   Dark Mode unselected: White background, Black text, Black outline
                    val useWhiteBg = if (isSelected) isLightMode else !isLightMode
                    val bgColor = if (useWhiteBg) Color.White else DiemleafButtonStyles.MacOsBlack
                    val fgColor = if (useWhiteBg) Color.Black else Color.White
                    val borderColor = if (useWhiteBg) Color.Black else Color.White
                    val displayLabel = if (isSelected) "✓ ${filter.label}" else filter.label

                    FilterChip(
                        selected = isSelected,
                        onClick = { viewModel.onSelectFilter(filter) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = bgColor,
                            labelColor = fgColor,
                            iconColor = fgColor,
                            selectedContainerColor = bgColor,
                            selectedLabelColor = fgColor,
                            selectedLeadingIconColor = fgColor,
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = borderColor,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                        label = {
                            Text(
                                text = displayLabel,
                                color = fgColor,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            )
                        },
                    )
                }
            }
        }

        if (state.reminders.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = "No active reminders in ${state.activeFilter.label}. Tap + to capture one.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        } else {
            items(state.reminders, key = { it.id }) { reminder ->
                var showConfirmDeleteMenu by remember { mutableStateOf(false) }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (reminder.kind == ItemKind.TIME_BLOCK) {
                                onOpenCalendarEvent(reminder.id)
                            } else {
                                onOpenReminder(reminder.id)
                            }
                        },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = false,
                            onCheckedChange = { checked ->
                                if (checked) viewModel.onMarkCompleted(reminder.id)
                            },
                            modifier = Modifier.size(48.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = reminder.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                if (reminder.isFlagged) {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = "Pinned",
                                        tint = STAR_YELLOW,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = reminder.dueLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (reminder.priority != Priority.NONE) {
                                    Text(
                                        text = reminder.priority.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                        if (reminder.kind == ItemKind.TIME_BLOCK) {
                            Text(
                                text = "Blocked",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                        } else {
                            TextButton(
                                onClick = { viewModel.onTimeBlockNextHour(reminder.id) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Time-block")
                            }
                        }

                        // Two-step fail-safe delete menu ("Delete" -> "Confirm Deletion")
                        Box {
                            IconButton(
                                onClick = { showConfirmDeleteMenu = true },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete reminder",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                            DropdownMenu(
                                expanded = showConfirmDeleteMenu,
                                onDismissRequest = { showConfirmDeleteMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Confirm Deletion",
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    },
                                    onClick = {
                                        showConfirmDeleteMenu = false
                                        viewModel.onConfirmDelete(reminder.id)
                                    },
                                )
                            }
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
