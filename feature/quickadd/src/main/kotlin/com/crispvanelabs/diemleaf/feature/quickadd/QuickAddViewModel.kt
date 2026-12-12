package com.crispvanelabs.diemleaf.feature.quickadd

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.database.dao.CollectionDao
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.entity.CollectionEntity
import com.crispvanelabs.diemleaf.core.database.mapper.toAlertEntities
import com.crispvanelabs.diemleaf.core.database.mapper.toEntity
import com.crispvanelabs.diemleaf.core.database.mapper.toSubtaskEntities
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.AlertRule
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.ScheduleItem
import com.crispvanelabs.diemleaf.core.nlp.DeterministicNaturalLanguageParser
import com.crispvanelabs.diemleaf.core.nlp.NaturalLanguageParser
import com.crispvanelabs.diemleaf.core.nlp.ParsedDraft
import com.crispvanelabs.diemleaf.core.scheduling.RecurrenceHorizonWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

data class QuickAddUiState(
    val input: String = "",
    val draft: ParsedDraft? = null,
    val selectedKind: ItemKind = ItemKind.REMINDER,
    val userOverrodeKind: Boolean = false,
    val isPinned: Boolean = false,
    val isSaving: Boolean = false,
)

@HiltViewModel
class QuickAddViewModel @Inject constructor(
    private val parser: NaturalLanguageParser,
    private val collectionDao: CollectionDao,
    private val scheduleItemDao: ScheduleItemDao,
    private val vaultSyncEngine: MarkdownVaultSyncEngine,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuickAddUiState())
    val uiState: StateFlow<QuickAddUiState> = _uiState.asStateFlow()

    fun onInputChanged(raw: String) {
        val bounded = raw.take(DeterministicNaturalLanguageParser.MAX_INPUT_LENGTH)
        _uiState.update { it.copy(input = bounded) }
        if (bounded.isBlank()) {
            _uiState.update { it.copy(draft = null, userOverrodeKind = false) }
            return
        }
        viewModelScope.launch {
            val parsed = parser.parse(bounded)
            _uiState.update { current ->
                current.copy(
                    draft = parsed,
                    selectedKind = if (current.userOverrodeKind) current.selectedKind else parsed.kind,
                )
            }
        }
    }

    fun onKindSelected(kind: ItemKind) {
        _uiState.update { it.copy(selectedKind = kind, userOverrodeKind = true) }
    }

    fun onTogglePinned() {
        _uiState.update { it.copy(isPinned = !it.isPinned) }
    }

    fun onSave(onSaved: () -> Unit) {
        val state = _uiState.value
        val draft = state.draft ?: return
        if (state.isSaving || draft.title.isBlank()) return

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                collectionDao.insertDefaultsIfAbsent(DEFAULT_COLLECTIONS)
                val nowMs = Instant.now().toEpochMilli()
                val itemId = UUID.randomUUID().toString()
                val collectionId = if (state.selectedKind == ItemKind.EVENT) {
                    DEFAULT_CALENDAR_ID
                } else {
                    DEFAULT_INBOX_ID
                }

                val item = ScheduleItem(
                    id = itemId,
                    collectionId = collectionId,
                    kind = state.selectedKind,
                    title = draft.title,
                    startInstant = draft.startInstant,
                    endInstant = draft.endInstant,
                    zoneId = draft.zoneId,
                    isAllDay = draft.isAllDay,
                    rrule = draft.rrule,
                    priority = draft.priority,
                    isFlagged = state.isPinned,
                    alerts = draft.alertOffsetsMinutes.mapIndexed { idx, offset ->
                        AlertRule(id = "$itemId-alert-$idx", offsetMinutes = offset)
                    },
                )

                scheduleItemDao.upsertItemWithDetails(
                    item = item.toEntity(createdAtMs = nowMs, updatedAtMs = nowMs),
                    subtasks = item.toSubtaskEntities(),
                    alerts = item.toAlertEntities(),
                )
                vaultSyncEngine.pushItemToMarkdownAsync(itemId)
                RecurrenceHorizonWorker.enqueueImmediate(appContext)
                _uiState.value = QuickAddUiState()
                onSaved()
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    companion object {
        const val DEFAULT_INBOX_ID = "inbox"
        const val DEFAULT_CALENDAR_ID = "personal"

        private val DEFAULT_COLLECTIONS = listOf(
            CollectionEntity(
                id = DEFAULT_INBOX_ID,
                name = "Inbox",
                colorToken = "primary",
                iconKey = "inbox",
                sortOrder = 0,
            ),
            CollectionEntity(
                id = DEFAULT_CALENDAR_ID,
                name = "Personal",
                colorToken = "secondary",
                iconKey = "calendar",
                sortOrder = 1,
            ),
        )
    }
}
