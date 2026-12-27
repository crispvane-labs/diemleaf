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
import com.crispvanelabs.diemleaf.core.datastore.UnscheduledDraftNote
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
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class VaultSyncState(
    val activeFolderLabel: String = "Local Diemleaf Vault (Default)",
    val isCustomSafFolder: Boolean = false,
    val isLiveSyncRunning: Boolean = false,
    val calendarFileCount: Int = 0,
    val reminderFileCount: Int = 0,
    val unscheduledFileCount: Int = 0,
    val lastSyncedAtMs: Long? = null,
    val lastPollMicros: Long = 0L,
    val statusMessage: String? = null,
)

/**
 * Bi-directional live sync engine bridging Room's fast local query index with the user's
 * Markdown vault (`Calendar_Diemleaf/`, `Reminders_Diemleaf/`, `Unscheduled_Diemleaf/`,
 * and `Settings_Diemleaf/`).
 *
 * Deletion architecture:
 * - Local Room / DataStore deletion executes immediately (<10 ms) without waiting on cloud SAF locks,
 *   recording tombstones so concurrent cloud sync never resurrects in-flight deleted files,
 *   while background I/O removes the `.md` file from Google Drive or local disk asynchronously.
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

    // Tombstone sets preventing background sync from resurrecting items whose cloud .md file delete is in flight
    private val deletedItemTombstones = ConcurrentHashMap.newKeySet<String>()
    private val deletedShortIdTombstones = ConcurrentHashMap.newKeySet<String>()
    private val deletedUnscheduledTombstones = ConcurrentHashMap.newKeySet<String>()

    private val _syncState = MutableStateFlow(VaultSyncState())
    val syncState: StateFlow<VaultSyncState> = _syncState.asStateFlow()

    private var lastFingerprint: Map<String, Pair<Long, Long>> = emptyMap()
    private var pollJob: Job? = null
    private var fileObservers: List<FileObserver> = emptyList()
    private var contentObserver: ContentObserver? = null

    fun defaultLocalVaultDir(): File {
        val base = appContext.getExternalFilesDir(null) ?: appContext.filesDir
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
                val isSaf = _syncState.value.isCustomSafFolder
                // Local POSIX folders poll in microseconds every 250ms; cloud SAF uses ContentObserver + 2.5s cadence
                delay(if (isSaf) 2_500L else 250L)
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
        deletedItemTombstones.remove(itemId)
        val shortId = itemId.replace("-", "").take(8)
        if (shortId.isNotBlank()) deletedShortIdTombstones.remove(shortId)

        engineScope.launch {
            syncMutex.withLock {
                runCatching {
                    val storage = resolveStorage()
                    storage.ensureFolders()
                    val details = scheduleItemDao.getById(itemId) ?: return@runCatching
                    val domain = details.toDomain()
                    val folder = MarkdownItemCodec.targetFolderFor(domain.kind)
                    val fileName = MarkdownItemCodec.fileNameFor(domain)
                    val content = MarkdownItemCodec.serializeItem(domain, details.item.updatedAtMs)
                    storage.writeText(folder, fileName, content)
                    storage.removeDuplicatesForItem(shortId, folder, fileName)
                    refreshFingerprint(storage)
                }
            }
        }
    }

    /**
     * Near-instant deletion (<10ms UI latency):
     * 1. Marks tombstones and deletes immediately from local Room without waiting on cloud SAF locks.
     * 2. Asynchronously cancels alarms and deletes the `.md` file from `Calendar_Diemleaf` or `Reminders_Diemleaf`
     *    in local storage or Google Drive.
     */
    suspend fun deleteItemEverywhere(itemId: String) {
        if (itemId.isBlank()) return
        val shortId = itemId.replace("-", "").take(8)
        deletedItemTombstones.add(itemId)
        if (shortId.isNotBlank()) {
            deletedShortIdTombstones.add(shortId)
        }

        // Cancel scheduled OS alarms BEFORE deleting from Room (avoid cascade dropping trigger IDs first)
        withContext(Dispatchers.IO) {
            runCatching { immediateAlarmCoordinator.cancelAllForItem(itemId) }
            scheduleItemDao.deleteById(itemId)
        }

        // Non-blocking background alarm reschedule + cloud/local .md file deletion
        engineScope.launch {
            runCatching {
                immediateAlarmCoordinator.rescheduleAllNow()
                RecurrenceHorizonWorker.enqueueImmediate(appContext)
            }
            syncMutex.withLock {
                runCatching {
                    val storage = resolveStorage()
                    if (shortId.isNotBlank()) {
                        storage.deleteAllForItem(shortId)
                    }
                    refreshFingerprint(storage)
                }
            }
        }
    }

    fun pushUnscheduledNoteAsync(note: UnscheduledDraftNote) {
        deletedUnscheduledTombstones.remove(note.id)
        engineScope.launch {
            syncMutex.withLock {
                runCatching {
                    val storage = resolveStorage()
                    storage.ensureFolders()
                    val fileName = MarkdownItemCodec.unscheduledFileNameFor(note)
                    val content = MarkdownItemCodec.serializeSingleUnscheduledNote(note)
                    storage.deleteAllForUnscheduledNote(note.id)
                    storage.writeText(MarkdownItemCodec.FOLDER_UNSCHEDULED, fileName, content)
                    refreshFingerprint(storage)
                }
            }
        }
    }

    /**
     * Near-instant deletion of an unscheduled note from local DataStore, followed by non-blocking
     * background deletion of its `.md` file inside `Unscheduled_Diemleaf/`.
     */
    suspend fun deleteUnscheduledNoteFast(noteId: String) {
        if (noteId.isBlank()) return
        deletedUnscheduledTombstones.add(noteId)
        withContext(Dispatchers.IO) {
            unscheduledNotesRepository.removeNote(noteId)
        }
        engineScope.launch {
            syncMutex.withLock {
                runCatching {
                    val storage = resolveStorage()
                    storage.deleteAllForUnscheduledNote(noteId)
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
                    val activeIds = snap.notes.map { it.id }.toSet()
                    // Remove any disk files in Unscheduled_Diemleaf/ whose ID is no longer active
                    storage.listMarkdownFiles(MarkdownItemCodec.FOLDER_UNSCHEDULED).forEach { meta ->
                        val text = storage.readText(meta.folderName, meta.fileName)
                        val parsed = text?.let {
                            MarkdownItemCodec.parseSingleUnscheduledNote(it, meta.fileName, meta.lastModifiedMs)
                        }
                        if (parsed != null && parsed.id !in activeIds) {
                            storage.deleteFile(MarkdownItemCodec.FOLDER_UNSCHEDULED, meta.fileName)
                        }
                    }
                    snap.notes.forEach { note ->
                        val fileName = MarkdownItemCodec.unscheduledFileNameFor(note)
                        val md = MarkdownItemCodec.serializeSingleUnscheduledNote(note)
                        storage.writeText(MarkdownItemCodec.FOLDER_UNSCHEDULED, fileName, md)
                    }
                    refreshFingerprint(storage)
                }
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
        if (syncMutex.isLocked) return@runCatching false
        val storage = resolveStorage()
        val current = buildFingerprint(storage)
        current != lastFingerprint
    }.getOrDefault(false)

    private fun buildFingerprint(storage: MarkdownVaultStorage): Map<String, Pair<Long, Long>> {
        val map = mutableMapOf<String, Pair<Long, Long>>()
        for (folder in listOf(
            MarkdownItemCodec.FOLDER_CALENDAR,
            MarkdownItemCodec.FOLDER_REMINDERS,
            MarkdownItemCodec.FOLDER_UNSCHEDULED,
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
        val unschedCount = lastFingerprint.keys.count { it.startsWith("${MarkdownItemCodec.FOLDER_UNSCHEDULED}/") }
        _syncState.update {
            it.copy(
                activeFolderLabel = storage.displayPath,
                isCustomSafFolder = storage.safTreeUri != null,
                calendarFileCount = calCount,
                reminderFileCount = remCount,
                unscheduledFileCount = unschedCount,
                lastSyncedAtMs = Instant.now().toEpochMilli(),
            )
        }
    }

    private suspend fun syncNowInternal() = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            runCatching {
                val storage = resolveStorage()
                storage.ensureFolders()

                collectionDao.insertDefaultsIfAbsent(
                    listOf(
                        CollectionEntity("inbox", "Inbox", "primary", "inbox", 0),
                        CollectionEntity("personal", "Personal", "secondary", "calendar", 1),
                    )
                )

                // 1. Bi-directional Settings_Diemleaf/settings.md sync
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

                // 2. Migrate any legacy Settings_Diemleaf/unscheduled.md into Unscheduled_Diemleaf/*.md once
                val legacyUnschedText = storage.readText(
                    MarkdownItemCodec.FOLDER_SETTINGS,
                    MarkdownItemCodec.LEGACY_UNSCHEDULED_FILENAME,
                )
                if (legacyUnschedText != null) {
                    val legacyParsed = MarkdownItemCodec.parseLegacyUnscheduledNotes(legacyUnschedText, 0L)
                    legacyParsed?.notes?.forEach { legacyNote ->
                        if (legacyNote.id !in deletedUnscheduledTombstones) {
                            storage.writeText(
                                MarkdownItemCodec.FOLDER_UNSCHEDULED,
                                MarkdownItemCodec.unscheduledFileNameFor(legacyNote),
                                MarkdownItemCodec.serializeSingleUnscheduledNote(legacyNote),
                            )
                        }
                    }
                    storage.deleteFile(
                        MarkdownItemCodec.FOLDER_SETTINGS,
                        MarkdownItemCodec.LEGACY_UNSCHEDULED_FILENAME,
                    )
                }

                // 3. Bi-directional Unscheduled_Diemleaf/*.md sync
                val localUnschedSnap = unscheduledNotesRepository.snapshot.first()
                val localUnschedById = localUnschedSnap.notes.associateBy { it.id }
                val diskUnschedMetas = storage.listMarkdownFiles(MarkdownItemCodec.FOLDER_UNSCHEDULED)
                val mergedUnsched = LinkedHashMap<String, UnscheduledDraftNote>()

                // Keep all local unscheduled notes first
                localUnschedSnap.notes.forEach { note ->
                    if (note.id !in deletedUnscheduledTombstones) {
                        mergedUnsched[note.id] = note
                    }
                }

                // Pull external or existing unscheduled .md files (excluding tombstoned IDs)
                val diskUnschedIds = mutableSetOf<String>()
                for (meta in diskUnschedMetas) {
                    val text = storage.readText(meta.folderName, meta.fileName) ?: continue
                    val parsed = MarkdownItemCodec.parseSingleUnscheduledNote(
                        markdown = text,
                        fallbackFileName = meta.fileName,
                        fallbackModifiedMs = meta.lastModifiedMs,
                    ) ?: continue
                    if (parsed.id in deletedUnscheduledTombstones) {
                        storage.deleteFile(MarkdownItemCodec.FOLDER_UNSCHEDULED, meta.fileName)
                        continue
                    }
                    diskUnschedIds.add(parsed.id)
                    if (parsed.id !in mergedUnsched) {
                        mergedUnsched[parsed.id] = parsed
                    }
                }

                // Push any local unscheduled notes not yet written to Unscheduled_Diemleaf/
                for ((id, note) in mergedUnsched) {
                    if (id !in diskUnschedIds) {
                        storage.writeText(
                            MarkdownItemCodec.FOLDER_UNSCHEDULED,
                            MarkdownItemCodec.unscheduledFileNameFor(note),
                            MarkdownItemCodec.serializeSingleUnscheduledNote(note),
                        )
                    }
                }

                if (mergedUnsched.keys != localUnschedById.keys) {
                    val sorted = mergedUnsched.values.sortedByDescending { it.createdAtMs }
                    unscheduledNotesRepository.replaceAllFromSync(sorted, Instant.now().toEpochMilli())
                }

                // 4. Heal any recurring items stuck in COMPLETED status before reading Room & Disk
                val repairedCount = scheduleItemDao.repairCompletedRecurringItems(Instant.now().toEpochMilli())
                val roomItems = scheduleItemDao.getAllNonCancelledSnapshot()
                    .associateBy { it.item.id }

                val diskFiles = (
                    storage.listMarkdownFiles(MarkdownItemCodec.FOLDER_CALENDAR) +
                        storage.listMarkdownFiles(MarkdownItemCodec.FOLDER_REMINDERS)
                    )

                val diskParsedById = mutableMapOf<String, Pair<VaultFileMeta, MarkdownItemCodec.ParsedMarkdownItem>>()
                var alarmsNeedRefresh = repairedCount > 0

                for (meta in diskFiles) {
                    val matchesTombstonedShortId = deletedShortIdTombstones.any { shortId ->
                        meta.fileName.endsWith("-$shortId.md", ignoreCase = true)
                    }
                    if (matchesTombstonedShortId) {
                        storage.deleteFile(meta.folderName, meta.fileName)
                        continue
                    }

                    val text = storage.readText(meta.folderName, meta.fileName) ?: continue
                    val parsed = MarkdownItemCodec.parseItem(
                        markdown = text,
                        folderName = meta.folderName,
                        fallbackFileName = meta.fileName,
                        fallbackModifiedMs = meta.lastModifiedMs,
                    ) ?: continue

                    if (parsed.item.id in deletedItemTombstones) {
                        storage.deleteFile(meta.folderName, meta.fileName)
                        continue
                    }

                    val existing = diskParsedById[parsed.item.id]
                    if (existing == null || parsed.updatedAtMs > existing.second.updatedAtMs) {
                        diskParsedById[parsed.item.id] = meta to parsed
                    }
                }

                // 5. Reconcile Disk -> Room (newer or brand-new external Markdown files)
                for ((id, pair) in diskParsedById) {
                    if (id in deletedItemTombstones) continue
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

                // 6. Reconcile Room -> Disk (new app items or newer app edits)
                for ((id, roomRow) in roomItems) {
                    if (id in deletedItemTombstones) continue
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
                File(localDir, MarkdownItemCodec.FOLDER_UNSCHEDULED),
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
