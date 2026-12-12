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
import com.crispvanelabs.diemleaf.core.datastore.UnscheduledNotesRepository
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.AlertRule
import com.crispvanelabs.diemleaf.core.model.DeliveryMode
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.ScheduleItem
import com.crispvanelabs.diemleaf.core.nlp.DeterministicNaturalLanguageParser
import com.crispvanelabs.diemleaf.core.nlp.NaturalLanguageParser
import com.crispvanelabs.diemleaf.core.nlp.ParsedDraft
import com.crispvanelabs.diemleaf.core.scheduling.ImmediateAlarmCoordinator
import com.crispvanelabs.diemleaf.core.scheduling.RecurrenceHorizonWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZonedDateTime
import java.util.UUID
import javax.inject.Inject

enum class QuickAddAlertOption(val label: String, val mode: DeliveryMode) {
    NO_ALERT("No alert", DeliveryMode.NONE),
    SILENT_POPUP("Alert at time with pop up notification (non-audible alarm)", DeliveryMode.SILENT_POPUP),
    AUDIBLE_ALARM("Alert at time with pop up notification (auto trigger audible alarm)", DeliveryMode.AUDIBLE_ALARM),
    AUDIBLE_VIBRATE("Notification pop up with audible alarm and phone vibration", DeliveryMode.AUDIBLE_VIBRATE_ALARM),
}

data class QuickAddUiState(
    val input: String = "",
    val sourceUnscheduledNoteId: String? = null,
    val draft: ParsedDraft? = null,
    val selectedKind: ItemKind = ItemKind.REMINDER,
    val userOverrodeKind: Boolean = false,
    val isPinned: Boolean = false,
    val alertOption: QuickAddAlertOption = QuickAddAlertOption.SILENT_POPUP,
    val isSaving: Boolean = false,
) {
    /**
     * True whenever the user has typed 1 character or more and did not type a date or time.
     */
    val canSaveToUnscheduled: Boolean
        get() = input.isNotEmpty() && (draft?.hasExplicitDateOrTime != true)
}

@HiltViewModel
class QuickAddViewModel @Inject constructor(
    private val parser: NaturalLanguageParser,
    private val collectionDao: CollectionDao,
    private val scheduleItemDao: ScheduleItemDao,
    private val unscheduledNotesRepository: UnscheduledNotesRepository,
    private val vaultSyncEngine: MarkdownVaultSyncEngine,
    private val immediateAlarmCoordinator: ImmediateAlarmCoordinator,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuickAddUiState())
    val uiState: StateFlow<QuickAddUiState> = _uiState.asStateFlow()

    fun preloadFromUnscheduled(noteId: String?, text: String) {
        if (text.isEmpty() && noteId == null) return
        _uiState.update {
            QuickAddUiState(
                input = text,
                sourceUnscheduledNoteId = noteId,
            )
        }
        onInputChanged(text)
    }

    fun onInputChanged(raw: String) {
        val bounded = raw.take(DeterministicNaturalLanguageParser.MAX_INPUT_LENGTH)
        _uiState.update { it.copy(input = bounded) }
        if (bounded.isBlank()) {
            _uiState.update { it.copy(draft = null, userOverrodeKind = false) }
            return
        }
        viewModelScope.launch {
            val parsed = parser.parse(bounded, ZonedDateTime.now())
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

    fun onAlertOptionSelected(option: QuickAddAlertOption) {
        _uiState.update { it.copy(alertOption = option) }
    }

    fun onSaveToUnscheduled(onSaved: () -> Unit) {
        val state = _uiState.value
        if (state.isSaving || !state.canSaveToUnscheduled) return
        val rawText = state.input.trim().ifEmpty { state.input }
        if (rawText.isEmpty()) return

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                state.sourceUnscheduledNoteId?.let { oldId ->
                    vaultSyncEngine.deleteUnscheduledNoteFast(oldId)
                }
                val created = unscheduledNotesRepository.addNote(rawText)
                if (created != null) {
                    vaultSyncEngine.pushUnscheduledNoteAsync(created)
                }
                _uiState.value = QuickAddUiState()
                onSaved()
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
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

                // If user explicitly chose Calendar Event without typing a date/time, default to current hour
                val effectiveStart = draft.startInstant ?: if (state.selectedKind == ItemKind.EVENT) {
                    Instant.now()
                } else {
                    null
                }
                val effectiveEnd = draft.endInstant ?: if (state.selectedKind == ItemKind.EVENT && effectiveStart != null && !draft.isAllDay) {
                    effectiveStart.plusSeconds(3600)
                } else {
                    null
                }

                val selectedMode = state.alertOption.mode
                val alerts = when {
                    selectedMode == DeliveryMode.NONE -> listOf(
                        AlertRule(id = "$itemId-alert-none", offsetMinutes = 0, deliveryMode = DeliveryMode.NONE)
                    )
                    draft.alertOffsetsMinutes.isNotEmpty() -> draft.alertOffsetsMinutes.mapIndexed { idx, offset ->
                        AlertRule(id = "$itemId-alert-$idx", offsetMinutes = offset, deliveryMode = selectedMode)
                    }
                    else -> listOf(
                        AlertRule(id = "$itemId-alert-0", offsetMinutes = 0, deliveryMode = selectedMode)
                    )
                }

                val item = ScheduleItem(
                    id = itemId,
                    collectionId = collectionId,
                    kind = state.selectedKind,
                    title = draft.title,
                    startInstant = effectiveStart,
                    endInstant = effectiveEnd,
                    zoneId = draft.zoneId,
                    isAllDay = draft.isAllDay,
                    rrule = draft.rrule,
                    priority = draft.priority,
                    isFlagged = state.isPinned,
                    alerts = alerts,
                )

                scheduleItemDao.upsertItemWithDetails(
                    item = item.toEntity(createdAtMs = nowMs, updatedAtMs = nowMs),
                    subtasks = item.toSubtaskEntities(),
                    alerts = item.toAlertEntities(),
                )

                // If this item came from Unscheduled, remove the source unscheduled draft & file cleanly
                state.sourceUnscheduledNoteId?.let { sourceId ->
                    vaultSyncEngine.deleteUnscheduledNoteFast(sourceId)
                }

                vaultSyncEngine.pushItemToMarkdownAsync(itemId)
                immediateAlarmCoordinator.rescheduleAllNow()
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
