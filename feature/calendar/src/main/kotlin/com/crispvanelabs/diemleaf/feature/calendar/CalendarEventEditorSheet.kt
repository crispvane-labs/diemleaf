package com.crispvanelabs.diemleaf.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

private enum class ActiveDateTarget {
    NONE,
    START_DATE,
    END_DATE,
    UNTIL_DATE,
}

private enum class ActiveTimeTarget {
    NONE,
    START_TIME,
    END_TIME,
}

private val WEEK_ROW_DAYS = listOf(
    DayOfWeek.SUNDAY to "S",
    DayOfWeek.MONDAY to "M",
    DayOfWeek.TUESDAY to "T",
    DayOfWeek.WEDNESDAY to "W",
    DayOfWeek.THURSDAY to "T",
    DayOfWeek.FRIDAY to "F",
    DayOfWeek.SATURDAY to "S",
)

private val MONTH_LABELS = listOf(
    1 to "Jan",
    2 to "Feb",
    3 to "Mar",
    4 to "Apr",
    5 to "May",
    6 to "Jun",
    7 to "Jul",
    8 to "Aug",
    9 to "Sept",
    10 to "Oct",
    11 to "Nov",
    12 to "Dec",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CalendarEventEditorSheet(
    eventId: String,
    onDismiss: () -> Unit,
    viewModel: CalendarEventEditorViewModel = hiltViewModel(),
) {
    LaunchedEffect(eventId) {
        viewModel.loadEvent(eventId)
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val allKnownTags by viewModel.allKnownTags.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var activeDateTarget by remember { mutableStateOf(ActiveDateTarget.NONE) }
    var activeTimeTarget by remember { mutableStateOf(ActiveTimeTarget.NONE) }
    var showZonePicker by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Edit Calendar Event",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close editor")
                }
            }

            // 1. Edit calendar title
            OutlinedTextField(
                value = state.title,
                onValueChange = viewModel::onTitleChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Calendar title") },
                singleLine = true,
            )

            // 2a. Start Date & 2b. Start Time
            Text(
                text = "Start",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { activeDateTarget = ActiveDateTarget.START_DATE },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(state.startDate.format(dateFormatter))
                }
                OutlinedButton(
                    onClick = { activeTimeTarget = ActiveTimeTarget.START_TIME },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Outlined.AccessTime, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(state.startTime.format(timeFormatter))
                }
            }

            // 3. Duration: empty textbox accepting plain English words only -> auto updates End Date/Time
            OutlinedTextField(
                value = state.durationPlainEnglish,
                onValueChange = viewModel::onDurationPlainEnglishChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Duration (plain English words)") },
                placeholder = { Text("e.g. one hour, forty five minutes") },
                supportingText = {
                    val mins = state.durationRecognizedMinutes
                    if (mins != null) {
                        Text("Auto-updated end date/time (+$mins minutes)")
                    } else {
                        Text("Type duration in English words to auto-calculate end date & time")
                    }
                },
                singleLine = true,
            )

            // 4a. End Date & 4b. End Time
            Text(
                text = "End",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { activeDateTarget = ActiveDateTarget.END_DATE },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(state.endDate.format(dateFormatter))
                }
                OutlinedButton(
                    onClick = { activeTimeTarget = ActiveTimeTarget.END_TIME },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Outlined.AccessTime, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(state.endTime.format(timeFormatter))
                }
            }

            // 5. Region / Time Zone
            Text(
                text = "Region / Time Zone",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            val zoneOffset = remember(state.zoneId) {
                state.zoneId.rules.getOffset(Instant.now()).id
            }
            OutlinedButton(
                onClick = { showZonePicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Icon(Icons.Outlined.Public, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${state.zoneId.id} (UTC$zoneOffset)",
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
            }

            // 6. Recurrence
            Text(
                text = "Recurrence",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            SimpleDropdownSelector(
                selectedLabel = state.recurrencePreset.label,
                options = RecurrencePreset.entries,
                optionLabel = { it.label },
                onSelect = viewModel::onRecurrencePresetSelected,
            )

            if (state.recurrencePreset == RecurrencePreset.CUSTOM) {
                CustomRecurrenceSection(
                    state = state,
                    dateFormatter = dateFormatter,
                    onIntervalChanged = viewModel::onCustomIntervalChanged,
                    onUnitSelected = viewModel::onCustomUnitSelected,
                    onToggleWeekDay = viewModel::onToggleWeekDay,
                    onMonthlySubModeSelected = viewModel::onMonthlySubModeSelected,
                    onToggleMonthDay = viewModel::onToggleMonthDay,
                    onToggleYearMonth = viewModel::onToggleYearMonth,
                    onYearlyUseOrdinalChanged = viewModel::onYearlyUseOrdinalChanged,
                    onOrdinalSelected = viewModel::onOrdinalPositionSelected,
                    onRelativeDayUnitSelected = viewModel::onRelativeDayUnitSelected,
                    onEndModeSelected = viewModel::onEndModeSelected,
                    onOpenUntilDateWidget = { activeDateTarget = ActiveDateTarget.UNTIL_DATE },
                    onOccurrencesChanged = viewModel::onEndOccurrencesChanged,
                )
            }

            // 7. Alert Dropdown Menu (exact 3 options)
            Text(
                text = "Alert:",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            SimpleDropdownSelector(
                selectedLabel = state.alertOption.label,
                options = EventAlertOption.entries,
                optionLabel = { it.label },
                onSelect = viewModel::onAlertOptionSelected,
            )

            // 8. Tags System
            Text(
                text = "Tags",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = state.newTagInput,
                    onValueChange = viewModel::onNewTagInputChanged,
                    modifier = Modifier.weight(1f),
                    label = { Text("Add tag (e.g. work, health)") },
                    singleLine = true,
                )
                OutlinedButton(
                    onClick = viewModel::onAddTagFromInput,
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
                            modifier = Modifier.heightIn(min = 40.dp),
                            label = { Text("#$tag") },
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

            // 9. Delete and Save buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = { viewModel.onDelete(onCompleted = onDismiss) },
                    enabled = !state.isBusy,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp),
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Delete")
                }

                Button(
                    onClick = { viewModel.onSave(onCompleted = onDismiss) },
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp),
                ) {
                    Text(if (state.isBusy) "Saving..." else "Save")
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }

    // Calendar Month Widget Date Picker Dialog (used for Start Date, End Date, and Custom Recurrence Until Y Date)
    if (activeDateTarget != ActiveDateTarget.NONE) {
        val initialDate = when (activeDateTarget) {
            ActiveDateTarget.START_DATE -> state.startDate
            ActiveDateTarget.END_DATE -> state.endDate
            ActiveDateTarget.UNTIL_DATE -> state.endUntilDate
            ActiveDateTarget.NONE -> LocalDate.now()
        }
        CalendarMonthWidgetDialog(
            initialDate = initialDate,
            onDateSelected = { picked ->
                when (activeDateTarget) {
                    ActiveDateTarget.START_DATE -> viewModel.onStartDateChanged(picked)
                    ActiveDateTarget.END_DATE -> viewModel.onEndDateChanged(picked)
                    ActiveDateTarget.UNTIL_DATE -> viewModel.onEndUntilDateSelected(picked)
                    ActiveDateTarget.NONE -> Unit
                }
                activeDateTarget = ActiveDateTarget.NONE
            },
            onDismiss = { activeDateTarget = ActiveDateTarget.NONE },
        )
    }

    // Time Picker Dialog
    if (activeTimeTarget != ActiveTimeTarget.NONE) {
        val initialTime = if (activeTimeTarget == ActiveTimeTarget.START_TIME) {
            state.startTime
        } else {
            state.endTime
        }
        val pickerState = rememberTimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
        )
        AlertDialog(
            onDismissRequest = { activeTimeTarget = ActiveTimeTarget.NONE },
            confirmButton = {
                TextButton(
                    onClick = {
                        val picked = LocalTime.of(pickerState.hour, pickerState.minute)
                        if (activeTimeTarget == ActiveTimeTarget.START_TIME) {
                            viewModel.onStartTimeChanged(picked)
                        } else {
                            viewModel.onEndTimeChanged(picked)
                        }
                        activeTimeTarget = ActiveTimeTarget.NONE
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeTimeTarget = ActiveTimeTarget.NONE }) {
                    Text("Cancel")
                }
            },
            text = {
                TimePicker(state = pickerState)
            },
        )
    }

    // Searchable Region / Time Zone Dialog
    if (showZonePicker) {
        TimeZonePickerDialog(
            currentZone = state.zoneId,
            onZonePicked = { picked ->
                viewModel.onZoneSelected(picked)
                showZonePicker = false
            },
            onDismiss = { showZonePicker = false },
        )
    }
}

@Composable
private fun CustomRecurrenceSection(
    state: CalendarEventEditorUiState,
    dateFormatter: DateTimeFormatter,
    onIntervalChanged: (String) -> Unit,
    onUnitSelected: (CustomUnit) -> Unit,
    onToggleWeekDay: (DayOfWeek) -> Unit,
    onMonthlySubModeSelected: (MonthlySubMode) -> Unit,
    onToggleMonthDay: (Int) -> Unit,
    onToggleYearMonth: (Int) -> Unit,
    onYearlyUseOrdinalChanged: (Boolean) -> Unit,
    onOrdinalSelected: (OrdinalPosition) -> Unit,
    onRelativeDayUnitSelected: (RelativeDayUnit) -> Unit,
    onEndModeSelected: (RecurrenceEndMode) -> Unit,
    onOpenUntilDateWidget: () -> Unit,
    onOccurrencesChanged: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Repeats every [X] [day | week | month | year]
            Text(
                text = "Repeats every",
                style = MaterialTheme.typography.titleSmall,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = state.customIntervalText,
                    onValueChange = onIntervalChanged,
                    modifier = Modifier.width(90.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                val intervalNum = state.customIntervalText.toIntOrNull() ?: 1
                Box(modifier = Modifier.weight(1f)) {
                    SimpleDropdownSelector(
                        selectedLabel = if (intervalNum == 1) state.customUnit.singular else state.customUnit.plural,
                        options = CustomUnit.entries,
                        optionLabel = { if (intervalNum == 1) it.singular else it.plural },
                        onSelect = onUnitSelected,
                    )
                }
            }

            // Weekly sub-feature: S M T W T F S spaced cubes with four rounded corners
            if (state.customUnit == CustomUnit.WEEK) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WEEK_ROW_DAYS.forEach { (dow, letter) ->
                        val isSelected = dow in state.customWeekDays
                        val cubeShape = RoundedCornerShape(10.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(cubeShape)
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                                .clickable { onToggleWeekDay(dow) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = letter,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                    }
                }
            }

            // Monthly sub-features (Diemleaf distinct segmented-pill & spaced-cube layout)
            if (state.customUnit == CustomUnit.MONTH) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = state.monthlySubMode == MonthlySubMode.EACH_DAY_NUMBERS,
                        onClick = { onMonthlySubModeSelected(MonthlySubMode.EACH_DAY_NUMBERS) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp),
                        label = { Text("Calendar dates") },
                    )
                    FilterChip(
                        selected = state.monthlySubMode == MonthlySubMode.ON_THE_ORDINAL,
                        onClick = { onMonthlySubModeSelected(MonthlySubMode.ON_THE_ORDINAL) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp),
                        label = { Text("Relative weekday") },
                    )
                }

                if (state.monthlySubMode == MonthlySubMode.EACH_DAY_NUMBERS) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (rowIdx in 0 until 5) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                for (colIdx in 0 until 7) {
                                    val dayNum = rowIdx * 7 + colIdx + 1
                                    if (dayNum <= 31) {
                                        val isSelected = dayNum in state.customMonthDays
                                        val shape = RoundedCornerShape(8.dp)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(40.dp)
                                                .clip(shape)
                                                .background(
                                                    if (isSelected) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                                )
                                                .clickable { onToggleMonthDay(dayNum) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = dayNum.toString(),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.weight(1f).height(40.dp))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    OrdinalPatternSelector(
                        ordinal = state.ordinalPosition,
                        dayUnit = state.relativeDayUnit,
                        onOrdinalSelected = onOrdinalSelected,
                        onDayUnitSelected = onRelativeDayUnitSelected,
                    )
                }
            }

            // Yearly sub-features (Diemleaf distinct spaced pill-chip 3x4 month selector + switch)
            if (state.customUnit == CustomUnit.YEAR) {
                Text(
                    text = "Active months",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (rowIdx in 0 until 4) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            for (colIdx in 0 until 3) {
                                val (monthNum, label) = MONTH_LABELS[rowIdx * 3 + colIdx]
                                val isSelected = monthNum in state.customYearMonths
                                val shape = RoundedCornerShape(10.dp)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .clip(shape)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceContainerHigh
                                        )
                                        .clickable { onToggleYearMonth(monthNum) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Use relative weekday pattern",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = state.yearlyUseOrdinal,
                        onCheckedChange = onYearlyUseOrdinalChanged,
                    )
                }

                if (state.yearlyUseOrdinal) {
                    OrdinalPatternSelector(
                        ordinal = state.ordinalPosition,
                        dayUnit = state.relativeDayUnit,
                        onOrdinalSelected = onOrdinalSelected,
                        onDayUnitSelected = onRelativeDayUnitSelected,
                    )
                }
            }

            HorizontalDivider()

            // Ends: Never | On Y date (opens Calendar Month Widget) | After Z occurrences
            Text(
                text = "Ends",
                style = MaterialTheme.typography.titleSmall,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEndModeSelected(RecurrenceEndMode.NEVER) },
            ) {
                RadioButton(
                    selected = state.endMode == RecurrenceEndMode.NEVER,
                    onClick = { onEndModeSelected(RecurrenceEndMode.NEVER) },
                )
                Text("Never", style = MaterialTheme.typography.bodyMedium)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                RadioButton(
                    selected = state.endMode == RecurrenceEndMode.ON_DATE,
                    onClick = { onEndModeSelected(RecurrenceEndMode.ON_DATE) },
                )
                Text("On", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(
                    onClick = {
                        onEndModeSelected(RecurrenceEndMode.ON_DATE)
                        onOpenUntilDateWidget()
                    },
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(state.endUntilDate.format(dateFormatter))
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                RadioButton(
                    selected = state.endMode == RecurrenceEndMode.AFTER_OCCURRENCES,
                    onClick = { onEndModeSelected(RecurrenceEndMode.AFTER_OCCURRENCES) },
                )
                Text("After", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = state.endOccurrencesText,
                    onValueChange = onOccurrencesChanged,
                    modifier = Modifier.width(86.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Text("occurrences", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun OrdinalPatternSelector(
    ordinal: OrdinalPosition,
    dayUnit: RelativeDayUnit,
    onOrdinalSelected: (OrdinalPosition) -> Unit,
    onDayUnitSelected: (RelativeDayUnit) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Pattern position & day type",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                SimpleDropdownSelector(
                    selectedLabel = ordinal.label,
                    options = OrdinalPosition.entries,
                    optionLabel = { it.label },
                    onSelect = onOrdinalSelected,
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                SimpleDropdownSelector(
                    selectedLabel = dayUnit.label,
                    options = RelativeDayUnit.entries,
                    optionLabel = { it.label },
                    onSelect = onDayUnitSelected,
                )
            }
        }
    }
}

@Composable
private fun <T> SimpleDropdownSelector(
    selectedLabel: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text(
                text = selectedLabel,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

/**
 * Interactive Calendar Month Widget Dialog: lets the user browse months and tap on a
 * calendar date cell to select and immediately prefill the field.
 */
@Composable
private fun CalendarMonthWidgetDialog(
    initialDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    var displayedMonth by remember(initialDate) { mutableStateOf(YearMonth.from(initialDate)) }
    val today = LocalDate.now()

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { displayedMonth = displayedMonth.minusMonths(1) }) {
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                        contentDescription = "Previous month",
                    )
                }
                Text(
                    text = displayedMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                    style = MaterialTheme.typography.titleMedium,
                )
                IconButton(onClick = { displayedMonth = displayedMonth.plusMonths(1) }) {
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = "Next month",
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    DayOfWeek.entries.forEach { dow ->
                        Text(
                            text = dow.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                val firstDay = displayedMonth.atDay(1)
                val leadingEmpty = firstDay.dayOfWeek.value - 1
                val daysInMonth = displayedMonth.lengthOfMonth()
                val totalCells = ((leadingEmpty + daysInMonth + 6) / 7) * 7

                for (week in 0 until (totalCells / 7)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (col in 0 until 7) {
                            val dayNum = week * 7 + col - leadingEmpty + 1
                            if (dayNum in 1..daysInMonth) {
                                val date = displayedMonth.atDay(dayNum)
                                val isSelected = date == initialDate
                                val isToday = date == today
                                val shape = RoundedCornerShape(8.dp)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .clip(shape)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceContainerHigh
                                        )
                                        .then(
                                            if (isToday && !isSelected) {
                                                Modifier.border(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.primary,
                                                    shape,
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable { onDateSelected(date) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f).height(40.dp))
                            }
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun TimeZonePickerDialog(
    currentZone: ZoneId,
    onZonePicked: (ZoneId) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val allZones = remember { ZoneId.getAvailableZoneIds().sorted() }
    val filtered = remember(query) {
        if (query.isBlank()) allZones
        else allZones.filter { it.contains(query.trim(), ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        title = { Text("Select Region / Time Zone") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Search city or region") },
                    singleLine = true,
                )
                LazyColumn(modifier = Modifier.height(280.dp)) {
                    items(filtered, key = { it }) { zoneStr ->
                        val isCurrent = zoneStr == currentZone.id
                        Surface(
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onZonePicked(ZoneId.of(zoneStr)) },
                        ) {
                            Text(
                                text = zoneStr,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        },
    )
}
