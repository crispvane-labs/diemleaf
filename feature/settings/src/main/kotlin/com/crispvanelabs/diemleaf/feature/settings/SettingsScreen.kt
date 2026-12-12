package com.crispvanelabs.diemleaf.feature.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crispvanelabs.diemleaf.core.datastore.ThemeMode
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafButtonStyles
import com.crispvanelabs.diemleaf.core.scheduling.AlarmSchedulingMode

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isLightMode = DiemleafButtonStyles.isLightTheme()

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
        onResult = { uri -> if (uri != null) viewModel.onVaultFolderSelected(uri) },
    )
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/calendar"),
        onResult = { uri -> if (uri != null) viewModel.exportIcs(uri) },
    )
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> if (uri != null) viewModel.importIcs(uri) },
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "header") {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
        }

        item(key = "markdown_vault_card") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Markdown Notes Folder & Live Sync",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = "Folder: ${state.vaultSync.activeFolderLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Single-instance folders: Calendar_Diemleaf/ (${state.vaultSync.calendarFileCount} files) • Reminders_Diemleaf/ (${state.vaultSync.reminderFileCount} files) • Unscheduled_Diemleaf/ (${state.vaultSync.unscheduledFileCount} files) • Settings_Diemleaf/settings.md\nBi-directional live sync active (${state.vaultSync.lastPollMicros} µs check) — checks and reuses existing local or Google Drive, OneDrive, Dropbox, or iCloud Drive folders without duplicating.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Identical crisp outline across Choose Folder & Sync Now
                        OutlinedButton(
                            onClick = { folderPickerLauncher.launch(null) },
                            colors = DiemleafButtonStyles.outlinedActionColors(),
                            border = DiemleafButtonStyles.crispOutlineBorder(),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Choose Folder")
                        }
                        OutlinedButton(
                            onClick = viewModel::onSyncVaultNow,
                            colors = DiemleafButtonStyles.outlinedActionColors(),
                            border = DiemleafButtonStyles.crispOutlineBorder(),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Sync Now")
                        }
                    }
                    if (state.vaultSync.isCustomSafFolder) {
                        OutlinedButton(
                            onClick = viewModel::onResetVaultFolder,
                            colors = DiemleafButtonStyles.outlinedActionColors(),
                            border = DiemleafButtonStyles.crispOutlineBorder(),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Reset to Local Default")
                        }
                    }
                    state.vaultSync.statusMessage?.let { warning ->
                        Text(
                            text = warning,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        item(key = "appearance_card") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Light or Dark Mode",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = "Choose macOS Light, macOS Dark, or follow your device system theme.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeModeSelectableChip(
                            label = "Light",
                            icon = Icons.Outlined.LightMode,
                            selected = state.themeMode == ThemeMode.LIGHT,
                            isLightMode = isLightMode,
                            onClick = { viewModel.onThemeModeSelected(ThemeMode.LIGHT) },
                        )
                        ThemeModeSelectableChip(
                            label = "Dark",
                            icon = Icons.Outlined.DarkMode,
                            selected = state.themeMode == ThemeMode.DARK,
                            isLightMode = isLightMode,
                            onClick = { viewModel.onThemeModeSelected(ThemeMode.DARK) },
                        )
                        ThemeModeSelectableChip(
                            label = "Auto",
                            icon = Icons.Outlined.SettingsBrightness,
                            selected = state.themeMode == ThemeMode.SYSTEM,
                            isLightMode = isLightMode,
                            onClick = { viewModel.onThemeModeSelected(ThemeMode.SYSTEM) },
                        )
                    }
                }
            }
        }

        item(key = "timezone_dst_card") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Region, Time Zone & Daylight Saving Sync",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    val dstLabel = if (state.clockSnapshot.isDaylightSavingsActive) {
                        "Daylight Saving Time active (auto-adjusted)"
                    } else {
                        "Standard Time active (auto-adjusts on DST change)"
                    }
                    Text(
                        text = "Device Clock Zone: ${state.clockSnapshot.zoneId.id} (${state.clockSnapshot.utcOffsetLabel})\nStatus: $dstLabel\nAutomatically synced with your phone's system clock and IANA timezone database.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "alarm_health_card") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Alarm & Notification Health",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    val notifStatus = if (state.alarmHealth.notificationsEnabled) "Enabled" else "Disabled"
                    val alarmMode = if (state.alarmHealth.schedulingMode == AlarmSchedulingMode.EXACT_ALARM) {
                        "Exact alarms active (max 5 min alarm & physical volume button control)"
                    } else {
                        "Inexact fallback mode"
                    }
                    Text(
                        text = "Notifications: $notifStatus\nScheduling: $alarmMode",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = viewModel::refreshHealth,
                            colors = DiemleafButtonStyles.outlinedActionColors(),
                            border = DiemleafButtonStyles.crispOutlineBorder(),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Refresh")
                        }
                        if (!state.alarmHealth.notificationsEnabled) {
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    }
                                    context.startActivity(intent)
                                },
                                colors = DiemleafButtonStyles.outlinedActionColors(),
                                border = DiemleafButtonStyles.crispOutlineBorder(),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Enable Notifications")
                            }
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !state.alarmHealth.exactAlarmsPermitted) {
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(
                                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                        Uri.parse("package:${context.packageName}"),
                                    )
                                    context.startActivity(intent)
                                },
                                colors = DiemleafButtonStyles.outlinedActionColors(),
                                border = DiemleafButtonStyles.crispOutlineBorder(),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Enable Exact Alarms")
                            }
                        }
                    }
                }
            }
        }

        item(key = "privacy_card") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Zero-PII Local-First Privacy",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = "Diemleaf operates 100% offline with zero INTERNET permission. Your events, reminders, and natural-language queries never leave your device, and no analytics or ad SDKs are included.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "interop_card") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Offline Data Portability (.ics)",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = "Export your events and reminders to standard RFC 5545 (.ics) files or import calendars from other apps via Android Storage Access Framework.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Identical crisp outline across Export .ics & Import .ics
                        OutlinedButton(
                            onClick = { exportLauncher.launch("diemleaf-backup.ics") },
                            enabled = !state.isBusy,
                            colors = DiemleafButtonStyles.outlinedActionColors(),
                            border = DiemleafButtonStyles.crispOutlineBorder(),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Export .ics")
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("text/calendar", "text/plain", "*/*")) },
                            enabled = !state.isBusy,
                            colors = DiemleafButtonStyles.outlinedActionColors(),
                            border = DiemleafButtonStyles.crispOutlineBorder(),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Import .ics")
                        }
                    }
                    state.statusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

