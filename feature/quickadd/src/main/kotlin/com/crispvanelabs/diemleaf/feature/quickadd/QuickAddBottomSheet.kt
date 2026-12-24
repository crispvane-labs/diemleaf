package com.crispvanelabs.diemleaf.feature.quickadd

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafAlertSelector
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafButtonStyles
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafDatePickerDialog
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafKeyboardDismissScope
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafPlainText
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafSetTimeDialog
import com.crispvanelabs.diemleaf.core.designsystem.dismissKeyboardOnOutsideInteraction
import com.crispvanelabs.diemleaf.core.designsystem.registerDiemleafTextFieldBounds
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTapAssistChip
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTapFilterChip
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafTapOutlinedButton
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.Priority
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickAddBottomSheet(
    onDismiss: () -> Unit,
    onBackToHomescreen: () -> Unit = onDismiss,
    initialText: String = "",
    sourceUnscheduledNoteId: String? = null,
    viewModel: QuickAddViewModel = hiltViewModel(),
) {
    LaunchedEffect(initialText, sourceUnscheduledNoteId) {
        if (initialText.isNotEmpty() || sourceUnscheduledNoteId != null) {
            viewModel.preloadFromUnscheduled(sourceUnscheduledNoteId, initialText)
        }
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    DiemleafKeyboardDismissScope { sheetRegistry ->
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .dismissKeyboardOnOutsideInteraction(sheetRegistry)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DiemleafTapOutlinedButton(
                    label = "Back",
                    onClick = onBackToHomescreen,
                    modifier = Modifier.weight(1f),
                )
                DiemleafTapOutlinedButton(
                    label = "Clear",
                    onClick = viewModel::onClearInput,
                    enabled = !state.isSaving && state.input.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                )
                DiemleafTapOutlinedButton(
                    label = if (state.isSaving) "Saving..." else "Save",
                    onClick = { viewModel.onSave(onSaved = onDismiss) },
                    enabled = !state.isSaving && state.input.trim().isNotEmpty(),
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = state.input,
                onValueChange = { viewModel.onInputChanged(DiemleafPlainText.sanitize(it)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .registerDiemleafTextFieldBounds(),
                label = { Text("Quick Add") },
                placeholder = { Text("e.g. Math study repeat daily for five occurrences at 4pm for one hour") },
                keyboardOptions = DiemleafPlainText.sentenceKeyboardOptions(),
                supportingText = {
                    val draft = state.draft
                    if (draft != null && draft.normalizedInput != draft.rawInput) {
                        Text("Recognized: ${draft.normalizedInput}")
                    } else if (state.input.isNotBlank() && !state.hasEffectiveDateOrTime) {
                        Text("No date or time entered — tapping Save will save to Unscheduled")
                    }
                },
                minLines = 2,
                maxLines = 4,
            )

            // Kind & Pin toggle chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val reminderSelected = state.selectedKind == ItemKind.REMINDER
                DiemleafTapFilterChip(
                    selected = reminderSelected,
                    onClick = { viewModel.onKindSelected(ItemKind.REMINDER) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    label = { isActive -> Text(if (isActive) "✓ Reminder" else "Reminder") },
                    leadingIcon = {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null)
                    },
                )
                val eventSelected = state.selectedKind == ItemKind.EVENT
                DiemleafTapFilterChip(
                    selected = eventSelected,
                    onClick = { viewModel.onKindSelected(ItemKind.EVENT) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    label = { isActive -> Text(if (isActive) "✓ Calendar Event" else "Calendar Event") },
                    leadingIcon = {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
                    },
                )
                DiemleafTapFilterChip(
                    selected = state.isPinned,
                    onClick = viewModel::onTogglePinned,
                    modifier = Modifier.heightIn(min = 48.dp),
                    label = { isActive -> Text(if (isActive) "✓ Pin" else "Pin") },
                    leadingIcon = {
                        Icon(
                            imageVector = if (state.isPinned) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = null,
                        )
                    },
                )
            }

            // Alerts (4 ordered high-contrast buttons: No alert, Notify with no alarm, Notify with alarm, Notify with alarm & vibration)
            DiemleafAlertSelector(
                selectedMode = state.alertOption.mode,
                onSelectMode = { mode ->
                    viewModel.onAlertOptionSelected(QuickAddAlertOption.fromDeliveryMode(mode))
                },
            )

            // Live human-in-the-loop preview & interactive date/time picker chip
            val effectiveZone = state.effectiveZoneId()
            val effectiveStart = state.effectiveStartInstant(effectiveZone)
            val effectiveEnd = state.effectiveEndInstant(effectiveZone)
            val effectiveIsAllDay = state.effectiveIsAllDay()
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val dateTimeLabel = if (effectiveStart != null) {
                    val local = effectiveStart.atZone(effectiveZone)
                    val formatted = if (effectiveIsAllDay) {
                        local.toLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
                    } else {
                        local.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
                    }
                    val durationSuffix = effectiveEnd?.let { end ->
                        val mins = Duration.between(effectiveStart, end).toMinutes()
                        if (mins > 0 && state.draft?.endInstant != null) " (${formatMinutesHuman(mins)})" else ""
                    }.orEmpty()
                    "$formatted$durationSuffix"
                } else {
                    "Pick date & time"
                }

                DiemleafTapAssistChip(
                    onClick = { showDatePicker = true },
                    label = { Text(dateTimeLabel) },
                    leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = "Pick date and time") },
                )

                state.draft?.let { draft ->
                    draft.rrule?.let { rule ->
                        DiemleafTapAssistChip(
                            onClick = {},
                            label = { Text("Repeat: ${formatRepeatChipLabel(rule)}") },
                            leadingIcon = { Icon(Icons.Outlined.Repeat, contentDescription = null) },
                        )
                    }

                    if (draft.priority != Priority.NONE) {
                        DiemleafTapAssistChip(
                            onClick = {},
                            label = { Text("Priority: ${draft.priority.name}") },
                            leadingIcon = { Icon(Icons.Outlined.Flag, contentDescription = null) },
                        )
                    }

                    if (draft.alertOffsetsMinutes.isNotEmpty()) {
                        val label = draft.alertOffsetsMinutes.joinToString(", ") {
                            "${formatMinutesHuman((-it).toLong())} before"
                        }
                        DiemleafTapAssistChip(
                            onClick = {},
                            label = { Text(label) },
                            leadingIcon = { Icon(Icons.Outlined.Alarm, contentDescription = null) },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
    }

    if (showDatePicker) {
        val effectiveZone = state.effectiveZoneId()
        val initialDate = state.effectiveStartInstant(effectiveZone)
            ?.atZone(effectiveZone)
            ?.toLocalDate()
            ?: LocalDate.now(effectiveZone)
        DiemleafDatePickerDialog(
            initialDate = initialDate,
            onDateSelected = { pickedDate ->
                viewModel.onManualDateSelected(pickedDate)
                showDatePicker = false
                showTimePicker = true
            },
            onDismiss = { showDatePicker = false },
        )
    }

    if (showTimePicker) {
        val effectiveZone = state.effectiveZoneId()
        val initialTime = state.effectiveStartInstant(effectiveZone)
            ?.atZone(effectiveZone)
            ?.toLocalTime()
            ?: LocalTime.now(effectiveZone).withSecond(0).withNano(0)
        DiemleafSetTimeDialog(
            initialTime = initialTime,
            onTimeConfirmed = { pickedTime ->
                viewModel.onManualTimeSelected(pickedTime)
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false },
        )
    }
}

private fun formatRepeatChipLabel(rrule: String): String {
    val parts = rrule.split(";").associate {
        val idx = it.indexOf('=')
        if (idx > 0) it.substring(0, idx) to it.substring(idx + 1) else it to ""
    }
    val freqWord = when (parts["FREQ"]) {
        "DAILY" -> "Daily"
        "WEEKLY" -> "Weekly"
        "MONTHLY" -> "Monthly"
        "YEARLY" -> "Yearly"
        else -> rrule
    }
    val countSuffix = parts["COUNT"]?.let { " ($it times)" }.orEmpty()
    return "$freqWord$countSuffix"
}

private fun formatMinutesHuman(totalMinutes: Long): String = when {
    totalMinutes >= 1440L && totalMinutes % 1440L == 0L -> {
        val days = totalMinutes / 1440L
        if (days == 1L) "1 day" else "$days days"
    }
    totalMinutes >= 60L && totalMinutes % 60L == 0L -> {
        val hours = totalMinutes / 60L
        if (hours == 1L) "1 hour" else "$hours hours"
    }
    totalMinutes == 1L -> "1 minute"
    else -> "$totalMinutes minutes"
}
