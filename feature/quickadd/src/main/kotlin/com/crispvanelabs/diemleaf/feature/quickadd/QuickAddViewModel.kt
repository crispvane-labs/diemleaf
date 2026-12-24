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
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSearchDocument
import com.crispvanelabs.diemleaf.core.model.util.PlainTextSanitizer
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
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import javax.inject.Inject

enum class QuickAddAlertOption(val label: String, val mode: DeliveryMode) {
    NO_ALERT("No alert", DeliveryMode.NONE),
    SILENT_POPUP("Notify with no alarm", DeliveryMode.SILENT_POPUP),
    AUDIBLE_ALARM("Notify with alarm", DeliveryMode.AUDIBLE_ALARM),
    AUDIBLE_VIBRATE("Notify with alarm & vibration", DeliveryMode.AUDIBLE_VIBRATE_ALARM);

    companion object {
        fun fromDeliveryMode(mode: DeliveryMode): QuickAddAlertOption = when (mode) {
            DeliveryMode.NONE -> NO_ALERT
            DeliveryMode.SILENT_POPUP, DeliveryMode.NOTIFICATION -> SILENT_POPUP
            DeliveryMode.AUDIBLE_ALARM, DeliveryMode.HIGH_PRIORITY_ALERT -> AUDIBLE_ALARM
            DeliveryMode.AUDIBLE_VIBRATE_ALARM -> AUDIBLE_VIBRATE
        }
    }
}