/**
 * Theme selector chip where the selected button is inverted relative to the current Light/Dark mode:
 * - Light Mode selected: Black background, White text, White outline (+ "✓ " tick prefix)
 * - Light Mode unselected: White background, Black text, Black outline
 * - Dark Mode selected: White background, Black text, Black outline (+ "✓ " tick prefix)
 * - Dark Mode unselected: Black (#1C1C1E) background, White text, White outline
 */
@Composable
private fun ThemeModeSelectableChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    isLightMode: Boolean,
    onClick: () -> Unit,
) {
    val useBlackBg = if (selected) isLightMode else !isLightMode
    val bgColor = if (useBlackBg) Color.Black else Color.White
    val fgColor = if (useBlackBg) Color.White else Color.Black
    val outlineColor = if (useBlackBg) Color.White else Color.Black
    val displayLabel = if (selected) "✓ $label" else label

    FilterChip(
        selected = selected,
        onClick = onClick,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = bgColor,
            labelColor = fgColor,
            iconColor = fgColor,
            selectedContainerColor = bgColor,
            selectedLabelColor = fgColor,
            selectedLeadingIconColor = fgColor,
        ),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = outlineColor,
        ),
        modifier = Modifier.heightIn(min = 48.dp),
        label = {
            Text(
                text = displayLabel,
                color = fgColor,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
            )
        },
    )
}
