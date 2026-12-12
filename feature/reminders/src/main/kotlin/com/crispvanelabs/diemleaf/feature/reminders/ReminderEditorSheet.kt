package com.crispvanelabs.diemleaf.feature.reminders

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.database.dao.CollectionDao
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.entity.CollectionEntity
import com.crispvanelabs.diemleaf.core.database.mapper.toAlertEntities
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.database.mapper.toEntity
import com.crispvanelabs.diemleaf.core.database.mapper.toSubtaskEntities
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafButtonStyles
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafSetTimeDialog
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.model.AlertRule
import com.crispvanelabs.diemleaf.core.model.DeliveryMode
import com.crispvanelabs.diemleaf.core.model.RecurrenceFrequency
import com.crispvanelabs.diemleaf.core.model.RecurrenceRule
import com.crispvanelabs.diemleaf.core.model.ScheduleItem
import com.crispvanelabs.diemleaf.core.nlp.EnglishNumberWordNormalizer
import com.crispvanelabs.diemleaf.core.scheduling.ImmediateAlarmCoordinator
import com.crispvanelabs.diemleaf.core.scheduling.RecurrenceHorizonWorker
import com.crispvanelabs.diemleaf.core.scheduling.SystemClockMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

private val REMINDER_STAR_YELLOW = Color(0xFFFFC107)

enum class ReminderAlertOption(val label: String, val deliveryMode: DeliveryMode) {
    NO_ALERT("No alert", DeliveryMode.NONE),
    SILENT_POPUP("Alert at due time with pop up notification (non-audible alarm)", DeliveryMode.SILENT_POPUP),
    AUDIBLE_ALARM("Alert at due time with pop up notification (auto trigger audible alarm)", DeliveryMode.AUDIBLE_ALARM),
    AUDIBLE_VIBRATE_ALARM("Notification pop up with audible alarm and phone vibration", DeliveryMode.AUDIBLE_VIBRATE_ALARM),
}

enum class ReminderRepeatOption(val label: String, val freq: RecurrenceFrequency?) {
    NONE("Does not repeat", null),
    DAILY("Repeat everyday", RecurrenceFrequency.DAILY),
    WEEKLY("Repeat every week", RecurrenceFrequency.WEEKLY),
    MONTHLY("Repeat every month", RecurrenceFrequency.MONTHLY),
    YEARLY("Repeat every year", RecurrenceFrequency.YEARLY),
}

