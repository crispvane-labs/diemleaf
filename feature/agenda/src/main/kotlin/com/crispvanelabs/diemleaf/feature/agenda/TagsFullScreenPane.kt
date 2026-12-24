package com.crispvanelabs.diemleaf.feature.agenda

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.crispvanelabs.diemleaf.core.database.dao.TagSummaryRow
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafButtonStyles
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafPlainText
import com.crispvanelabs.diemleaf.core.designsystem.registerDiemleafTextFieldBounds
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTapIconButton
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTapOutlinedButton
import com.crispvanelabs.diemleaf.core.model.search.DiemleafMasterSearchEngine
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSearchDocument
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSortOption

/**
 * Full-screen Tags pane replacing the legacy Tags pop-up dialog:
 * 1. Top: Full-width Master Search box (supports Tockslip + Sheafmark Boolean & Tag operators)
 * 2. Below Search: Full-width Sort button (identical width, Alphabetical A-Z / Z-A & Recency Oldest-Newest / Newest-Oldest)
 * 3. Below Sort: Full-width Back button (identical width)
 * 4. Below Back: Full-screen scrollable list of all tags with inverted selected styling & tick prefix
 */
@Composable
fun TagsFullScreenPane(
    tagSummaries: List<TagSummaryRow>,
    selectedTagFilter: String?,
    onSelectTagFilter: (String?) -> Unit,
    onBack: () -> Unit,
    sortOption: DiemleafSortOption = DiemleafSortOption.A_TO_Z,
    onSortOptionSelected: ((DiemleafSortOption) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var tagSearchQuery by rememberSaveable { mutableStateOf("") }
    var tagSortOption by rememberSaveable { mutableStateOf(sortOption) }
    var sortMenuExpanded by rememberSaveable { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(sortOption) {
        tagSortOption = sortOption
    }

    val parsedQuery = DiemleafMasterSearchEngine.parse(tagSearchQuery)
    val filteredAndSortedTags = tagSummaries
        .filter { summary ->
            if (tagSearchQuery.isBlank()) {
                true
            } else {
                val doc = DiemleafSearchDocument(
                    id = summary.name,
                    title = "#${summary.name}",
                    body = summary.name,
                    relativePath = "Tags_Diemleaf/${summary.name}.md",
                    tags = setOf(summary.name),
                )
                parsedQuery.matches(doc)
            }
        }
        .let { list ->
            tagSortOption.sortList(
                items = list,
                titleSelector = { it.name },
                epochMillisSelector = { it.latestUpdatedAtMs },
            )
        }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "tags_header") {
            Text(
                text = "Tags",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
        }

        // 1. Master Search box at the top of the Tags pane (full width)
        item(key = "tags_master_search") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = tagSearchQuery,
                    onValueChange = { tagSearchQuery = DiemleafPlainText.sanitize(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .registerDiemleafTextFieldBounds(),
                    singleLine = true,
                    label = { Text("Master Search Tags (Boolean & Commands)") },
                    placeholder = { Text("e.g. school* OR exam -archive") },
                    keyboardOptions = DiemleafPlainText.commandKeyboardOptions(),
                    trailingIcon = {
                        if (tagSearchQuery.isNotEmpty()) {
                            DiemleafTapIconButton(onClick = { tagSearchQuery = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear tag search")
                            }
                        }
                    },
                )
                parsedQuery.notices.forEach { notice ->
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        // 2. Sort button (same full width as Search box) directly below Search
        item(key = "tags_sort_button") {
            Box(modifier = Modifier.fillMaxWidth()) {
                DiemleafTapOutlinedButton(
                    label = "Sort (${tagSortOption.shortLabel})",
                    selected = sortMenuExpanded,
                    onClick = { sortMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth(),
                )

                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                    containerColor = MaterialTheme.colorScheme.surface,
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                ) {
                    DiemleafSortOption.entries.forEach { option ->
                        val isSelected = option == tagSortOption
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isSelected) "✓ ${option.menuLabel}" else option.menuLabel,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                tagSortOption = option
                                onSortOptionSelected?.invoke(option)
                                sortMenuExpanded = false
                            },
                        )
                    }
                }
            }
        }

        // 3. Back button (same full width) directly below Sort
        item(key = "tags_back_button") {
            DiemleafTapOutlinedButton(
                label = "Back",
                onClick = onBack,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // 4. All tags option + full list of tags
        item(key = "all_tags_clear_row") {
            val allSelected = selectedTagFilter == null
            DiemleafTapOutlinedButton(
                onClick = { onSelectTagFilter(null) },
                selected = allSelected,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { isActive ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isActive) "✓ All tags (no tag filter)" else "All tags (no tag filter)",
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Start,
                    )
                    Text(
                        text = "${tagSummaries.size} total",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }

        if (tagSummaries.isEmpty()) {
            item(key = "tags_empty") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "No tags created yet",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Open any Calendar event or Reminder to add plain-text #tags.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else if (filteredAndSortedTags.isEmpty()) {
            item(key = "tags_no_match") {
                Text(
                    text = "No tags matched your Master Search query.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        } else {
            items(filteredAndSortedTags, key = { it.name }) { summary ->
                val isSelected = selectedTagFilter == summary.name
                DiemleafTapOutlinedButton(
                    onClick = {
                        val next = if (isSelected) null else summary.name
                        onSelectTagFilter(next)
                    },
                    selected = isSelected,
                    showActiveTick = false,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) { isActive ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isActive) "✓ #${summary.name}" else "#${summary.name}",
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.weight(1f),
                        )
                        val countLabel = if (summary.itemCount == 1) "1 item" else "${summary.itemCount} items"
                        Text(
                            text = countLabel,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }

        item(key = "tags_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
