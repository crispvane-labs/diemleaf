package com.crispvanelabs.diemleaf.core.designsystem

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.time.LocalTime

/**
 * Shared Set Time dialog for Calendar Events and Reminders:
 * - Displays the clock view (`TimePicker`) with a keyboard icon button in the bottom-left corner.
 * - Tapping the keyboard icon button pops up the device number pad (`KeyboardType.Number`) AND
 *   auto-highlights (`CMD+A` / `TextRange(0, length)`) all numbers in the non-blank Hour textbox.
 * - Tapping on the Minutes textbox (or Hour textbox) auto-highlights all numbers in that textbox.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiemleafSetTimeDialog(
    initialTime: LocalTime,
    onTimeConfirmed: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }

    val pickerState = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = is24Hour,
    )

    var useNumberPad by remember { mutableStateOf(false) }

    fun formatHourForMode(hour24: Int): String = if (is24Hour) {
        hour24.toString()
    } else {
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        h12.toString()
    }

    val initialHourStr = remember(initialTime, is24Hour) { formatHourForMode(initialTime.hour) }
    val initialMinStr = remember(initialTime) { initialTime.minute.toString().padStart(2, '0') }

    var hourField by remember {
        mutableStateOf(TextFieldValue(initialHourStr, TextRange(0, initialHourStr.length)))
    }
    var minuteField by remember {
        mutableStateOf(TextFieldValue(initialMinStr, TextRange(0, initialMinStr.length)))
    }
    var isPm by remember { mutableStateOf(initialTime.hour >= 12) }
    var validationError by remember { mutableStateOf<String?>(null) }

    var hourWasFocused by remember { mutableStateOf(false) }
    var minuteWasFocused by remember { mutableStateOf(false) }
    var preserveHourSelectAllOnTouch by remember { mutableStateOf(false) }
    var preserveMinuteSelectAllOnTouch by remember { mutableStateOf(false) }
    var hourSelectTrigger by remember { mutableIntStateOf(0) }
    var minuteSelectTrigger by remember { mutableIntStateOf(0) }

    val hourFocusRequester = remember { FocusRequester() }
    val minuteFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(useNumberPad) {
        if (useNumberPad) {
            val currentHour24 = pickerState.hour
            val currentMin = pickerState.minute
            isPm = currentHour24 >= 12
            val hStr = formatHourForMode(currentHour24)
            val mStr = currentMin.toString().padStart(2, '0')
            hourField = TextFieldValue(hStr, TextRange(0, hStr.length))
            minuteField = TextFieldValue(mStr, TextRange(0, mStr.length))
            validationError = null
            preserveHourSelectAllOnTouch = hStr.isNotEmpty()
            runCatching {
                hourFocusRequester.requestFocus()
                keyboardController?.show()
            }
            withFrameNanos { }
            if (hourField.text.isNotEmpty()) {
                hourField = hourField.copy(selection = TextRange(0, hourField.text.length))
            }
        } else {
            hourWasFocused = false
            minuteWasFocused = false
        }
    }

    LaunchedEffect(hourSelectTrigger) {
        if (hourSelectTrigger > 0 && hourField.text.isNotEmpty()) {
            withFrameNanos { }
            hourField = hourField.copy(selection = TextRange(0, hourField.text.length))
        }
    }

    LaunchedEffect(minuteSelectTrigger) {
        if (minuteSelectTrigger > 0 && minuteField.text.isNotEmpty()) {
            withFrameNanos { }
            minuteField = minuteField.copy(selection = TextRange(0, minuteField.text.length))
        }
    }

    fun resolveNumberPadTime(): LocalTime? {
        val rawHour = hourField.text.trim().toIntOrNull() ?: return null
        val rawMin = minuteField.text.trim().ifEmpty { "0" }.toIntOrNull() ?: return null
        if (rawMin !in 0..59) return null

        val hour24 = if (is24Hour) {
            if (rawHour !in 0..23) return null
            rawHour
        } else {
            if (rawHour !in 1..12) return null
            when {
                isPm && rawHour != 12 -> rawHour + 12
                !isPm && rawHour == 12 -> 0
                else -> rawHour
            }
        }
        return LocalTime.of(hour24, rawMin)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "Set Time",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!useNumberPad) {
                    TimePicker(state = pickerState)
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = hourField,
                                onValueChange = { incoming ->
                                    val digits = incoming.text.filter { it.isDigit() }.take(2)
                                    hourField = if (preserveHourSelectAllOnTouch && digits == hourField.text && digits.isNotEmpty()) {
                                        preserveHourSelectAllOnTouch = false
                                        TextFieldValue(digits, TextRange(0, digits.length))
                                    } else {
                                        preserveHourSelectAllOnTouch = false
                                        val clampedCursor = incoming.selection.end.coerceIn(0, digits.length)
                                        TextFieldValue(digits, TextRange(clampedCursor))
                                    }
                                    validationError = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(hourFocusRequester)
                                    .onFocusChanged { focus ->
                                        if (focus.isFocused && !hourWasFocused) {
                                            hourWasFocused = true
                                            if (hourField.text.isNotEmpty()) {
                                                preserveHourSelectAllOnTouch = true
                                                hourField = hourField.copy(
                                                    selection = TextRange(0, hourField.text.length),
                                                )
                                                hourSelectTrigger++
                                            }
                                        } else if (!focus.isFocused) {
                                            hourWasFocused = false
                                            preserveHourSelectAllOnTouch = false
                                        }
                                    },
                                label = { Text(if (is24Hour) "Hour (0–23)" else "Hour (1–12)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next,
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { runCatching { minuteFocusRequester.requestFocus() } },
                                ),
                            )

                            Text(
                                text = ":",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )

                            OutlinedTextField(
                                value = minuteField,
                                onValueChange = { incoming ->
                                    val digits = incoming.text.filter { it.isDigit() }.take(2)
                                    minuteField = if (preserveMinuteSelectAllOnTouch && digits == minuteField.text && digits.isNotEmpty()) {
                                        preserveMinuteSelectAllOnTouch = false
                                        TextFieldValue(digits, TextRange(0, digits.length))
                                    } else {
                                        preserveMinuteSelectAllOnTouch = false
                                        val clampedCursor = incoming.selection.end.coerceIn(0, digits.length)
                                        TextFieldValue(digits, TextRange(clampedCursor))
                                    }
                                    validationError = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(minuteFocusRequester)
                                    .onFocusChanged { focus ->
                                        if (focus.isFocused && !minuteWasFocused) {
                                            minuteWasFocused = true
                                            if (minuteField.text.isNotEmpty()) {
                                                preserveMinuteSelectAllOnTouch = true
                                                minuteField = minuteField.copy(
                                                    selection = TextRange(0, minuteField.text.length),
                                                )
                                                minuteSelectTrigger++
                                            }
                                        } else if (!focus.isFocused) {
                                            minuteWasFocused = false
                                            preserveMinuteSelectAllOnTouch = false
                                        }
                                    },
                                label = { Text("Minutes (00–59)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        val parsed = resolveNumberPadTime()
                                        if (parsed != null) {
                                            onTimeConfirmed(parsed)
                                        } else {
                                            validationError = if (is24Hour) {
                                                "Enter hour 0–23 and minutes 00–59."
                                            } else {
                                                "Enter hour 1–12 and minutes 00–59."
                                            }
                                        }
                                    },
                                ),
                            )
                        }

                        if (!is24Hour) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FilterChip(
                                    selected = !isPm,
                                    onClick = { isPm = false },
                                    colors = DiemleafButtonStyles.tagFilterChipColors(),
                                    border = DiemleafButtonStyles.crispOutlineBorder(if (!isPm) 2.dp else 1.dp),
                                    modifier = Modifier.heightIn(min = 44.dp),
                                    label = { Text(if (!isPm) "✓ AM" else "AM") },
                                )
                                FilterChip(
                                    selected = isPm,
                                    onClick = { isPm = true },
                                    colors = DiemleafButtonStyles.tagFilterChipColors(),
                                    border = DiemleafButtonStyles.crispOutlineBorder(if (isPm) 2.dp else 1.dp),
                                    modifier = Modifier.heightIn(min = 44.dp),
                                    label = { Text(if (isPm) "✓ PM" else "PM") },
                                )
                            }
                        }

                        validationError?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                // Bottom row: Keyboard icon button on the bottom-left corner of the clock + Cancel & OK
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { useNumberPad = !useNumberPad },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = if (useNumberPad) Icons.Outlined.AccessTime else Icons.Outlined.Keyboard,
                            contentDescription = if (useNumberPad) {
                                "Switch back to clock dial"
                            } else {
                                "Open number pad to type hour and minutes"
                            },
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onDismiss,
                            colors = DiemleafButtonStyles.outlinedActionColors(),
                            border = DiemleafButtonStyles.crispOutlineBorder(),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            Text("Cancel")
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        OutlinedButton(
                            onClick = {
                                if (!useNumberPad) {
                                    onTimeConfirmed(LocalTime.of(pickerState.hour, pickerState.minute))
                                } else {
                                    val parsed = resolveNumberPadTime()
                                    if (parsed != null) {
                                        onTimeConfirmed(parsed)
                                    } else {
                                        validationError = if (is24Hour) {
                                            "Enter hour 0–23 and minutes 00–59."
                                        } else {
                                            "Enter hour 1–12 and minutes 00–59."
                                        }
                                    }
                                }
                            },
                            colors = DiemleafButtonStyles.outlinedActionColors(),
                            border = DiemleafButtonStyles.crispOutlineBorder(),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            Text("OK")
                        }
                    }
                }
            }
        }
    }
}
