package com.crispvanelabs.diemleaf.core.designsystem

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crispvanelabs.diemleaf.core.model.search.DiemleafMasterSearchEngine
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSearchHelpCatalog
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSortOption

private val FILTER_STAR_YELLOW = Color(0xFF8A6A00)

/**
 * Strictly exclusive toolbar selection state:
 * At most ONE button ([FILTER], [SEARCH], [SORT], or [SETTINGS]) can ever be selected,
 * ticked (`✓ `), and color-inverted at any one time.
 */
enum class ActiveToolbarButton {
    NONE,
    FILTER,
    SEARCH,
    SORT,
    SETTINGS,
}

/**
 * Shared 4-button action bar rendered inside each of the Calendar, Reminders, and Integrated tabs:
 * [Filter] • [Search] • [Sort] • [Settings] (Settings positioned directly to the right of Sort,
 * using identical formatting and strict single-button selection/inversion).
 */
@Composable
fun DiemleafTabToolbar(
    activeButton: ActiveToolbarButton,
    isTodayActive: Boolean,
    isTomorrowActive: Boolean = false,
    showTomorrowFilter: Boolean = false,
    isNext7DaysActive: Boolean = false,
    showNext7DaysFilter: Boolean = false,
    isAllActive: Boolean = false,
    showAllFilter: Boolean = false,
    isPinnedActive: Boolean,
    activeTagFilter: String?,
    isUnscheduledActive: Boolean,
    isTagsPaneActive: Boolean,
    searchQuery: String,
    sortOption: DiemleafSortOption,
    onSelectActiveButton: (ActiveToolbarButton) -> Unit,
    onTodayClick: () -> Unit,
    onTomorrowClick: () -> Unit = {},
    onNext7DaysClick: () -> Unit = {},
    onAllClick: () -> Unit = {},
    onPinnedClick: () -> Unit,
    onTagsClick: () -> Unit,
    onUnscheduledClick: () -> Unit,
    onClearFilter: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onSortOptionSelected: (DiemleafSortOption) -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var filterMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val anySubFilterActive = isTodayActive || isTomorrowActive || isNext7DaysActive || isAllActive || isPinnedActive || activeTagFilter != null || isUnscheduledActive || isTagsPaneActive
    val isFilterSelected = activeButton == ActiveToolbarButton.FILTER
    val isSearchSelected = activeButton == ActiveToolbarButton.SEARCH
    val isSortSelected = activeButton == ActiveToolbarButton.SORT
    val isSettingsSelected = activeButton == ActiveToolbarButton.SETTINGS

    val parsedSearch = remember(searchQuery) {
        if (searchQuery.isBlank()) null else DiemleafMasterSearchEngine.parse(searchQuery)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 1. Filter button
                Box(modifier = Modifier.weight(1f)) {
                    ToolbarSelectableButton(
                        label = "Filter",
                        selected = isFilterSelected,
                        onClick = {
                            sortMenuExpanded = false
                            onSelectActiveButton(ActiveToolbarButton.FILTER)
                            filterMenuExpanded = true
                        },
                    )

                    DropdownMenu(
                        expanded = filterMenuExpanded,
                        onDismissRequest = {
                            filterMenuExpanded = false
                            if (!anySubFilterActive && activeButton == ActiveToolbarButton.FILTER) {
                                onSelectActiveButton(ActiveToolbarButton.NONE)
                            }
                        },
                        containerColor = MaterialTheme.colorScheme.surface,
                        border = DiemleafButtonStyles.crispOutlineBorder(),
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Today, contentDescription = null) },
                            text = {
                                Text(
                                    text = if (isTodayActive) "✓ Today" else "Today",
                                    fontWeight = if (isTodayActive) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                filterMenuExpanded = false
                                onTodayClick()
                            },
                        )
                        if (showTomorrowFilter) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.Event, contentDescription = null) },
                                text = {
                                    Text(
                                        text = if (isTomorrowActive) "✓ Tomorrow" else "Tomorrow",
                                        fontWeight = if (isTomorrowActive) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    filterMenuExpanded = false
                                    onTomorrowClick()
                                },
                            )
                        }
                        if (showNext7DaysFilter) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.DateRange, contentDescription = null) },
                                text = {
                                    Text(
                                        text = if (isNext7DaysActive) "✓ 7 days" else "7 days",
                                        fontWeight = if (isNext7DaysActive) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    filterMenuExpanded = false
                                    onNext7DaysClick()
                                },
                            )
                        }
                        if (showAllFilter) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ViewList, contentDescription = null) },
                                text = {
                                    Text(
                                        text = if (isAllActive) "✓ All" else "All",
                                        fontWeight = if (isAllActive) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    filterMenuExpanded = false
                                    onAllClick()
                                },
                            )
                        }
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isPinnedActive) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                    contentDescription = null,
                                    tint = if (isPinnedActive) FILTER_STAR_YELLOW else MaterialTheme.colorScheme.onSurface,
                                )
                            },
                            text = {
                                Text(
                                    text = if (isPinnedActive) "✓ Pinned" else "Pinned",
                                    fontWeight = if (isPinnedActive) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                filterMenuExpanded = false
                                onPinnedClick()
                            },
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, contentDescription = null) },
                            text = {
                                val isTagsSelected = isTagsPaneActive || activeTagFilter != null
                                val tagLabel = when {
                                    activeTagFilter != null -> "✓ Tags (#$activeTagFilter)"
                                    isTagsPaneActive -> "✓ Tags"
                                    else -> "Tags"
                                }
                                Text(
                                    text = tagLabel,
                                    fontWeight = if (isTagsSelected) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                filterMenuExpanded = false
                                onTagsClick()
                            },
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.BookmarkBorder, contentDescription = null) },
                            text = {
                                Text(
                                    text = if (isUnscheduledActive) "✓ Unscheduled" else "Unscheduled",
                                    fontWeight = if (isUnscheduledActive) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                filterMenuExpanded = false
                                onUnscheduledClick()
                            },
                        )
                        if (anySubFilterActive) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.Close, contentDescription = null) },
                                text = { Text("Show All (Clear Filter)") },
                                onClick = {
                                    filterMenuExpanded = false
                                    onClearFilter()
                                },
                            )
                        }
                    }
                }

                // 2. Search button
                ToolbarSelectableButton(
                    label = "Search",
                    selected = isSearchSelected,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        filterMenuExpanded = false
                        sortMenuExpanded = false
                        val next = if (isSearchSelected) {
                            ActiveToolbarButton.NONE
                        } else {
                            ActiveToolbarButton.SEARCH
                        }
                        onSelectActiveButton(next)
                    },
                )

                // 3. Sort button
                Box(modifier = Modifier.weight(1f)) {
                    ToolbarSelectableButton(
                        label = "Sort",
                        selected = isSortSelected,
                        onClick = {
                            filterMenuExpanded = false
                            onSelectActiveButton(ActiveToolbarButton.SORT)
                            sortMenuExpanded = true
                        },
                    )

                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = {
                            sortMenuExpanded = false
                        },
                        containerColor = MaterialTheme.colorScheme.surface,
                        border = DiemleafButtonStyles.crispOutlineBorder(),
                    ) {
                        DiemleafSortOption.entries.forEach { option ->
                            val isOptSelected = option == sortOption
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isOptSelected) "✓ ${option.menuLabel}" else option.menuLabel,
                                        fontWeight = if (isOptSelected) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    sortMenuExpanded = false
                                    onSortOptionSelected(option)
                                },
                            )
                        }
                    }
                }

                // 4. Settings button (repositioned directly to the right of Sort, identical formatting)
                ToolbarSelectableButton(
                    label = "Settings",
                    selected = isSettingsSelected,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        filterMenuExpanded = false
                        sortMenuExpanded = false
                        onSettingsClick()
                    },
                )
            }

            if (isSearchSelected && !isSettingsSelected && !isTagsPaneActive) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { raw -> onSearchQueryChanged(DiemleafPlainText.sanitize(raw)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .registerDiemleafTextFieldBounds(),
                    singleLine = true,
                    label = { Text("Master Search (Boolean & Commands)") },
                    placeholder = { Text("e.g. (exam OR lab) has:tag -draft after:2026-12-01") },
                    keyboardOptions = DiemleafPlainText.commandKeyboardOptions(),
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            DiemleafTapIconButton(onClick = { onSearchQueryChanged("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(DiemleafSearchHelpCatalog.quickInsertChips, key = { it.first }) { (chipLabel, template) ->
                        DiemleafTapAssistChip(
                            onClick = {
                                val next = if (searchQuery.isEmpty() || searchQuery.endsWith(" ")) {
                                    "$searchQuery$template"
                                } else {
                                    "$searchQuery $template"
                                }
                                onSearchQueryChanged(DiemleafPlainText.sanitize(next))
                            },
                            label = {
                                Text(
                                    text = chipLabel,
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                        )
                    }
                }

                parsedSearch?.notices?.forEach { notice ->
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolbarSelectableButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isActive = selected || isPressed
    val displayLabel = if (isActive) "✓ $label" else label
    OutlinedButton(
        onClick = onClick,
        interactionSource = interactionSource,
        colors = DiemleafButtonStyles.selectableOutlinedButtonColors(isActive),
        border = DiemleafButtonStyles.selectableOutlineBorder(isActive),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp),
    ) {
        Text(
            text = displayLabel,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
