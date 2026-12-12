package com.crispvanelabs.diemleaf.core.interop.markdown

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import com.crispvanelabs.diemleaf.core.database.dao.CollectionDao
import com.crispvanelabs.diemleaf.core.database.dao.ScheduleItemDao
import com.crispvanelabs.diemleaf.core.database.entity.CollectionEntity
import com.crispvanelabs.diemleaf.core.database.mapper.toAlertEntities
import com.crispvanelabs.diemleaf.core.database.mapper.toDomain
import com.crispvanelabs.diemleaf.core.database.mapper.toEntity
import com.crispvanelabs.diemleaf.core.database.mapper.toSubtaskEntities
import com.crispvanelabs.diemleaf.core.datastore.ThemeMode
import com.crispvanelabs.diemleaf.core.datastore.ThemePreferencesRepository
import com.crispvanelabs.diemleaf.core.datastore.UnscheduledNotesRepository
import com.crispvanelabs.diemleaf.core.datastore.VaultPreferencesRepository
import com.crispvanelabs.diemleaf.core.scheduling.ImmediateAlarmCoordinator
import com.crispvanelabs.diemleaf.core.scheduling.RecurrenceHorizonWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

data class VaultSyncState(
    val activeFolderLabel: String = "Local Diemleaf Vault (Default)",
    val isCustomSafFolder: Boolean = false,
    val isLiveSyncRunning: Boolean = false,
    val calendarFileCount: Int = 0,
    val reminderFileCount: Int = 0,
    val lastSyncedAtMs: Long? = null,
    val lastPollMicros: Long = 0L,
    val statusMessage: String? = null,
)

/**
 * Bi-directional live sync engine bridging Room's fast local query index with the user's
 * Markdown folder (Local folder, Google Drive, OneDrive, Dropbox, or iCloud Drive via SAF).
 *
 * Strictly checks for existing `Calendar_Diemleaf`, `Reminders_Diemleaf`, and `Settings_Diemleaf`
 * folders first, reuses existing folders if present, creates only if missing, and prevents duplicates.
 */
