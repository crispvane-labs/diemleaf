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
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafButtonStyles
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafSetTimeDialog
import com.crispvanelabs.diemleaf.core.model.RecurrenceRule
import com.crispvanelabs.diemleaf.core.scheduling.SystemClockMonitor
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

private val YELLOW_STAR_COLOR = Color(0xFFFFC107)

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
                .fillMaxHeight(0.95f)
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

            // 'Pinned' button above "Edit event title" row:
            // Tapping 'Pinned' turns the button into a yellow star symbol and pins the calendar event.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.isPinned) {
                    OutlinedButton(
                        onClick = viewModel::onTogglePinned,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = "Pinned (yellow star)",
                            tint = YELLOW_STAR_COLOR,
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

            // 1. Edit calendar title
            OutlinedTextField(
                value = state.title,
                onValueChange = viewModel::onTitleChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Edit event title") },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                ),
                singleLine = true,
            )

            // 2a. Start Date & 2b. Start Time
            Text(
                text = "Start",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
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
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                ),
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
                color = MaterialTheme.colorScheme.onSurface,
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

            // 5. Region / Time Zone (auto-computes exact DST offset for the event's selected date/time)
            Text(
                text = "Region / Time Zone",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val zoneDescription = remember(state.zoneId, state.startDate, state.startTime) {
                val eventInstant = ZonedDateTime.of(state.startDate, state.startTime, state.zoneId).toInstant()
                SystemClockMonitor.describeZoneAt(state.zoneId, eventInstant)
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
                    text = zoneDescription,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Outlined.ArrowDropDown, contentDescription = null)
            }

            // 6. Repeat (rephrased from 'Recurrence' / 'Recur' to student-friendly 'Repeat')
            Text(
                text = "Repeat",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            SimpleDropdownSelector(
                selectedLabel = state.repeatPreset.label,
                options = RepeatPreset.entries,
                optionLabel = { it.label },
                onSelect = viewModel::onRepeatPresetSelected,
            )

            if (state.repeatPreset != RepeatPreset.NONE) {
                RepeatConfigurationCard(
                    state = state,
                    showCustomFrequencySection = state.repeatPreset == RepeatPreset.CUSTOM,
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

            // 7. Alert Dropdown Menu (all 4 options including audible alarm + phone vibration, max 5m)
            Text(
                text = "Alert:",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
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
                color = MaterialTheme.colorScheme.onSurface,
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
                    label = { Text("Add tag (e.g. school, sport)") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                    ),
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

            // 9. Two-step fail-safe Delete button ("Delete" -> pop-up menu with "Confirm Deletion") + Save button (identical crisp outline)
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

            Spacer(modifier = Modifier.height(28.dp))
        }
    }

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

    if (activeTimeTarget != ActiveTimeTarget.NONE) {
        val initialTime = if (activeTimeTarget == ActiveTimeTarget.START_TIME) {
            state.startTime
        } else {
            state.endTime
        }
        DiemleafSetTimeDialog(
            initialTime = initialTime,
            onTimeConfirmed = { picked ->
                if (activeTimeTarget == ActiveTimeTarget.START_TIME) {
                    viewModel.onStartTimeChanged(picked)
                } else {
                    viewModel.onEndTimeChanged(picked)
                }
                activeTimeTarget = ActiveTimeTarget.NONE
            },
            onDismiss = { activeTimeTarget = ActiveTimeTarget.NONE },
        )
    }

    if (showZonePicker) {
        TimeZonePickerDialog(
            currentZone = state.zoneId,
            onSyncToDeviceZone = {
                viewModel.onSyncToDeviceZone()
                showZonePicker = false
            },
            onZonePicked = { picked ->
                viewModel.onZoneSelected(picked)
                showZonePicker = false
            },
            onDismiss = { showZonePicker = false },
        )
    }
}

@Composable
private fun RepeatConfigurationCard(
    state: CalendarEventEditorUiState,
    showCustomFrequencySection: Boolean,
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
    onEndModeSelected: (RepeatEndMode) -> Unit,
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
            if (showCustomFrequencySection) {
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
                        modifier = Modifier.width(110.dp),
                        placeholder = { Text("1 or two") },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                        ),
                        singleLine = true,
                    )
                    val intervalNum = state.parsedIntervalCount ?: 1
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
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, cubeShape)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { onToggleWeekDay(dow) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = letter,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                // Monthly sub-features
                if (state.customUnit == CustomUnit.MONTH) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val eachSelected = state.monthlySubMode == MonthlySubMode.EACH_DAY_NUMBERS
                        FilterChip(
                            selected = eachSelected,
                            onClick = { onMonthlySubModeSelected(MonthlySubMode.EACH_DAY_NUMBERS) },
                            colors = DiemleafButtonStyles.tagFilterChipColors(),
                            border = DiemleafButtonStyles.crispOutlineBorder(if (eachSelected) 2.dp else 1.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp),
                            label = { Text(if (eachSelected) "✓ Calendar dates" else "Calendar dates") },
                        )
                        val ordinalSelected = state.monthlySubMode == MonthlySubMode.ON_THE_ORDINAL
                        FilterChip(
                            selected = ordinalSelected,
                            onClick = { onMonthlySubModeSelected(MonthlySubMode.ON_THE_ORDINAL) },
                            colors = DiemleafButtonStyles.tagFilterChipColors(),
                            border = DiemleafButtonStyles.crispOutlineBorder(if (ordinalSelected) 2.dp else 1.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp),
                            label = { Text(if (ordinalSelected) "✓ Relative weekday" else "Relative weekday") },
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
                                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                                    )
                                                    .then(
                                                        if (isSelected) {
                                                            Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, shape)
                                                        } else {
                                                            Modifier
                                                        }
                                                    )
                                                    .clickable { onToggleMonthDay(dayNum) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = dayNum.toString(),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    color = MaterialTheme.colorScheme.onSurface,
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

                // Yearly sub-features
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
                                                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                                else MaterialTheme.colorScheme.surfaceContainerHigh
                                            )
                                            .then(
                                                if (isSelected) {
                                                    Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, shape)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .clickable { onToggleYearMonth(monthNum) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (isSelected) "✓ $label" else label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = MaterialTheme.colorScheme.onSurface,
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
            }

            // Ends: Never | On Y date (opens Calendar Month Widget) | After Z occurrences (words OR numbers, 1..365)
            Text(
                text = "Ends",
                style = MaterialTheme.typography.titleSmall,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEndModeSelected(RepeatEndMode.NEVER) },
            ) {
                RadioButton(
                    selected = state.endMode == RepeatEndMode.NEVER,
                    onClick = { onEndModeSelected(RepeatEndMode.NEVER) },
                )
                Text("Never", style = MaterialTheme.typography.bodyMedium)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                RadioButton(
                    selected = state.endMode == RepeatEndMode.ON_DATE,
                    onClick = { onEndModeSelected(RepeatEndMode.ON_DATE) },
                )
                Text("On", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(
                    onClick = {
                        onEndModeSelected(RepeatEndMode.ON_DATE)
                        onOpenUntilDateWidget()
                    },
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(state.endUntilDate.format(dateFormatter))
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    RadioButton(
                        selected = state.endMode == RepeatEndMode.AFTER_OCCURRENCES,
                        onClick = { onEndModeSelected(RepeatEndMode.AFTER_OCCURRENCES) },
                    )
                    Text("After", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = state.endOccurrencesText,
                        onValueChange = onOccurrencesChanged,
                        modifier = Modifier.width(126.dp),
                        placeholder = { Text("5 or five") },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                        ),
                        singleLine = true,
                    )
                    Text("occurrences", style = MaterialTheme.typography.bodyMedium)
                }

                if (state.endMode == RepeatEndMode.AFTER_OCCURRENCES) {
                    val parsedCount = state.parsedOccurrencesCount
                    val helperText = when {
                        parsedCount == null ->
                            "Enter a number or English word (1–${RecurrenceRule.MAX_USER_OCCURRENCE_COUNT}, e.g. 5 or five)"
                        parsedCount !in 1..RecurrenceRule.MAX_USER_OCCURRENCE_COUNT ->
                            "Limit: must be between 1 and ${RecurrenceRule.MAX_USER_OCCURRENCE_COUNT} occurrences (daily over 150 years)"
                        else ->
                            "Stops strictly after $parsedCount ${if (parsedCount == 1) "occurrence" else "occurrences"}"
                    }
                    val helperColor = if (parsedCount != null && parsedCount in 1..RecurrenceRule.MAX_USER_OCCURRENCE_COUNT) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                    Text(
                        text = helperText,
                        style = MaterialTheme.typography.labelSmall,
                        color = helperColor,
                        modifier = Modifier.padding(start = 48.dp),
                    )
                }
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
                val itemLabel = optionLabel(option)
                val isItemSelected = itemLabel == selectedLabel
                DropdownMenuItem(
                    text = { Text(if (isItemSelected) "✓ $itemLabel" else itemLabel) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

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
                                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceContainerHigh
                                        )
                                        .then(
                                            when {
                                                isSelected -> Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, shape)
                                                isToday -> Modifier.border(1.dp, MaterialTheme.colorScheme.onSurface, shape)
                                                else -> Modifier
                                            }
                                        )
                                        .clickable { onDateSelected(date) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurface,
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
    onSyncToDeviceZone: () -> Unit,
    onZonePicked: (ZoneId) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val deviceZone = remember { ZoneId.systemDefault() }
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
                OutlinedButton(
                    onClick = onSyncToDeviceZone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp),
                ) {
                    Text("Sync with Device Clock (${deviceZone.id})")
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Search city or region") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                    ),
                    singleLine = true,
                )
                LazyColumn(modifier = Modifier.height(260.dp)) {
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
