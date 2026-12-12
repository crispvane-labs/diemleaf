package com.crispvanelabs.diemleaf.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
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

private val FILTER_STAR_YELLOW = Color(0xFFFFC107)

/**
 * Shared [Filter] • [Search] • [Sort] action bar rendered inside each of the
 * Calendar, Reminders, and Integrated tabs (and active Filter sub-views):
 * - Filter button nests: Today, Pinned, Tags, Unscheduled (+ Clear Filter)
 * - Search button toggles the offline Tockslip + Sheafmark Boolean & Master Search panel
 * - Sort button opens Alphabetical (A->Z / Z->A) and Recency (Oldest->Newest / Newest->Oldest)
 */
@Composable
fun DiemleafTabToolbar(
    isTodayActive: Boolean,
    isPinnedActive: Boolean,
    activeTagFilter: String?,
    isUnscheduledActive: Boolean,
    isSearchExpanded: Boolean,
    searchQuery: String,
    sortOption: DiemleafSortOption,
    defaultSortOption: DiemleafSortOption = DiemleafSortOption.OLDEST_TO_NEWEST,
    onTodayClick: () -> Unit,
    onPinnedClick: () -> Unit,
    onTagsClick: () -> Unit,
    onUnscheduledClick: () -> Unit,
    onClearFilter: () -> Unit,
    onToggleSearchExpanded: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onSortOptionSelected: (DiemleafSortOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    var filterMenuExpanded by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val anyFilterActive = isTodayActive || isPinnedActive || activeTagFilter != null || isUnscheduledActive
    val searchActive = isSearchExpanded || searchQuery.isNotBlank()
    val sortActive = sortMenuExpanded || sortOption != defaultSortOption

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
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 1. Filter button (nests Today, Pinned, Tags, Unscheduled)
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { filterMenuExpanded = true },
                        colors = DiemleafButtonStyles.outlinedActionColors(),
                        border = DiemleafButtonStyles.crispOutlineBorder(if (anyFilterActive) 2.dp else 1.dp),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FilterList,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (anyFilterActive) "✓ Filter" else "Filter",
                            fontWeight = if (anyFilterActive) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    DropdownMenu(
                        expanded = filterMenuExpanded,
                        onDismissRequest = { filterMenuExpanded = false },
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
                                val tagLabel = if (activeTagFilter != null) "✓ Tags (#$activeTagFilter)" else "Tags"
                                Text(
                                    text = tagLabel,
                                    fontWeight = if (activeTagFilter != null) FontWeight.Bold else FontWeight.Normal,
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
                        if (anyFilterActive) {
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

                // 2. Search button (Tockslip + Sheafmark Boolean & Master Search)
                OutlinedButton(
                    onClick = onToggleSearchExpanded,
                    colors = DiemleafButtonStyles.outlinedActionColors(),
                    border = DiemleafButtonStyles.crispOutlineBorder(if (searchActive) 2.dp else 1.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (searchActive) "✓ Search" else "Search",
                        fontWeight = if (searchActive) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // 3. Sort button (Alphabetical A->Z / Z->A & Recency Oldest->Newest / Newest->Oldest)
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { sortMenuExpanded = true },
                        colors = DiemleafButtonStyles.outlinedActionColors(),
                        border = DiemleafButtonStyles.crispOutlineBorder(if (sortActive) 2.dp else 1.dp),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Sort,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (sortActive) "✓ Sort" else "Sort",
                            fontWeight = if (sortActive) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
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
            }

            if (isSearchExpanded || searchQuery.isNotBlank()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { raw -> onSearchQueryChanged(DiemleafPlainText.sanitize(raw)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Master Search (Boolean & Commands)") },
                    placeholder = { Text("e.g. (exam OR lab) has:tag -draft after:2026-12-01") },
                    keyboardOptions = DiemleafPlainText.commandKeyboardOptions(),
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChanged("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(DiemleafSearchHelpCatalog.quickInsertChips, key = { it.first }) { (chipLabel, template) ->
                        AssistChip(
                            onClick = {
                                val next = if (searchQuery.isEmpty() || searchQuery.endsWith(" ")) {
                                    "$searchQuery$template"
                                } else {
                                    "$searchQuery $template"
                                }
                                onSearchQueryChanged(DiemleafPlainText.sanitize(next))
                            },
                            border = DiemleafButtonStyles.crispOutlineBorder(),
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