data class QuickAddUiState(
    val input: String = "",
    val sourceUnscheduledNoteId: String? = null,
    val draft: ParsedDraft? = null,
    val manualDate: LocalDate? = null,
    val manualTime: LocalTime? = null,
    val selectedKind: ItemKind = ItemKind.REMINDER,
    val userOverrodeKind: Boolean = false,
    val isPinned: Boolean = false,
    val alertOption: QuickAddAlertOption = QuickAddAlertOption.SILENT_POPUP,
    val isSaving: Boolean = false,
) {
    val hasEffectiveDateOrTime: Boolean
        get() = manualDate != null || manualTime != null || (draft?.hasExplicitDateOrTime == true)

    fun effectiveZoneId(): ZoneId = draft?.zoneId ?: ZoneId.systemDefault()

    fun effectiveIsAllDay(): Boolean =
        if (manualTime != null) false else (draft?.isAllDay == true && manualDate == null)

    fun effectiveStartInstant(nowZone: ZoneId = effectiveZoneId()): Instant? {
        val parsedStart = draft?.startInstant
        if (manualDate == null && manualTime == null) return parsedStart
        val baseZdt = parsedStart?.atZone(nowZone)
        val date = manualDate ?: baseZdt?.toLocalDate() ?: LocalDate.now(nowZone)
        val time = manualTime ?: baseZdt?.toLocalTime() ?: LocalTime.of(9, 0)
        return ZonedDateTime.of(date, time, nowZone).toInstant()
    }

    fun effectiveEndInstant(nowZone: ZoneId = effectiveZoneId()): Instant? {
        val start = effectiveStartInstant(nowZone) ?: return null
        val parsedStart = draft?.startInstant
        val parsedEnd = draft?.endInstant
        if (parsedStart != null && parsedEnd != null) {
            val duration = Duration.between(parsedStart, parsedEnd)
            if (!duration.isNegative && !duration.isZero) {
                return start.plus(duration)
            }
        }
        return if (selectedKind == ItemKind.EVENT && !effectiveIsAllDay()) {
            start.plusSeconds(3600)
        } else {
            null
        }
    }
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
    private var parseRequestId = 0L

    fun preloadFromUnscheduled(noteId: String?, text: String) {
        if (text.isEmpty() && noteId == null) {
            if (_uiState.value.sourceUnscheduledNoteId != null) {
                _uiState.update { it.copy(sourceUnscheduledNoteId = null) }
            }
            return
        }
        _uiState.update {
            QuickAddUiState(
                input = text,
                sourceUnscheduledNoteId = noteId,
            )
        }
        onInputChanged(text)
    }

    fun onInputChanged(raw: String) {
        val bounded = PlainTextSanitizer.sanitize(raw).take(DeterministicNaturalLanguageParser.MAX_INPUT_LENGTH)
        val reqId = ++parseRequestId
        _uiState.update { it.copy(input = bounded, draft = null) }
        if (bounded.isBlank()) {
            _uiState.update { it.copy(draft = null, userOverrodeKind = false) }
            return
        }
        viewModelScope.launch {
            val parsed = parser.parse(bounded, ZonedDateTime.now())
            if (reqId != parseRequestId) return@launch
            _uiState.update { current ->
                if (current.input != bounded) return@update current
                current.copy(
                    draft = parsed,
                    selectedKind = if (current.userOverrodeKind) current.selectedKind else parsed.kind,
                )
            }
        }
    }

    fun onClearInput() {
        ++parseRequestId
        _uiState.update {
            it.copy(
                input = "",
                draft = null,
                manualDate = null,
                manualTime = null,
                userOverrodeKind = false,
            )
        }
    }

    fun onManualDateSelected(date: LocalDate) {
        _uiState.update { it.copy(manualDate = date) }
    }

    fun onManualTimeSelected(time: LocalTime) {
        _uiState.update { it.copy(manualTime = time) }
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

    /**
     * Unified 'Save to Diemleaf' handler:
     * - If the user did NOT enter any date or time (`!draft.hasExplicitDateOrTime`),
     *   sends the entered text directly to the 'Unscheduled' tab (`Unscheduled_Diemleaf/`).
     * - If the user entered a date or time, saves as a scheduled Calendar Event or Reminder.
     */
    fun onSave(onSaved: () -> Unit) {
        val state = _uiState.value
        val trimmedInput = state.input.trim()
        if (state.isSaving || trimmedInput.isEmpty()) return

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                val draft = state.draft?.takeIf { it.rawInput == trimmedInput }
                    ?: parser.parse(trimmedInput, ZonedDateTime.now())
                val effectiveState = state.copy(draft = draft)

                if (!effectiveState.hasEffectiveDateOrTime) {
                    val targetKind = if (state.selectedKind == ItemKind.EVENT) "EVENT" else "REMINDER"
                    val created = unscheduledNotesRepository.addNote(trimmedInput, targetKind = targetKind)
                    if (created != null) {
                        vaultSyncEngine.pushUnscheduledNoteAsync(created)
                        state.sourceUnscheduledNoteId?.let { oldId ->
                            if (oldId != created.id) {
                                vaultSyncEngine.deleteUnscheduledNoteFast(oldId)
                            }
                        }
                    }
                    _uiState.value = QuickAddUiState()
                    onSaved()
                    return@launch
                }

                collectionDao.insertDefaultsIfAbsent(DEFAULT_COLLECTIONS)
                val nowMs = Instant.now().toEpochMilli()
                val itemId = UUID.randomUUID().toString()
                val collectionId = if (state.selectedKind == ItemKind.EVENT) {
                    DEFAULT_CALENDAR_ID
                } else {
                    DEFAULT_INBOX_ID
                }

                val effectiveZone = effectiveState.effectiveZoneId()
                val effectiveIsAllDay = effectiveState.effectiveIsAllDay()
                val effectiveStart = effectiveState.effectiveStartInstant(effectiveZone)
                    ?: if (state.selectedKind == ItemKind.EVENT) {
                        Instant.now()
                    } else {
                        null
                    }
                val effectiveEnd = effectiveState.effectiveEndInstant(effectiveZone)
                    ?: if (state.selectedKind == ItemKind.EVENT && effectiveStart != null && !effectiveIsAllDay) {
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
                    zoneId = effectiveZone,
                    isAllDay = effectiveIsAllDay,
                    rrule = draft.rrule,
                    priority = draft.priority,
                    isFlagged = state.isPinned,
                    alerts = alerts,
                    tags = DiemleafSearchDocument.extractPlainTags(trimmedInput).toList(),
                )

                scheduleItemDao.upsertItemWithDetails(
                    item = item.toEntity(createdAtMs = nowMs, updatedAtMs = nowMs),
                    subtasks = item.toSubtaskEntities(),
                    alerts = item.toAlertEntities(),
                    tags = item.tags,
                )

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
