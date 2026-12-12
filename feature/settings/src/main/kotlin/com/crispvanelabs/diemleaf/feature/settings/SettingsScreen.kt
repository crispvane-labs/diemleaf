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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crispvanelabs.diemleaf.core.datastore.ThemeMode
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafButtonStyles
import com.crispvanelabs.diemleaf.core.designsystem.DiemleafPlainText
import com.crispvanelabs.diemleaf.core.model.search.DiemleafMasterSearchEngine
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSearchDocument
import com.crispvanelabs.diemleaf.core.model.search.DiemleafSearchHelpCatalog
import com.crispvanelabs.diemleaf.core.scheduling.AlarmSchedulingMode

private enum class SettingsMenuSection(
    val title: String,
    val searchKeywords: String,
) {
    ABOUT(
        title = "About",
        searchKeywords = "about diemleaf version package architecture android offline plain text",
    ),
    ALARM_HEALTH(
        title = "Alarm & Notification Health",
        searchKeywords = "alarm notification health exact alarms five minutes volume vibration",
    ),
    HOW_TO(
        title = "How To",
        searchKeywords = "how to usage guide tutorial quick add english words commands search box filter sort widgets repeat alarms markdown",
    ),
    LEGAL_LICENSES(
        title = "Legal & Licenses",
        searchKeywords = "legal licenses apache open source notices trademark consumer law copyright",
    ),
    LIGHT_DARK_MODE(
        title = "Light or Dark Mode",
        searchKeywords = "light or dark mode theme appearance macos auto system",
    ),
    MARKDOWN_VAULT(
        title = "Markdown Notes Folder & Live Sync",
        searchKeywords = "markdown notes folder live sync choose folder sync now reset local google drive onedrive dropbox icloud calendar_diemleaf reminders_diemleaf unscheduled_diemleaf settings_diemleaf",
    ),
    OFFLINE_PORTABILITY(
        title = "Offline Data Portability",
        searchKeywords = "offline data portability export import ics rfc 5545 backup calendar",
    ),
    PRIVACY_SECURITY(
        title = "Privacy & Security",
        searchKeywords = "privacy policy security owasp masvs air-gap zero internet australian privacy act eu ai act gdpr",
    ),
    TIMEZONE_DST(
        title = "Region, Time Zone & Daylight Saving Sync",
        searchKeywords = "region time zone daylight saving dst clock utc iana sync",
    ),
    REPORT_CONCERN(
        title = "Report a Concern",
        searchKeywords = "report a concern feedback accessibility bug vulnerability disclosure",
    ),
    SEARCH_REFERENCE(
        title = "Search Operator & Command Reference",
        searchKeywords = "search operator command reference core boolean wildcard proximity tags triage scoped fields date schedule filters and or not around prefix has:tag is:untagged tag intitle filename after before is:pinned tockslip sheafmark",
    ),
    ZERO_PII_PRIVACY(
        title = "Zero-PII Local-First Privacy",
        searchKeywords = "zero-pii local-first privacy offline zero internet permission no analytics",
    ),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isLightMode = DiemleafButtonStyles.isLightTheme()

    var searchSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var settingsQuery by rememberSaveable { mutableStateOf("") }
    var expandedSectionName by rememberSaveable { mutableStateOf<String?>(null) }

    // Nested sub-button states inside 'How To' (sections 1..6) and 'Search Operator & Command Reference' (5 categories)
    var expandedHowToHeading by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedSearchRefCategory by rememberSaveable { mutableStateOf<String?>(null) }

    val searchReferenceCategories = remember {
        DiemleafSearchHelpCatalog.operators
            .map { it.category }
            .distinct()
            .sortedBy { it.lowercase() }
    }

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

    val parsedSettingsQuery = DiemleafMasterSearchEngine.parse(settingsQuery)
    val visibleSections = SettingsMenuSection.entries
        .sortedBy { it.title.lowercase() }
        .filter { section ->
        if (settingsQuery.isBlank()) {
            true
        } else {
            val doc = DiemleafSearchDocument(
                id = section.name,
                title = section.title,
                body = section.searchKeywords,
                relativePath = "Settings_Diemleaf/${section.name.lowercase()}.md",
            )
            parsedSettingsQuery.matches(doc)
        }
    }

    fun toggleSection(section: SettingsMenuSection) {
        expandedSectionName = if (expandedSectionName == section.name) null else section.name
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                OutlinedButton(
                    onClick = onBack,
                    colors = DiemleafButtonStyles.outlinedActionColors(),
                    border = DiemleafButtonStyles.crispOutlineBorder(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Text("Back")
                }
            }
        }

        // 1. First button nested under 'Settings': 'Search Settings'
        item(key = "btn_search_settings") {
            val isSearchSelected = searchSettingsOpen || settingsQuery.isNotBlank()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NestedSettingsMenuButton(
                    title = "Search Settings",
                    isSelected = isSearchSelected,
                    onClick = { searchSettingsOpen = !searchSettingsOpen },
                )
                if (isSearchSelected) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = settingsQuery,
                                onValueChange = { settingsQuery = DiemleafPlainText.sanitize(it) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Search Settings, How To & Reference") },
                                placeholder = { Text("e.g. dark mode, export, boolean, folder, alarm") },
                                keyboardOptions = DiemleafPlainText.commandKeyboardOptions(),
                                trailingIcon = {
                                    if (settingsQuery.isNotEmpty()) {
                                        IconButton(onClick = { settingsQuery = "" }) {
                                            Icon(Icons.Outlined.Close, contentDescription = "Clear")
                                        }
                                    }
                                },
                            )
                            if (settingsQuery.isNotBlank()) {
                                Text(
                                    text = "Matching sections: ${visibleSections.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2..13. Ordered nested buttons
        visibleSections.forEach { section ->
            item(key = "section_${section.name}") {
                val isExpanded = expandedSectionName == section.name ||
                    (settingsQuery.isNotBlank() && visibleSections.size == 1)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NestedSettingsMenuButton(
                        title = section.title,
                        isSelected = isExpanded,
                        onClick = { toggleSection(section) },
                    )

                    if (isExpanded) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                when (section) {
                                    // Sections 1 to 6 converted into individual nested buttons under 'How To'
                                    SettingsMenuSection.HOW_TO -> {
                                        DiemleafSearchHelpCatalog.howToGuideSections
                                            .sortedBy { it.first.lowercase() }
                                            .forEach { (headingText, bodyText) ->
                                            val subExpanded = expandedHowToHeading == headingText
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                NestedSettingsMenuButton(
                                                    title = headingText,
                                                    isSelected = subExpanded,
                                                    onClick = {
                                                        expandedHowToHeading = if (subExpanded) null else headingText
                                                    },
                                                )
                                                if (subExpanded) {
                                                    Card(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        colors = CardDefaults.cardColors(
                                                            containerColor = MaterialTheme.colorScheme.surface,
                                                        ),
                                                    ) {
                                                        Text(
                                                            text = bodyText,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.padding(14.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    SettingsMenuSection.MARKDOWN_VAULT -> {
                                        Text(
                                            text = "Folder: ${state.vaultSync.activeFolderLabel}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "Single-instance folders: Calendar_Diemleaf/ (${state.vaultSync.calendarFileCount} files) • Reminders_Diemleaf/ (${state.vaultSync.reminderFileCount} files) • Unscheduled_Diemleaf/ (${state.vaultSync.unscheduledFileCount} files) • Settings_Diemleaf/settings.md\nBi-directional live sync active (${state.vaultSync.lastPollMicros} us check) — checks and reuses existing local or Google Drive, OneDrive, Dropbox, or iCloud Drive folders without duplicating.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            OutlinedButton(
                                                onClick = { folderPickerLauncher.launch(null) },
                                                colors = DiemleafButtonStyles.outlinedActionColors(),
                                                border = DiemleafButtonStyles.crispOutlineBorder(),
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) {
                                                Text("Choose Folder")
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
                                            OutlinedButton(
                                                onClick = viewModel::onSyncVaultNow,
                                                colors = DiemleafButtonStyles.outlinedActionColors(),
                                                border = DiemleafButtonStyles.crispOutlineBorder(),
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) {
                                                Text("Sync Now")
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

                                    SettingsMenuSection.LIGHT_DARK_MODE -> {
                                        Text(
                                            text = "Choose macOS Light, macOS Dark, or follow your device system theme.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            ThemeModeSelectableChip(
                                                label = "Auto",
                                                icon = Icons.Outlined.SettingsBrightness,
                                                selected = state.themeMode == ThemeMode.SYSTEM,
                                                isLightMode = isLightMode,
                                                onClick = { viewModel.onThemeModeSelected(ThemeMode.SYSTEM) },
                                            )
                                            ThemeModeSelectableChip(
                                                label = "Dark",
                                                icon = Icons.Outlined.DarkMode,
                                                selected = state.themeMode == ThemeMode.DARK,
                                                isLightMode = isLightMode,
                                                onClick = { viewModel.onThemeModeSelected(ThemeMode.DARK) },
                                            )
                                            ThemeModeSelectableChip(
                                                label = "Light",
                                                icon = Icons.Outlined.LightMode,
                                                selected = state.themeMode == ThemeMode.LIGHT,
                                                isLightMode = isLightMode,
                                                onClick = { viewModel.onThemeModeSelected(ThemeMode.LIGHT) },
                                            )
                                        }
                                    }

                                    SettingsMenuSection.TIMEZONE_DST -> {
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

                                    SettingsMenuSection.ALARM_HEALTH -> {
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
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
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
                                            OutlinedButton(
                                                onClick = viewModel::refreshHealth,
                                                colors = DiemleafButtonStyles.outlinedActionColors(),
                                                border = DiemleafButtonStyles.crispOutlineBorder(),
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) {
                                                Text("Refresh")
                                            }
                                        }
                                    }

                                    SettingsMenuSection.ZERO_PII_PRIVACY -> {
                                        Text(
                                            text = "Diemleaf operates 100% offline with zero INTERNET permission. Your events, reminders, unscheduled notes, and search queries never leave your device, and no analytics or ad SDKs are included.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    SettingsMenuSection.OFFLINE_PORTABILITY -> {
                                        Text(
                                            text = "Export your events and reminders to standard RFC 5545 (.ics) files or import calendars from other apps via Android Storage Access Framework.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

                                    // Each category ('Core Boolean', 'Wildcard & Proximity', 'Tags & Triage',
                                    // 'Scoped Fields', 'Date & Schedule Filters') converted into nested buttons
                                    SettingsMenuSection.SEARCH_REFERENCE -> {
                                        Text(
                                            text = "Unified Tockslip (Android & macOS) + Sheafmark (macOS) + Diemleaf Master Search Reference. Evaluated strictly in volatile RAM (zero disk history). Write operators with no space after ':' or '-'. Precedence: ( ) -> - / NOT -> AROUND(N) -> AND -> OR / |.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        searchReferenceCategories.forEach { category ->
                                            val catExpanded = expandedSearchRefCategory == category
                                            val catOperators = DiemleafSearchHelpCatalog.operators.filter { it.category == category }
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                NestedSettingsMenuButton(
                                                    title = category,
                                                    isSelected = catExpanded,
                                                    onClick = {
                                                        expandedSearchRefCategory = if (catExpanded) null else category
                                                    },
                                                )
                                                if (catExpanded) {
                                                    Card(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        colors = CardDefaults.cardColors(
                                                            containerColor = MaterialTheme.colorScheme.surface,
                                                        ),
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.padding(14.dp),
                                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                                        ) {
                                                            catOperators.forEachIndexed { idx, op ->
                                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                                    Text(
                                                                        text = op.syntax,
                                                                        fontFamily = FontFamily.Monospace,
                                                                        fontWeight = FontWeight.Bold,
                                                                        style = MaterialTheme.typography.bodySmall,
                                                                        color = MaterialTheme.colorScheme.onSurface,
                                                                    )
                                                                    Text(
                                                                        text = op.behavior,
                                                                        style = MaterialTheme.typography.bodySmall,
                                                                        color = MaterialTheme.colorScheme.onSurface,
                                                                    )
                                                                    Text(
                                                                        text = "Example: ${op.example}",
                                                                        fontFamily = FontFamily.Monospace,
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    )
                                                                }
                                                                if (idx < catOperators.lastIndex) {
                                                                    HorizontalDivider()
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    SettingsMenuSection.LEGAL_LICENSES -> {
                                        Text(
                                            text = "Application License: Apache License, Version 2.0 (Copyright 2026 Diemleaf Contributors).",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "Third-Party Open-Source Components:\n- AndroidX Jetpack (core-ktx, lifecycle, activity-compose, compose, material3, navigation-compose, room, datastore, work, glance): Apache License 2.0 (The Android Open Source Project)\n- Kotlin Standard Library & Kotlinx Coroutines: Apache License 2.0 (JetBrains s.r.o.)\n- Dagger Hilt: Apache License 2.0 (Google LLC)",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        Text(
                                            text = "Trademarks & Statutory Rights: Diemleaf is an independent software project and is not affiliated with or endorsed by Apple Inc., Google LLC, Microsoft Corporation, or Dropbox, Inc. Nothing in these terms excludes, restricts, or modifies any non-excludable statutory consumer guarantee under the Australian Consumer Law (Competition and Consumer Act 2010 (Cth)) or applicable international law.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    SettingsMenuSection.PRIVACY_SECURITY -> {
                                        Text(
                                            text = "1. OS-Enforced Zero-Network Air-Gap: Diemleaf omits android.permission.INTERNET completely. Zero personal information, calendar events, reminders, search queries, crash logs, or advertising identifiers are ever transmitted.",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        Text(
                                            text = "2. Plain-Text Anti-Phishing & Anti-Emoji Hardening: Automatic URL linkification and graphical emoji/emoticon substitution are disabled across all elements so untrusted text cannot disguise phishing links or Rich-Text attachments.",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        Text(
                                            text = "3. OWASP MASVS v2.1 Controls: Internal alarm receivers are non-exported, android:allowBackup is disabled for the private database, and RFC 5545 .ics imports enforce strict 10 MB byte caps, 2,000-item ceilings, and control-character scrubbing.",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        Text(
                                            text = "4. Australian Privacy Act APP 1.7-1.9 & EU AI Act Art. 50 Transparency: Natural-language date/time parsing is deterministic, assistive, runs 100% locally on your device, and requires explicit user confirmation before saving.",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }

                                    SettingsMenuSection.ABOUT -> {
                                        Text(
                                            text = "Diemleaf — Integrated Plain-Text Calendar & Reminders\nVersion: 1.0.0 (Build rc13)\nPackage: com.crispvanelabs.diemleaf\nTarget Platform: Android 16 (API 36, minSdk 26)\nStorage Engine: Bi-Directional Single-Instance Markdown Vault + Local Room SQLite\nNetwork Permissions: None (100% Offline Local-First)",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }

                                    SettingsMenuSection.REPORT_CONCERN -> {
                                        Text(
                                            text = "Because Diemleaf operates 100% offline with zero network permissions, concerns and feedback are never auto-transmitted from your device.",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        Text(
                                            text = "How to Report a Bug, Accessibility Issue, or Security Concern:\n1. For usability, accessibility (WCAG 2.2 AA), or feature feedback, submit a report through the official Google Play Store listing support contact for Diemleaf.\n2. For security vulnerabilities (EU Cyber Resilience Act Art. 14 coordinated disclosure), submit a private advisory via the repository Security -> Advisories tab without posting personal schedule files.\n3. Include your Android version, device model, and plain-text steps to reproduce.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun NestedSettingsMenuButton(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val displayTitle = if (isSelected) "✓ $title" else title
    OutlinedButton(
        onClick = onClick,
        colors = DiemleafButtonStyles.selectableOutlinedButtonColors(isSelected),
        border = DiemleafButtonStyles.selectableOutlineBorder(isSelected),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Start,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (isSelected) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                contentDescription = if (isSelected) "Collapse $title" else "Expand $title",
            )
        }
    }
}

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
