package com.crispvanelabs.diemleaf.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.crispvanelabs.diemleaf.core.nlp.MonthYearJumpParser
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Shared interactive date picker dialog used across Calendar, Reminders, and Integrated tabs
 * for Start Date, End Date, Repeat End Date ("Ends -> On <date>"), and Reminder Due Date.
 *
 * Converts both Month and Year in the header into interactive buttons with the exact same
 * Jump to Month / Jump to Year plain-text textbox, Cancel button, and Time Travel button
 * as the Calendar home tab.
 */
@Composable
fun DiemleafDatePickerDialog(
    initialDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    var displayedMonth by remember(initialDate) { mutableStateOf(YearMonth.from(initialDate)) }
    val today = remember { LocalDate.now() }
    val todayMonth = remember(today) { YearMonth.from(today) }

    var showMonthJumpDialog by remember { mutableStateOf(false) }
    var monthJumpText by remember { mutableStateOf("") }
    var monthJumpError by remember { mutableStateOf<String?>(null) }

    var showYearJumpDialog by remember { mutableStateOf(false) }
    var yearJumpText by remember { mutableStateOf("") }
    var yearJumpError by remember { mutableStateOf<String?>(null) }

    val monthButtonLabel = displayedMonth.format(DateTimeFormatter.ofPattern("MMMM"))
    val yearButtonLabel = displayedMonth.year.toString()

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            OutlinedButton(
                onClick = onDismiss,
                colors = DiemleafButtonStyles.outlinedActionColors(),
                border = DiemleafButtonStyles.crispOutlineBorder(),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.heightIn(min = 44.dp),
            ) {
                Text("Cancel")
            }
        },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { displayedMonth = displayedMonth.minusMonths(1) },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                        contentDescription = "Previous month",
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = {
                            monthJumpText = ""
                            monthJumpError = null
                            showMonthJumpDialog = true
                        },
                        colors = DiemleafButtonStyles.outlinedActionColors(),
                        border = DiemleafButtonStyles.crispOutlineBorder(),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 42.dp),
                    ) {
                        Text(
                            text = monthButtonLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            yearJumpText = ""
                            yearJumpError = null
                            showYearJumpDialog = true
                        },
                        colors = DiemleafButtonStyles.outlinedActionColors(),
                        border = DiemleafButtonStyles.crispOutlineBorder(),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 42.dp),
                    ) {
                        Text(
                            text = yearButtonLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                IconButton(
                    onClick = { displayedMonth = displayedMonth.plusMonths(1) },
                    modifier = Modifier.size(40.dp),
                ) {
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
                                            else MaterialTheme.colorScheme.surface
                                        )
                                        .then(
                                            when {
                                                isSelected -> Modifier.border(2.dp, MaterialTheme.colorScheme.onPrimaryContainer, shape)
                                                isToday -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.onSurface, shape)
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
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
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

    if (showMonthJumpDialog) {
        AlertDialog(
            onDismissRequest = { showMonthJumpDialog = false },
            title = { Text("Jump to Month", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = monthJumpText,
                        onValueChange = {
                            monthJumpText = DiemleafPlainText.sanitize(it)
                            monthJumpError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Month (words or number)") },
                        placeholder = { Text("e.g. March, three, 3, next month") },
                        keyboardOptions = DiemleafPlainText.sentenceKeyboardOptions(),
                        singleLine = true,
                    )
                    monthJumpError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = {
                        val parsed = MonthYearJumpParser.parseMonthJump(
                            rawInput = monthJumpText,
                            currentDisplayed = displayedMonth,
                            todayMonth = todayMonth,
                        )
                        if (parsed != null) {
                            displayedMonth = parsed
                            showMonthJumpDialog = false
                        } else {
                            monthJumpError = "Enter a month name (e.g. March), English word (three), or number (1-12)."
                        }
                    },
                    colors = DiemleafButtonStyles.outlinedActionColors(),
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Text("Time Travel")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showMonthJumpDialog = false },
                    colors = DiemleafButtonStyles.outlinedActionColors(),
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showYearJumpDialog) {
        AlertDialog(
            onDismissRequest = { showYearJumpDialog = false },
            title = { Text("Jump to Year", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = yearJumpText,
                        onValueChange = {
                            yearJumpText = DiemleafPlainText.sanitize(it)
                            yearJumpError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Year (words or number)") },
                        placeholder = { Text("e.g. 2027, twenty twenty seven, next year") },
                        keyboardOptions = DiemleafPlainText.sentenceKeyboardOptions(),
                        singleLine = true,
                    )
                    yearJumpError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = {
                        val parsedYear = MonthYearJumpParser.parseYearJump(
                            rawInput = yearJumpText,
                            currentDisplayedYear = displayedMonth.year,
                            todayYear = today.year,
                        )
                        if (parsedYear != null) {
                            displayedMonth = YearMonth.of(parsedYear, displayedMonth.month)
                            showYearJumpDialog = false
                        } else {
                            yearJumpError = "Enter a valid year between 1970 and 2200 in words or digits."
                        }
                    },
                    colors = DiemleafButtonStyles.outlinedActionColors(),
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Text("Time Travel")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showYearJumpDialog = false },
                    colors = DiemleafButtonStyles.outlinedActionColors(),
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}
