package com.crispvanelabs.diemleaf.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crispvanelabs.diemleaf.core.database.dao.CollectionDao
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.entity.CollectionEntity
import com.crispvanelabs.diemleaf.core.database.mapper.toAlertEntities
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.database.mapper.toEntity
import com.crispvanelabs.diemleaf.core.database.mapper.toSubtaskEntities
import com.crispvanelabs.diemleaf.core.datastore.ShortcutPreferencesRepository
import com.crispvanelabs.diemleaf.core.datastore.ThemeMode
import com.crispvanelabs.diemleaf.core.datastore.ThemePreferencesRepository
import com.crispvanelabs.diemleaf.core.model.shortcut.DiemleafShortcutAction
import com.crispvanelabs.diemleaf.core.model.shortcut.ShortcutKeyCodec
import com.crispvanelabs.diemleaf.core.interop.IcsExporter
import com.crispvanelabs.diemleaf.core.interop.IcsImporter
import com.crispvanelabs.diemleaf.core.interop.markdown.MarkdownVaultSyncEngine
import com.crispvanelabs.diemleaf.core.interop.markdown.VaultSyncState
import com.crispvanelabs.diemleaf.core.scheduling.AlarmHealthStatus
import com.crispvanelabs.diemleaf.core.scheduling.AlarmScheduler
import com.crispvanelabs.diemleaf.core.scheduling.ImmediateAlarmCoordinator
import com.crispvanelabs.diemleaf.core.scheduling.RecurrenceHorizonWorker
import com.crispvanelabs.diemleaf.core.scheduling.SystemClockMonitor
import com.crispvanelabs.diemleaf.core.scheduling.SystemClockSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject

