package com.crispvanelabs.diemleaf.feature.reminders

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafButtonStyles
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTapIconButton
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSortOption

private val STAR_YELLOW = Color(0xFF8A6A00)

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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.selectedTag?.let { activeTag ->
            item(key = "active_tag_filter") {
                Text(
                    text = "Filtered by #$activeTag",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.reminders.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = "No active reminders. Tap + to capture one.",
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
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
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
                                if (checked) viewModel.onMarkCompleted(reminder.id, reminder.occurrenceEpochMs)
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
                            Text(
                                text = reminder.dueLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        // Two-step fail-safe delete menu ("Delete" -> "Confirm Deletion")
                        Box {
                            DiemleafTapIconButton(
                                onClick = { showConfirmDeleteMenu = true },
                                modifier = Modifier.size(48.dp),
                            ) { isPressed ->
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete reminder",
                                    tint = if (isPressed) androidx.compose.material3.LocalContentColor.current else MaterialTheme.colorScheme.error,
                                )
                            }
                            DropdownMenu(
                                expanded = showConfirmDeleteMenu,
                                onDismissRequest = { showConfirmDeleteMenu = false },
                                containerColor = MaterialTheme.colorScheme.surface,
                                border = DiemleafButtonStyles.crispOutlineBorder(),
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
