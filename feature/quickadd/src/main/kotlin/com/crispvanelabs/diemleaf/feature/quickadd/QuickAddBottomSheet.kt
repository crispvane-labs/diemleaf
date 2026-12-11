package com.crispvanelabs.diemleaf.feature.quickadd

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.Priority
import com.crispvanelabs.diemleaf.core.nlp.ParseProvenance
import java.time.Duration
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickAddBottomSheet(
    onDismiss: () -> Unit,
    viewModel: QuickAddViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Quick Add",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
                val provenanceLabel = when (state.draft?.provenance) {
                    ParseProvenance.ON_DEVICE_AI -> "On-device AI"
                    else -> "Parsed locally"
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = provenanceLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            OutlinedTextField(
                value = state.input,
                onValueChange = viewModel::onInputChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Event or reminder") },
                placeholder = { Text("e.g. Dentist next Thursday two thirty pm for forty five minutes") },
                supportingText = {
                    val draft = state.draft
                    if (draft != null && draft.normalizedInput != draft.rawInput) {
                        Text("Recognized: ${draft.normalizedInput}")
                    }
                },
                minLines = 2,
                maxLines = 4,
            )

            // Kind & Pin toggle chips (WCAG 2.2 AA >= 48dp touch height)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = state.selectedKind == ItemKind.REMINDER,
                    onClick = { viewModel.onKindSelected(ItemKind.REMINDER) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    label = { Text("Reminder") },
                    leadingIcon = {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null)
                    },
                )
                FilterChip(
                    selected = state.selectedKind == ItemKind.EVENT,
                    onClick = { viewModel.onKindSelected(ItemKind.EVENT) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    label = { Text("Calendar Event") },
                    leadingIcon = {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
                    },
                )
                FilterChip(
                    selected = state.isPinned,
                    onClick = viewModel::onTogglePinned,
                    modifier = Modifier.heightIn(min = 48.dp),
                    label = { Text("Pin") },
                    leadingIcon = {
                        Icon(
                            imageVector = if (state.isPinned) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = null,
                        )
                    },
                )
            }

            // Live human-in-the-loop preview chips
            state.draft?.let { draft ->
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    draft.startInstant?.let { start ->
                        val local = start.atZone(draft.zoneId)
                        val formatted = if (draft.isAllDay) {
                            local.toLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
                        } else {
                            local.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))
                        }
                        val durationSuffix = draft.endInstant?.let { end ->
                            val mins = Duration.between(start, end).toMinutes()
                            if (mins > 0) " (${formatMinutesHuman(mins)})" else ""
                        }.orEmpty()

                        AssistChip(
                            onClick = {},
                            label = { Text("$formatted$durationSuffix") },
                            leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null) },
                        )
                    }

                    draft.rrule?.let { rule ->
                        AssistChip(
                            onClick = {},
                            label = { Text(rule.removePrefix("FREQ=")) },
                            leadingIcon = { Icon(Icons.Outlined.Repeat, contentDescription = null) },
                        )
                    }

                    if (draft.priority != Priority.NONE) {
                        AssistChip(
                            onClick = {},
                            label = { Text("Priority: ${draft.priority.name}") },
                            leadingIcon = { Icon(Icons.Outlined.Flag, contentDescription = null) },
                        )
                    }

                    if (draft.alertOffsetsMinutes.isNotEmpty()) {
                        val label = draft.alertOffsetsMinutes.joinToString(", ") {
                            "${formatMinutesHuman((-it).toLong())} before"
                        }
                        AssistChip(
                            onClick = {},
                            label = { Text(label) },
                            leadingIcon = { Icon(Icons.Outlined.Alarm, contentDescription = null) },
                        )
                    }
                }
            }

            Button(
                onClick = { viewModel.onSave(onSaved = onDismiss) },
                enabled = !state.isSaving && !state.draft?.title.isNullOrBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(if (state.isSaving) "Saving..." else "Save to Diemleaf")
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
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