data class SettingsUiState(
    val alarmHealth: AlarmHealthStatus,
    val clockSnapshot: SystemClockSnapshot,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val shortcuts: Map<DiemleafShortcutAction, String> = DiemleafShortcutAction.vanillaDefaultBindings,
    val vaultSync: VaultSyncState = VaultSyncState(),
    val statusMessage: String? = null,
    val isBusy: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val alarmScheduler: AlarmScheduler,
    private val systemClockMonitor: SystemClockMonitor,
    private val immediateAlarmCoordinator: ImmediateAlarmCoordinator,
    private val themePreferences: ThemePreferencesRepository,
    private val shortcutPreferences: ShortcutPreferencesRepository,
    private val vaultSyncEngine: MarkdownVaultSyncEngine,
    private val collectionDao: CollectionDao,
    private val scheduleItemDao: ScheduleItemDao,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            alarmHealth = alarmScheduler.getHealthStatus(),
            clockSnapshot = systemClockMonitor.clockState.value,
            vaultSync = vaultSyncEngine.syncState.value,
        )
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            themePreferences.themeMode.collect { mode ->
                _uiState.update { it.copy(themeMode = mode) }
            }
        }
        viewModelScope.launch {
            shortcutPreferences.shortcuts.collect { bindings ->
                _uiState.update { it.copy(shortcuts = bindings) }
            }
        }
        viewModelScope.launch {
            vaultSyncEngine.syncState.collect { sync ->
                _uiState.update { it.copy(vaultSync = sync) }
            }
        }
        viewModelScope.launch {
            systemClockMonitor.clockState.collect { snap ->
                _uiState.update { it.copy(clockSnapshot = snap) }
            }
        }
    }

    fun onThemeModeSelected(mode: ThemeMode) {
        viewModelScope.launch {
            themePreferences.setThemeMode(mode)
            vaultSyncEngine.pushSettingsToMarkdownAsync(mode)
        }
    }

    fun onSetShortcut(action: DiemleafShortcutAction, rawShortcut: String) {
        val normalized = ShortcutKeyCodec.normalize(rawShortcut)
        viewModelScope.launch {
            shortcutPreferences.setShortcut(action, normalized)
            _uiState.update {
                it.copy(
                    statusMessage = if (normalized.isEmpty()) {
                        "Cleared shortcut key for ${action.displayName}."
                    } else {
                        "Set shortcut key for ${action.displayName} to $normalized."
                    }
                )
            }
        }
    }

    fun onClearShortcut(action: DiemleafShortcutAction) {
        viewModelScope.launch {
            shortcutPreferences.clearShortcut(action)
            _uiState.update {
                it.copy(statusMessage = "Cleared shortcut key for ${action.displayName}.")
            }
        }
    }

    fun onClearAllShortcuts() {
        viewModelScope.launch {
            shortcutPreferences.clearAllShortcuts()
            _uiState.update {
                it.copy(statusMessage = "Reset all shortcut keys to vanilla default (none assigned).")
            }
        }
    }

    fun onVaultFolderSelected(treeUri: Uri) {
        viewModelScope.launch {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                appContext.contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            val label = treeUri.lastPathSegment
                ?.substringAfter(':')
                ?.ifBlank { treeUri.toString() }
                ?: treeUri.toString()
            vaultSyncEngine.switchToCustomFolder(treeUri, label)
            _uiState.update { it.copy(statusMessage = "Markdown sync folder updated to: $label") }
        }
    }

    fun onResetVaultFolder() {
        viewModelScope.launch {
            vaultSyncEngine.resetToDefaultLocalFolder()
            _uiState.update { it.copy(statusMessage = "Switched back to Local Diemleaf Vault") }
        }
    }

    fun onSyncVaultNow() {
        vaultSyncEngine.triggerImmediateSync()
    }

    fun refreshHealth() {
        val freshClock = systemClockMonitor.refreshNow()
        _uiState.update {
            it.copy(
                alarmHealth = alarmScheduler.getHealthStatus(),
                clockSnapshot = freshClock,
            )
        }
        viewModelScope.launch {
            immediateAlarmCoordinator.rescheduleAllNow()
        }
    }

    fun exportIcs(uri: Uri) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, statusMessage = null) }
        viewModelScope.launch {
            val resultMessage = runCatching {
                val windowItems = scheduleItemDao
                    .observeItemsForWindow(0L, Long.MAX_VALUE / 2)
                    .first()
                val floatingItems = scheduleItemDao.observeFloatingInboxReminders().first()
                val allItems = (windowItems + floatingItems)
                    .distinctBy { it.item.id }
                    .map { it.toDomain() }

                val icsText = IcsExporter.export(allItems)
                withContext(Dispatchers.IO) {
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(icsText.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file")
                }
                "Exported ${allItems.size} items to .ics"
            }.getOrElse { err ->
                "Export failed: ${err.message ?: "unknown error"}"
            }
            _uiState.update { it.copy(isBusy = false, statusMessage = resultMessage) }
        }
    }

    fun importIcs(uri: Uri) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, statusMessage = null) }
        viewModelScope.launch {
            val resultMessage = runCatching {
                val rawText = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        val bytes = input.readNBytes(IcsImporter.MAX_ICS_BYTES + 1)
                        require(bytes.size <= IcsImporter.MAX_ICS_BYTES) {
                            "File exceeds 10 MB safety limit"
                        }
                        bytes.toString(Charsets.UTF_8)
                    } ?: error("Unable to open selected file")
                }

                val parsed = IcsImporter.import(rawText, defaultCollectionId = "personal")
                collectionDao.insertDefaultsIfAbsent(
                    listOf(
                        CollectionEntity("inbox", "Inbox", "primary", "inbox", 0),
                        CollectionEntity("personal", "Personal", "secondary", "calendar", 1),
                    )
                )
                val nowMs = Instant.now().toEpochMilli()
                parsed.items.forEach { item ->
                    val withAlerts = if (item.alerts.isEmpty()) {
                        item.copy(
                            alerts = listOf(
                                com.crispvanelabs.diemleaf.core.model.AlertRule(
                                    id = "${item.id}-alert-0",
                                    offsetMinutes = 0,
                                    deliveryMode = com.crispvanelabs.diemleaf.core.model.DeliveryMode.SILENT_POPUP,
                                ),
                            ),
                        )
                    } else {
                        item
                    }
                    scheduleItemDao.upsertItemWithDetails(
                        item = withAlerts.toEntity(createdAtMs = nowMs, updatedAtMs = nowMs),
                        subtasks = withAlerts.toSubtaskEntities(),
                        alerts = withAlerts.toAlertEntities(),
                    )
                }
                vaultSyncEngine.triggerImmediateSync()
                immediateAlarmCoordinator.rescheduleAllNow()
                RecurrenceHorizonWorker.enqueueImmediate(appContext)
                "Imported ${parsed.items.size} items (${parsed.skippedCount} skipped)"
            }.getOrElse { err ->
                "Import failed: ${err.message ?: "unknown error"}"
            }
            _uiState.update { it.copy(isBusy = false, statusMessage = resultMessage) }
        }
    }
}
