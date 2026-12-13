package com.crispvanelabs.diemleaf.feature.quickadd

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.datastore.UnscheduledDraftNote
import com.crispvanelabs.diemleaf.core.datastore.UnscheduledNotesRepository
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafButtonStyles
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTapOutlinedButton
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.TabFilterScope
import com.crispvanelabs.diemleaf.core.model.search.DiemleafMasterSearchEngine
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSearchDocument
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSortOption
import com.crispvanelabs.diemleaf.core.model.util.PlainTextSanitizer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class UnscheduledViewModel @Inject constructor(
    private val repository: UnscheduledNotesRepository,
    private val vaultSyncEngine: MarkdownVaultSyncEngine,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val sortOption = MutableStateFlow(DiemleafSortOption.NEWEST_TO_OLDEST)
    private val filterScope = MutableStateFlow(TabFilterScope.INTEGRATED_ALL)

    val notes: StateFlow<List<UnscheduledDraftNote>> = combine(
        repository.notes,
        searchQuery,
        sortOption,
        filterScope,
    ) { rawNotes, activeQuery, activeSort, activeScope ->
        val parsed = DiemleafMasterSearchEngine.parse(activeQuery)
        val matched = rawNotes.filter { note ->
            if (!activeScope.matchesUnscheduledTargetKind(note.targetKind)) return@filter false
            val doc = DiemleafSearchDocument.fromUnscheduledNote(
                id = note.id,
                text = note.text,
                createdAtEpochMs = note.createdAtMs,
            )
            parsed.matches(doc)
        }.map { note ->
            note.copy(text = PlainTextSanitizer.sanitize(note.text))
        }
        activeSort.sortList(matched, { it.text }, { it.createdAtMs })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setSearchQuery(query: String) {
        searchQuery.value = PlainTextSanitizer.sanitize(query)
    }

    fun setSortOption(option: DiemleafSortOption) {
        sortOption.value = option
    }

    fun setFilterScope(scope: TabFilterScope) {
        filterScope.value = scope
    }

    fun onConfirmDelete(noteId: String) {
        viewModelScope.launch {
            vaultSyncEngine.deleteUnscheduledNoteFast(noteId)
        }
    }
}

@Composable
fun UnscheduledListScreen(
    onSendToQuickAdd: (noteId: String, text: String) -> Unit,
    searchQuery: String = "",
    sortOption: DiemleafSortOption = DiemleafSortOption.NEWEST_TO_OLDEST,
    scope: TabFilterScope = TabFilterScope.INTEGRATED_ALL,
    modifier: Modifier = Modifier,
    viewModel: UnscheduledViewModel = hiltViewModel(),
) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()

    LaunchedEffect(searchQuery) {
        viewModel.setSearchQuery(searchQuery)
    }
    LaunchedEffect(sortOption) {
        viewModel.setSortOption(sortOption)
    }
    LaunchedEffect(scope) {
        viewModel.setFilterScope(scope)
    }

    val scopeLabel = when (scope) {
        TabFilterScope.CALENDAR_ONLY -> "Unscheduled calendar events"
        TabFilterScope.REMINDERS_ONLY -> "Unscheduled reminders"
        TabFilterScope.INTEGRATED_ALL -> "Unscheduled calendar events and reminders"
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Unscheduled",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = "$scopeLabel • ${sortOption.shortLabel}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (notes.isEmpty()) {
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
                            text = if (searchQuery.isNotBlank()) "No matching unscheduled notes" else "No unscheduled notes",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Type any text in Quick Add without a date or time and tap \"Save to Diemleaf\" to keep ideas ready for later.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(notes, key = { it.id }) { note ->
                var showConfirmDeleteMenu by remember { mutableStateOf(false) }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = note.text,
                            style = MaterialTheme.typography.bodyLarge,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DiemleafTapOutlinedButton(
                                label = "Send to Quick Add",
                                onClick = { onSendToQuickAdd(note.id, note.text) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null) },
                                modifier = Modifier.weight(1f),
                            )

                            Box {
                                DiemleafTapOutlinedButton(
                                    label = "Delete",
                                    onClick = { showConfirmDeleteMenu = true },
                                    isDestructive = true,
                                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                                )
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
                                            )
                                        },
                                        onClick = {
                                            showConfirmDeleteMenu = false
                                            viewModel.onConfirmDelete(note.id)
                                        },
                                    )
                                }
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