@Singleton
class MarkdownVaultSyncEngine @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val collectionDao: CollectionDao,
    private val scheduleItemDao: ScheduleItemDao,
    private val themePreferences: ThemePreferencesRepository,
    private val unscheduledNotesRepository: UnscheduledNotesRepository,
    private val vaultPreferences: VaultPreferencesRepository,
    private val immediateAlarmCoordinator: ImmediateAlarmCoordinator,
) {
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()

    private val _syncState = MutableStateFlow(VaultSyncState())
    val syncState: StateFlow<VaultSyncState> = _syncState.asStateFlow()

    private var lastFingerprint: Map<String, Pair<Long, Long>> = emptyMap()
    private var pollJob: Job? = null
    private var fileObservers: List<FileObserver> = emptyList()
    private var contentObserver: ContentObserver? = null

    fun defaultLocalVaultDir(): File {
        val base = appContext.getExternalFilesDir(null) ?: appContext.filesDir
        // Reuse existing DiemleafVault folder case-insensitively if present; create only if missing
        val existing = base.listFiles()?.firstOrNull {
            it.isDirectory && it.name.equals("DiemleafVault", ignoreCase = true)
        }
        return existing ?: File(base, "DiemleafVault").apply { mkdirs() }
    }

    private suspend fun resolveStorage(): MarkdownVaultStorage {
        val cfg = vaultPreferences.config.first()
        val uriStr = cfg.treeUriString
        if (!uriStr.isNullOrBlank()) {
            val safStorage = SafTreeVaultStorage(
                context = appContext,
                safTreeUri = Uri.parse(uriStr),
                displayPath = cfg.displayLabel,
            )
            if (safStorage.isAccessible()) {
                return safStorage
            }
            // Selected cloud/Google Drive folder was deleted or access was revoked -> fall back cleanly
            vaultPreferences.resetToDefaultLocalVault()
        }
        return LocalFileVaultStorage(defaultLocalVaultDir())
    }

    fun startLiveSync() {
        if (pollJob?.isActive == true) return
        pollJob = engineScope.launch {
            _syncState.update { it.copy(isLiveSyncRunning = true) }
            syncMutex.withLock {
                val storage = resolveStorage()
                storage.ensureFolders()
            }
            reattachWatchers()
            syncNowInternal()

            while (isActive) {
                delay(250L)
                val startNs = System.nanoTime()
                val changed = hasMetadataChanged()
                val elapsedMicros = (System.nanoTime() - startNs) / 1_000L
                _syncState.update { it.copy(lastPollMicros = elapsedMicros) }
                if (changed) {
                    syncNowInternal()
                }
            }
        }
    }

    fun stopLiveSync() {
        pollJob?.cancel()
        pollJob = null
        detachWatchers()
        _syncState.update { it.copy(isLiveSyncRunning = false) }
    }

    fun triggerImmediateSync() {
        engineScope.launch {
            syncNowInternal()
        }
    }

    fun pushItemToMarkdownAsync(itemId: String) {
        engineScope.launch {
            syncMutex.withLock {
                runCatching {
                    val storage = resolveStorage()
                    storage.ensureFolders()
                    val details = scheduleItemDao.getById(itemId) ?: return@runCatching
                    val domain = details.toDomain()
                    val folder = MarkdownItemCodec.targetFolderFor(domain.kind)
                    val fileName = MarkdownItemCodec.fileNameFor(domain)
                    val shortId = domain.id.replace("-", "").take(8)
                    val content = MarkdownItemCodec.serializeItem(domain, details.item.updatedAtMs)
                    storage.writeText(folder, fileName, content)
                    storage.removeDuplicatesForItem(shortId, folder, fileName)
                    refreshFingerprint(storage)
                }
            }
        }
    }

    suspend fun deleteItemEverywhere(itemId: String) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            runCatching {
                val storage = resolveStorage()
                val shortId = itemId.replace("-", "").take(8)
                if (shortId.isNotBlank()) {
                    storage.deleteAllForItem(shortId)
                }
                immediateAlarmCoordinator.cancelAllForItem(itemId)
                scheduleItemDao.deleteById(itemId)
                immediateAlarmCoordinator.rescheduleAllNow()
                RecurrenceHorizonWorker.enqueueImmediate(appContext)
                refreshFingerprint(storage)
            }
        }
    }

    fun pushSettingsToMarkdownAsync(themeMode: ThemeMode) {
        engineScope.launch {
            syncMutex.withLock {
                runCatching {
                    val nowMs = Instant.now().toEpochMilli()
                    vaultPreferences.setThemeUpdatedAtMs(nowMs)
                    val storage = resolveStorage()
                    storage.ensureFolders()
                    val md = MarkdownItemCodec.serializeSettings(themeMode, nowMs)
                    storage.writeText(
                        MarkdownItemCodec.FOLDER_SETTINGS,
                        MarkdownItemCodec.SETTINGS_FILENAME,
                        md,
                    )
                    refreshFingerprint(storage)
                }
            }
        }
    }

    fun pushUnscheduledToMarkdownAsync() {
        engineScope.launch {
            syncMutex.withLock {
                runCatching {
                    val snap = unscheduledNotesRepository.snapshot.first()
                    val storage = resolveStorage()
                    storage.ensureFolders()
                    val ts = if (snap.updatedAtMs > 0L) snap.updatedAtMs else Instant.now().toEpochMilli()
                    val md = MarkdownItemCodec.serializeUnscheduledNotes(snap.notes, ts)
                    storage.writeText(
                        MarkdownItemCodec.FOLDER_SETTINGS,
                        MarkdownItemCodec.UNSCHEDULED_FILENAME,
                        md,
                    )
                    refreshFingerprint(storage)
                }
            }
        }
    }

    suspend fun switchToCustomFolder(treeUri: Uri, displayLabel: String) {
        vaultPreferences.setCustomVaultUri(treeUri.toString(), displayLabel)
        lastFingerprint = emptyMap()
        syncMutex.withLock {
            resolveStorage().ensureFolders()
        }
        reattachWatchers()
        syncNowInternal()
    }

    suspend fun resetToDefaultLocalFolder() {
        vaultPreferences.resetToDefaultLocalVault()
        lastFingerprint = emptyMap()
        syncMutex.withLock {
            resolveStorage().ensureFolders()
        }
        reattachWatchers()
        syncNowInternal()
    }

    private suspend fun hasMetadataChanged(): Boolean = runCatching {
        val storage = resolveStorage()
        val current = buildFingerprint(storage)
        current != lastFingerprint
    }.getOrDefault(false)

    private fun buildFingerprint(storage: MarkdownVaultStorage): Map<String, Pair<Long, Long>> {
        val map = mutableMapOf<String, Pair<Long, Long>>()
        for (folder in listOf(
            MarkdownItemCodec.FOLDER_CALENDAR,
            MarkdownItemCodec.FOLDER_REMINDERS,
            MarkdownItemCodec.FOLDER_SETTINGS,
        )) {
            storage.listMarkdownFiles(folder).forEach { meta ->
                map["$folder/${meta.fileName}"] = meta.lastModifiedMs to meta.sizeBytes
            }
        }
        return map
    }

    private fun refreshFingerprint(storage: MarkdownVaultStorage) {
        lastFingerprint = buildFingerprint(storage)
        val calCount = lastFingerprint.keys.count { it.startsWith("${MarkdownItemCodec.FOLDER_CALENDAR}/") }
        val remCount = lastFingerprint.keys.count { it.startsWith("${MarkdownItemCodec.FOLDER_REMINDERS}/") }
        _syncState.update {
            it.copy(
                activeFolderLabel = storage.displayPath,
                isCustomSafFolder = storage.safTreeUri != null,
                calendarFileCount = calCount,
                reminderFileCount = remCount,
                lastSyncedAtMs = Instant.now().toEpochMilli(),
            )
        }
    }

    private suspend fun syncNowInternal() = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            runCatching {
                val storage = resolveStorage()
                storage.ensureFolders()

                // 1. Seed default collections so Room FK inserts never fail
                collectionDao.insertDefaultsIfAbsent(
                    listOf(
                        CollectionEntity("inbox", "Inbox", "primary", "inbox", 0),
                        CollectionEntity("personal", "Personal", "secondary", "calendar", 1),
                    )
                )

                // 2. Bi-directional Settings_Diemleaf/settings.md sync
                val localTheme = themePreferences.themeMode.first()
                val cfg = vaultPreferences.config.first()
                val settingsText = storage.readText(
                    MarkdownItemCodec.FOLDER_SETTINGS,
                    MarkdownItemCodec.SETTINGS_FILENAME,
                )
                if (settingsText == null) {
                    val nowMs = Instant.now().toEpochMilli()
                    vaultPreferences.setThemeUpdatedAtMs(nowMs)
                    storage.writeText(
                        MarkdownItemCodec.FOLDER_SETTINGS,
                        MarkdownItemCodec.SETTINGS_FILENAME,
                        MarkdownItemCodec.serializeSettings(localTheme, nowMs),
                    )
                } else {
                    val parsedSettings = MarkdownItemCodec.parseSettings(settingsText, 0L)
                    if (parsedSettings != null && parsedSettings.updatedAtMs > cfg.themeUpdatedAtMs) {
                        themePreferences.setThemeMode(parsedSettings.themeMode)
                        vaultPreferences.setThemeUpdatedAtMs(parsedSettings.updatedAtMs)
                    } else if (cfg.themeUpdatedAtMs > (parsedSettings?.updatedAtMs ?: 0L)) {
                        storage.writeText(
                            MarkdownItemCodec.FOLDER_SETTINGS,
                            MarkdownItemCodec.SETTINGS_FILENAME,
                            MarkdownItemCodec.serializeSettings(localTheme, cfg.themeUpdatedAtMs),
                        )
                    }
                }

                // 2b. Bi-directional Settings_Diemleaf/unscheduled.md sync
                val localUnsched = unscheduledNotesRepository.snapshot.first()
                val unschedText = storage.readText(
                    MarkdownItemCodec.FOLDER_SETTINGS,
                    MarkdownItemCodec.UNSCHEDULED_FILENAME,
                )
                if (unschedText == null) {
                    if (localUnsched.notes.isNotEmpty()) {
                        val ts = if (localUnsched.updatedAtMs > 0L) localUnsched.updatedAtMs else Instant.now().toEpochMilli()
                        storage.writeText(
                            MarkdownItemCodec.FOLDER_SETTINGS,
                            MarkdownItemCodec.UNSCHEDULED_FILENAME,
                            MarkdownItemCodec.serializeUnscheduledNotes(localUnsched.notes, ts),
                        )
                    }
                } else {
                    val parsedUnsched = MarkdownItemCodec.parseUnscheduledNotes(unschedText, 0L)
                    if (parsedUnsched != null && parsedUnsched.updatedAtMs > localUnsched.updatedAtMs) {
                        unscheduledNotesRepository.replaceAllFromSync(
                            parsedUnsched.notes,
                            parsedUnsched.updatedAtMs,
                        )
                    } else if (localUnsched.updatedAtMs > (parsedUnsched?.updatedAtMs ?: 0L)) {
                        storage.writeText(
                            MarkdownItemCodec.FOLDER_SETTINGS,
                            MarkdownItemCodec.UNSCHEDULED_FILENAME,
                            MarkdownItemCodec.serializeUnscheduledNotes(
                                localUnsched.notes,
                                localUnsched.updatedAtMs,
                            ),
                        )
                    }
                }

                // 3. Read all Room items & all Markdown files in Calendar_Diemleaf/ and Reminders_Diemleaf/
                val roomItems = scheduleItemDao.getAllNonCancelledSnapshot()
                    .associateBy { it.item.id }

                val diskFiles = (
                    storage.listMarkdownFiles(MarkdownItemCodec.FOLDER_CALENDAR) +
                        storage.listMarkdownFiles(MarkdownItemCodec.FOLDER_REMINDERS)
                    )

                val diskParsedById = mutableMapOf<String, Pair<VaultFileMeta, MarkdownItemCodec.ParsedMarkdownItem>>()
                var alarmsNeedRefresh = false

                for (meta in diskFiles) {
                    val text = storage.readText(meta.folderName, meta.fileName) ?: continue
                    val parsed = MarkdownItemCodec.parseItem(
                        markdown = text,
                        folderName = meta.folderName,
                        fallbackFileName = meta.fileName,
                        fallbackModifiedMs = meta.lastModifiedMs,
                    ) ?: continue

                    val existing = diskParsedById[parsed.item.id]
                    if (existing == null || parsed.updatedAtMs > existing.second.updatedAtMs) {
                        diskParsedById[parsed.item.id] = meta to parsed
                    }
                }

                // 4. Reconcile Disk -> Room (newer or brand-new external Markdown files)
                for ((id, pair) in diskParsedById) {
                    val (meta, parsed) = pair
                    val roomRow = roomItems[id]
                    val diskTs = maxOf(parsed.updatedAtMs, meta.lastModifiedMs)
                    if (roomRow == null || diskTs > roomRow.item.updatedAtMs + 500L) {
                        val item = parsed.item
                        scheduleItemDao.upsertItemWithDetails(
                            item = item.toEntity(
                                createdAtMs = roomRow?.item?.createdAtMs ?: diskTs,
                                updatedAtMs = diskTs,
                            ),
                            subtasks = item.toSubtaskEntities(),
                            alerts = item.toAlertEntities(),
                            tags = item.tags,
                        )
                        alarmsNeedRefresh = true
                    }
                }

                // 5. Reconcile Room -> Disk (new app items or newer app edits)
                for ((id, roomRow) in roomItems) {
                    val diskEntry = diskParsedById[id]
                    val diskTs = diskEntry?.let { maxOf(it.second.updatedAtMs, it.first.lastModifiedMs) } ?: -1L
                    if (diskEntry == null || roomRow.item.updatedAtMs > diskTs + 500L) {
                        val domain = roomRow.toDomain()
                        val folder = MarkdownItemCodec.targetFolderFor(domain.kind)
                        val fileName = MarkdownItemCodec.fileNameFor(domain)
                        val shortId = domain.id.replace("-", "").take(8)
                        val md = MarkdownItemCodec.serializeItem(domain, roomRow.item.updatedAtMs)
                        storage.writeText(folder, fileName, md)
                        storage.removeDuplicatesForItem(shortId, folder, fileName)
                    }
                }

                if (alarmsNeedRefresh) {
                    immediateAlarmCoordinator.rescheduleAllNow()
                    RecurrenceHorizonWorker.enqueueImmediate(appContext)
                }

                refreshFingerprint(storage)
                _syncState.update { it.copy(statusMessage = null) }
            }.onFailure { err ->
                _syncState.update {
                    it.copy(statusMessage = "Sync warning: ${err.message ?: "unable to access folder"}")
                }
            }
        }
    }

    private suspend fun reattachWatchers() {
        detachWatchers()
        val storage = resolveStorage()
        val localDir = storage.localRootDir
        if (localDir != null) {
            val mask = FileObserver.CLOSE_WRITE or
                FileObserver.MOVED_TO or
                FileObserver.MOVED_FROM or
                FileObserver.CREATE or
                FileObserver.DELETE
            val dirs = listOf(
                File(localDir, MarkdownItemCodec.FOLDER_CALENDAR),
                File(localDir, MarkdownItemCodec.FOLDER_REMINDERS),
                File(localDir, MarkdownItemCodec.FOLDER_SETTINGS),
            ).filter { it.exists() && it.isDirectory }
            fileObservers = dirs.map { dir ->
                @Suppress("DEPRECATION")
                object : FileObserver(dir.absolutePath, mask) {
                    override fun onEvent(event: Int, path: String?) {
                        if (path != null && path.endsWith(".md", ignoreCase = true)) {
                            triggerImmediateSync()
                        }
                    }
                }.also { it.startWatching() }
            }
        } else {
            val treeUri = storage.safTreeUri ?: return
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    triggerImmediateSync()
                }
            }
            runCatching {
                appContext.contentResolver.registerContentObserver(treeUri, true, observer)
                contentObserver = observer
            }
        }
    }

    private fun detachWatchers() {
        fileObservers.forEach { runCatching { it.stopWatching() } }
        fileObservers = emptyList()
        contentObserver?.let { obs ->
            runCatching { appContext.contentResolver.unregisterContentObserver(obs) }
        }
        contentObserver = null
    }
}