data class ReminderEditorUiState(
    val itemId: String = "",
    val isPinned: Boolean = false,
    val title: String = "",
    val hasSchedule: Boolean = false,
    val dueDate: LocalDate = LocalDate.now(),
    val dueTime: LocalTime = LocalTime.of(9, 0),
    val zoneId: ZoneId = ZoneId.systemDefault(),
    val repeatOption: ReminderRepeatOption = ReminderRepeatOption.NONE,
    val limitOccurrences: Boolean = false,
    val occurrencesText: String = "5",
    val alertOption: ReminderAlertOption = ReminderAlertOption.SILENT_POPUP,
    val tags: List<String> = emptyList(),
    val newTagInput: String = "",
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class ReminderEditorViewModel @Inject constructor(
    private val collectionDao: CollectionDao,
    private val scheduleItemDao: ScheduleItemDao,
    private val vaultSyncEngine: MarkdownVaultSyncEngine,
    private val immediateAlarmCoordinator: ImmediateAlarmCoordinator,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReminderEditorUiState())
    val uiState: StateFlow<ReminderEditorUiState> = _uiState.asStateFlow()

    val allKnownTags: StateFlow<List<String>> = scheduleItemDao.observeAllTagNames()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var loadedBaseItem: ScheduleItem? = null
    private var loadedCreatedAtMs: Long = 0L

    fun loadReminder(itemId: String) {
        viewModelScope.launch {
            val details = scheduleItemDao.getById(itemId) ?: return@launch
            val domain = details.toDomain()
            loadedBaseItem = domain
            loadedCreatedAtMs = details.item.createdAtMs

            val zone = domain.zoneId
            val hasSched = domain.startInstant != null
            val dueZdt = (domain.startInstant ?: Instant.now().plusSeconds(3600)).atZone(zone)

            val alertOpt = when {
                domain.alerts.any { it.deliveryMode == DeliveryMode.NONE } ->
                    ReminderAlertOption.NO_ALERT
                domain.alerts.any { it.deliveryMode == DeliveryMode.AUDIBLE_VIBRATE_ALARM } ->
                    ReminderAlertOption.AUDIBLE_VIBRATE_ALARM
                domain.alerts.any {
                    it.deliveryMode == DeliveryMode.AUDIBLE_ALARM ||
                        it.deliveryMode == DeliveryMode.HIGH_PRIORITY_ALERT
                } -> ReminderAlertOption.AUDIBLE_ALARM
                else -> ReminderAlertOption.SILENT_POPUP
            }

            val parsedRule = domain.rrule?.let { runCatching { RecurrenceRule.parse(it) }.getOrNull() }
            val repeatOpt = when (parsedRule?.frequency) {
                RecurrenceFrequency.DAILY -> ReminderRepeatOption.DAILY
                RecurrenceFrequency.WEEKLY -> ReminderRepeatOption.WEEKLY
                RecurrenceFrequency.MONTHLY -> ReminderRepeatOption.MONTHLY
                RecurrenceFrequency.YEARLY -> ReminderRepeatOption.YEARLY
                null -> ReminderRepeatOption.NONE
            }

            _uiState.value = ReminderEditorUiState(
                itemId = domain.id,
                isPinned = domain.isFlagged,
                title = domain.title,
                hasSchedule = hasSched,
                dueDate = dueZdt.toLocalDate(),
                dueTime = dueZdt.toLocalTime().withSecond(0).withNano(0),
                zoneId = zone,
                repeatOption = repeatOpt,
                limitOccurrences = parsedRule?.count != null,
                occurrencesText = (parsedRule?.count ?: 5).toString(),
                alertOption = alertOpt,
                tags = domain.tags,
            )
        }
    }

    fun onTogglePinned() {
        val next = !_uiState.value.isPinned
        _uiState.update { it.copy(isPinned = next) }
        val itemId = _uiState.value.itemId
        if (itemId.isNotBlank()) {
            viewModelScope.launch {
                scheduleItemDao.setPinned(itemId, next, Instant.now().toEpochMilli())
                vaultSyncEngine.pushItemToMarkdownAsync(itemId)
            }
        }
    }

    fun onTitleChanged(raw: String) {
        _uiState.update { it.copy(title = raw, errorMessage = null) }
    }

    fun onHasScheduleChanged(enabled: Boolean) {
        _uiState.update { it.copy(hasSchedule = enabled) }
    }

    fun onDueDateSelected(date: LocalDate) {
        _uiState.update { it.copy(dueDate = date, hasSchedule = true) }
    }

    fun onDueTimeSelected(time: LocalTime) {
        _uiState.update { it.copy(dueTime = time, hasSchedule = true) }
    }

    fun onSyncDeviceZone() {
        _uiState.update { it.copy(zoneId = ZoneId.systemDefault()) }
    }

    fun onRepeatSelected(option: ReminderRepeatOption) {
        _uiState.update { it.copy(repeatOption = option, errorMessage = null) }
    }

    fun onLimitOccurrencesChanged(limited: Boolean) {
        _uiState.update { it.copy(limitOccurrences = limited, errorMessage = null) }
    }

    fun onOccurrencesTextChanged(raw: String) {
        _uiState.update { it.copy(occurrencesText = raw.take(36), limitOccurrences = true, errorMessage = null) }
    }

    fun onAlertSelected(option: ReminderAlertOption) {
        _uiState.update { it.copy(alertOption = option) }
    }

    fun onNewTagInputChanged(raw: String) {
        _uiState.update { it.copy(newTagInput = raw) }
    }

    fun onAddTagFromInput() {
        val clean = _uiState.value.newTagInput.trim().removePrefix("#").lowercase()
        if (clean.isBlank()) return
        _uiState.update { state ->
            state.copy(
                tags = (state.tags + clean).distinct(),
                newTagInput = "",
            )
        }
    }

    fun onToggleTag(tag: String) {
        val clean = tag.trim().removePrefix("#").lowercase()
        _uiState.update { state ->
            val next = if (clean in state.tags) state.tags - clean else state.tags + clean
            state.copy(tags = next)
        }
    }

    fun onSave(onCompleted: () -> Unit) {
        val state = _uiState.value
        val base = loadedBaseItem ?: return
        val cleanTitle = state.title.trim()
        if (cleanTitle.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Title must not be empty") }
            return
        }

        val countLimit = if (state.hasSchedule && state.repeatOption != ReminderRepeatOption.NONE && state.limitOccurrences) {
            val parsed = EnglishNumberWordNormalizer.parseNumberOrWords(state.occurrencesText)
            if (parsed == null || parsed !in 1..RecurrenceRule.MAX_USER_OCCURRENCE_COUNT) {
                _uiState.update {
                    it.copy(
                        errorMessage = "Enter a valid occurrence count between 1 and ${RecurrenceRule.MAX_USER_OCCURRENCE_COUNT} (e.g. 5 or five)."
                    )
                }
                return
            }
            parsed
        } else {
            null
        }

        val startInstant = if (state.hasSchedule) {
            ZonedDateTime.of(state.dueDate, state.dueTime, state.zoneId).toInstant()
        } else {
            null
        }
        val rrule = if (state.hasSchedule && state.repeatOption.freq != null) {
            RecurrenceRule(
                frequency = state.repeatOption.freq,
                count = countLimit,
            ).toRRuleString()
        } else {
            null
        }

        val alerts = listOf(
            AlertRule(
                id = "${base.id}-alert-0",
                offsetMinutes = 0,
                deliveryMode = state.alertOption.deliveryMode,
            )
        )

        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                collectionDao.insertDefaultsIfAbsent(
                    listOf(
                        CollectionEntity("inbox", "Inbox", "primary", "inbox", 0),
                        CollectionEntity("personal", "Personal", "secondary", "calendar", 1),
                    )
                )
                val updated = base.copy(
                    title = cleanTitle,
                    startInstant = startInstant,
                    endInstant = if (startInstant == null) null else base.endInstant?.takeIf { !it.isBefore(startInstant) },
                    zoneId = state.zoneId,
                    isAllDay = false,
                    rrule = rrule,
                    isFlagged = state.isPinned,
                    tags = state.tags,
                    alerts = alerts,
                )
                val nowMs = Instant.now().toEpochMilli()
                val createdMs = if (loadedCreatedAtMs > 0L) loadedCreatedAtMs else nowMs
                scheduleItemDao.upsertItemWithDetails(
                    item = updated.toEntity(createdAtMs = createdMs, updatedAtMs = nowMs),
                    subtasks = updated.toSubtaskEntities(),
                    alerts = updated.toAlertEntities(),
                    tags = updated.tags,
                )
                vaultSyncEngine.pushItemToMarkdownAsync(updated.id)
                immediateAlarmCoordinator.rescheduleAllNow()
                RecurrenceHorizonWorker.enqueueImmediate(appContext)
                onCompleted()
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun onConfirmDelete(onCompleted: () -> Unit) {
        val itemId = _uiState.value.itemId
        if (itemId.isBlank() || _uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                vaultSyncEngine.deleteItemEverywhere(itemId)
                onCompleted()
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReminderEditorSheet(
    reminderId: String,
    onDismiss: () -> Unit,
    viewModel: ReminderEditorViewModel = hiltViewModel(),
) {
    LaunchedEffect(reminderId) {
        viewModel.loadReminder(reminderId)
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val allKnownTags by viewModel.allKnownTags.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var repeatMenuExpanded by remember { mutableStateOf(false) }
    var alertMenuExpanded by remember { mutableStateOf(false) }
    var showConfirmDeleteMenu by remember { mutableStateOf(false) }

    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val timeFormatter = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Edit Reminder",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close")
                }
            }

            // Pinned button (yellow star when pinned)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.isPinned) {
                    OutlinedButton(
                        onClick = viewModel::onTogglePinned,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = "Pinned",
                            tint = REMINDER_STAR_YELLOW,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = viewModel::onTogglePinned,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Pinned")
                    }
                }
            }

            OutlinedTextField(
                value = state.title,
                onValueChange = { viewModel.onTitleChanged(com.crispvanelabs.diemleaf.core.designsystem.DiemleafPlainText.sanitize(it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Edit reminder title") },
                keyboardOptions = com.crispvanelabs.diemleaf.core.designsystem.DiemleafPlainText.sentenceKeyboardOptions(),
                singleLine = true,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Schedule date & time",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Switch(
                    checked = state.hasSchedule,
                    onCheckedChange = viewModel::onHasScheduleChanged,
                )
            }

            if (state.hasSchedule) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(state.dueDate.format(dateFormatter))
                    }
                    OutlinedButton(
                        onClick = { showTimePicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Outlined.AccessTime, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(state.dueTime.format(timeFormatter))
                    }
                }

                val zoneDesc = remember(state.zoneId, state.dueDate, state.dueTime) {
                    val inst = ZonedDateTime.of(state.dueDate, state.dueTime, state.zoneId).toInstant()
                    SystemClockMonitor.describeZoneAt(state.zoneId, inst)
                }
                OutlinedButton(
                    onClick = viewModel::onSyncDeviceZone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Outlined.Public, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(zoneDesc, modifier = Modifier.weight(1f))
                }

                // Repeat
                Text(
                    text = "Repeat",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { repeatMenuExpanded = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text(state.repeatOption.label, modifier = Modifier.weight(1f))
                        Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = repeatMenuExpanded,
                        onDismissRequest = { repeatMenuExpanded = false },
                    ) {
                        ReminderRepeatOption.entries.forEach { opt ->
                            val isOptSelected = opt == state.repeatOption
                            DropdownMenuItem(
                                text = { Text(if (isOptSelected) "✓ ${opt.label}" else opt.label) },
                                onClick = {
                                    viewModel.onRepeatSelected(opt)
                                    repeatMenuExpanded = false
                                },
                            )
                        }
                    }
                }

                if (state.repeatOption != ReminderRepeatOption.NONE) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.onLimitOccurrencesChanged(false) },
                    ) {
                        RadioButton(
                            selected = !state.limitOccurrences,
                            onClick = { viewModel.onLimitOccurrencesChanged(false) },
                        )
                        Text("Ends: Never", style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        RadioButton(
                            selected = state.limitOccurrences,
                            onClick = { viewModel.onLimitOccurrencesChanged(true) },
                        )
                        Text("After", style = MaterialTheme.typography.bodyMedium)
                        OutlinedTextField(
                            value = state.occurrencesText,
                            onValueChange = { viewModel.onOccurrencesTextChanged(com.crispvanelabs.diemleaf.core.designsystem.DiemleafPlainText.sanitize(it)) },
                            modifier = Modifier.width(120.dp),
                            placeholder = { Text("5 or five") },
                            keyboardOptions = com.crispvanelabs.diemleaf.core.designsystem.DiemleafPlainText.sentenceKeyboardOptions(),
                            singleLine = true,
                        )
                        Text("occurrences", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // Alert dropdown (all 4 options including audible alarm + phone vibration, max 5m)
            Text(
                text = "Alert:",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { alertMenuExpanded = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    ) {
                    Text(state.alertOption.label, modifier = Modifier.weight(1f))
                    Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
                }
                DropdownMenu(
                    expanded = alertMenuExpanded,
                    onDismissRequest = { alertMenuExpanded = false },
                ) {
                    ReminderAlertOption.entries.forEach { opt ->
                        val isOptSelected = opt == state.alertOption
                        DropdownMenuItem(
                            text = { Text(if (isOptSelected) "✓ ${opt.label}" else opt.label) },
                            onClick = {
                                viewModel.onAlertSelected(opt)
                                alertMenuExpanded = false
                            },
                        )
                    }
                }
            }

            // Tags System for Reminders & Integrated filtering
            Text(
                text = "Tags",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = state.newTagInput,
                    onValueChange = { viewModel.onNewTagInputChanged(com.crispvanelabs.diemleaf.core.designsystem.DiemleafPlainText.sanitize(it)) },
                    modifier = Modifier.weight(1f),
                    label = { Text("Add tag (e.g. school, homework)") },
                    keyboardOptions = com.crispvanelabs.diemleaf.core.designsystem.DiemleafPlainText.sentenceKeyboardOptions(),
                    singleLine = true,
                )
                OutlinedButton(
                    onClick = viewModel::onAddTagFromInput,
                    colors = DiemleafButtonStyles.outlinedActionColors(),
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Add")
                }
            }
            val combinedTagPool = (state.tags + allKnownTags).distinct()
            if (combinedTagPool.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    combinedTagPool.forEach { tag ->
                        val isSelected = tag in state.tags
                        InputChip(
                            selected = isSelected,
                            onClick = { viewModel.onToggleTag(tag) },
                            colors = DiemleafButtonStyles.tagInputChipColors(),
                            border = DiemleafButtonStyles.crispOutlineBorder(if (isSelected) 2.dp else 1.dp),
                            modifier = Modifier.heightIn(min = 40.dp),
                            label = {
                                Text(
                                    text = if (isSelected) "✓ #$tag" else "#$tag",
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                        )
                    }
                }
            }

            state.errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            HorizontalDivider()

            // Near-instant Two-step fail-safe Delete button ("Delete" -> "Confirm Deletion") + Save (identical crisp outline)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { showConfirmDeleteMenu = true },
                        enabled = !state.isBusy,
                        colors = DiemleafButtonStyles.outlinedDeleteColors(),
                        border = DiemleafButtonStyles.crispOutlineBorder(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp),
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Delete")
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
                                viewModel.onConfirmDelete(onCompleted = onDismiss)
                            },
                        )
                    }
                }

                OutlinedButton(
                    onClick = { viewModel.onSave(onCompleted = onDismiss) },
                    enabled = !state.isBusy,
                    colors = DiemleafButtonStyles.outlinedActionColors(),
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp),
                ) {
                    Text(if (state.isBusy) "Saving..." else "Save")
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showDatePicker) {
        val initialMs = state.dueDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val dpState = rememberDatePickerState(initialSelectedDateMillis = initialMs)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dpState.selectedDateMillis?.let { ms ->
                            val picked = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                            viewModel.onDueDateSelected(picked)
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = dpState)
        }
    }

    if (showTimePicker) {
        DiemleafSetTimeDialog(
            initialTime = state.dueTime,
            onTimeConfirmed = { picked ->
                viewModel.onDueTimeSelected(picked)
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false },
        )
    }
}
