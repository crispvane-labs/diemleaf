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
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.time.LocalTime

/**
 * Shared Set Time dialog for Calendar Events and Reminders:
 * - Displays the clock view (`TimePicker`) with a keyboard icon button in the bottom-left corner.
 * - Tapping the keyboard icon button switches to numeric hour/minute inputs backed strictly by
 *   `KeyboardType.Number` and auto-focuses the Hour box so Android opens the device number pad
 *   (digits 0–9 only, never the alphabet keyboard).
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

    val initialDisplayHour = remember(initialTime, is24Hour) {
        if (is24Hour) {
            initialTime.hour.toString().padStart(2, '0')
        } else {
            val h12 = when {
                initialTime.hour == 0 -> 12
                initialTime.hour > 12 -> initialTime.hour - 12
                else -> initialTime.hour
            }
            h12.toString()
        }
    }
    var hourText by remember { mutableStateOf(initialDisplayHour) }
    var minuteText by remember { mutableStateOf(initialTime.minute.toString().padStart(2, '0')) }
    var isPm by remember { mutableStateOf(initialTime.hour >= 12) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val hourFocusRequester = remember { FocusRequester() }
    val minuteFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(useNumberPad) {
        if (useNumberPad) {
            // Sync current clock dial state into numeric fields and open device number pad immediately
            val currentHour24 = pickerState.hour
            val currentMin = pickerState.minute
            isPm = currentHour24 >= 12
            hourText = if (is24Hour) {
                currentHour24.toString()
            } else {
                val h12 = when {
                    currentHour24 == 0 -> 12
                    currentHour24 > 12 -> currentHour24 - 12
                    else -> currentHour24
                }
                h12.toString()
            }
            minuteText = currentMin.toString().padStart(2, '0')
            validationError = null
            runCatching {
                hourFocusRequester.requestFocus()
                keyboardController?.show()
            }
        }
    }

    fun resolveNumberPadTime(): LocalTime? {
        val rawHour = hourText.trim().toIntOrNull() ?: return null
        val rawMin = minuteText.trim().ifEmpty { "0" }.toIntOrNull() ?: return null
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
                                value = hourText,
                                onValueChange = { raw ->
                                    hourText = raw.filter { it.isDigit() }.take(2)
                                    validationError = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(hourFocusRequester),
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
                                value = minuteText,
                                onValueChange = { raw ->
                                    minuteText = raw.filter { it.isDigit() }.take(2)
                                    validationError = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(minuteFocusRequester),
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
                                    modifier = Modifier.heightIn(min = 44.dp),
                                    label = { Text("AM") },
                                )
                                FilterChip(
                                    selected = isPm,
                                    onClick = { isPm = true },
                                    modifier = Modifier.heightIn(min = 44.dp),
                                    label = { Text("PM") },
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
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            Text("Cancel")
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        Button(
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
                            colors = DiemleafButtonStyles.primaryFilledColors(),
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
