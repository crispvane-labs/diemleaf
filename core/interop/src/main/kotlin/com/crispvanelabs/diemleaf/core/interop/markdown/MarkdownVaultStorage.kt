package com.crispvanelabs.diemleaf.core.interop.markdown

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class VaultFileMeta(
    val folderName: String,
    val fileName: String,
    val lastModifiedMs: Long,
    val sizeBytes: Long,
)

private val allowedVaultFolders = setOf(
    MarkdownItemCodec.FOLDER_CALENDAR,
    MarkdownItemCodec.FOLDER_REMINDERS,
    MarkdownItemCodec.FOLDER_UNSCHEDULED,
    MarkdownItemCodec.FOLDER_SETTINGS,
    MarkdownItemCodec.LEGACY_FOLDER_CALENDAR,
    MarkdownItemCodec.LEGACY_FOLDER_REMINDERS,
    MarkdownItemCodec.LEGACY_FOLDER_SETTINGS,
)

private fun requireVaultFolderName(folderName: String) {
    require(folderName in allowedVaultFolders) { "Unsupported vault folder" }
}

private fun requireVaultFileName(fileName: String) {
    require(
        fileName.isNotBlank() &&
            fileName != "." &&
            fileName != ".." &&
            '/' !in fileName &&
            '\\' !in fileName &&
            '\u0000' !in fileName &&
            fileName.length <= 255
    ) { "Invalid vault file name" }
}

/**
 * Storage abstraction unifying local filesystem folders and Android SAF DocumentFile trees
 * (Google Drive, OneDrive, Dropbox, iCloud Drive sync providers, or user-chosen local folders).
 *
 * Strictly enforces:
 * - Always checks for existing folders first; reuses existing folders and NEVER duplicates
 * - Only `Calendar_Diemleaf/`, `Reminders_Diemleaf/`, `Unscheduled_Diemleaf/`, and `Settings_Diemleaf/` folders
 * - Consolidates any duplicate cloud folders or legacy `Calendar`/`Reminders`/`Settings` folders
 * - Strictly ONE `.md` file per Calendar event, Reminder, or Unscheduled note across the entire vault
 */
interface MarkdownVaultStorage {
    val displayPath: String
    val localRootDir: File?
    val safTreeUri: Uri?

    fun isAccessible(): Boolean
    fun ensureFolders()
    fun listMarkdownFiles(folderName: String): List<VaultFileMeta>
    fun readText(folderName: String, fileName: String): String?
    fun writeText(folderName: String, fileName: String, content: String)
    fun deleteFile(folderName: String, fileName: String)

    /**
     * Enforces single-file-per-item invariant: removes any older file matching [itemShortId]
     * in either `Calendar_Diemleaf/` or `Reminders_Diemleaf/` except `(keepFolder, keepFileName)`.
     */
    fun removeDuplicatesForItem(itemShortId: String, keepFolder: String, keepFileName: String) {
        val suffix = "-$itemShortId.md"
        for (folder in listOf(MarkdownItemCodec.FOLDER_CALENDAR, MarkdownItemCodec.FOLDER_REMINDERS)) {
            listMarkdownFiles(folder).forEach { meta ->
                if (meta.fileName.endsWith(suffix) &&
                    !(folder == keepFolder && meta.fileName == keepFileName)
                ) {
                    deleteFile(folder, meta.fileName)
                }
            }
        }
    }

    fun deleteAllForItem(itemShortId: String) {
        val suffix = "-$itemShortId.md"
        for (folder in listOf(MarkdownItemCodec.FOLDER_CALENDAR, MarkdownItemCodec.FOLDER_REMINDERS)) {
            listMarkdownFiles(folder).forEach { meta ->
                if (meta.fileName.endsWith(suffix)) {
                    deleteFile(folder, meta.fileName)
                }
            }
        }
    }

    fun deleteAllForUnscheduledNote(noteId: String) {
        val cleanId = noteId.replace("-", "").take(10)
        if (cleanId.isBlank()) return
        val suffix = "-$cleanId.md"
        listMarkdownFiles(MarkdownItemCodec.FOLDER_UNSCHEDULED).forEach { meta ->
            if (meta.fileName.endsWith(suffix, ignoreCase = true)) {
                deleteFile(MarkdownItemCodec.FOLDER_UNSCHEDULED, meta.fileName)
            }
        }
    }
}

class LocalFileVaultStorage(
    override val localRootDir: File,
) : MarkdownVaultStorage {

    override val displayPath: String = localRootDir.absolutePath
    override val safTreeUri: Uri? = null

    override fun isAccessible(): Boolean {
        if (!localRootDir.exists()) {
            localRootDir.mkdirs()
        }
        return localRootDir.exists() && localRootDir.isDirectory && localRootDir.canWrite()
    }

    private fun resolveOrCreateSubdir(canonicalName: String, legacyName: String? = null): File {
        requireVaultFolderName(canonicalName)
        if (legacyName != null) requireVaultFolderName(legacyName)
        synchronized(LOCK) {
            if (!localRootDir.exists()) {
                localRootDir.mkdirs()
            }
            val existingChildren = localRootDir.listFiles().orEmpty().filter { it.isDirectory }
            val existingCanonical = existingChildren.firstOrNull {
                it.name.equals(canonicalName, ignoreCase = true)
            }
            val targetDir = existingCanonical ?: File(localRootDir, canonicalName).apply { mkdirs() }

            // One-way safe migration from legacy folder name if present, then remove empty legacy folder
            if (legacyName != null) {
                val legacyDir = existingChildren.firstOrNull {
                    it.name.equals(legacyName, ignoreCase = true) &&
                        !it.name.equals(canonicalName, ignoreCase = true)
                }
                if (legacyDir != null && legacyDir.exists()) {
                    legacyDir.listFiles().orEmpty().filter { it.isFile }.forEach { legacyFile ->
                        val dest = File(targetDir, legacyFile.name)
                        if (!dest.exists()) {
                            runCatching { legacyFile.copyTo(dest, overwrite = false) }
                        }
                        runCatching { legacyFile.delete() }
                    }
                    if (legacyDir.listFiles().isNullOrEmpty()) {
                        runCatching { legacyDir.delete() }
                    }
                }
            }
            return targetDir
        }
    }

    override fun ensureFolders() {
        resolveOrCreateSubdir(MarkdownItemCodec.FOLDER_CALENDAR, MarkdownItemCodec.LEGACY_FOLDER_CALENDAR)
        resolveOrCreateSubdir(MarkdownItemCodec.FOLDER_REMINDERS, MarkdownItemCodec.LEGACY_FOLDER_REMINDERS)
        resolveOrCreateSubdir(MarkdownItemCodec.FOLDER_UNSCHEDULED)
        resolveOrCreateSubdir(MarkdownItemCodec.FOLDER_SETTINGS, MarkdownItemCodec.LEGACY_FOLDER_SETTINGS)
    }

    private fun findExistingSubdir(folderName: String): File? {
        requireVaultFolderName(folderName)
        if (!localRootDir.exists() || !localRootDir.isDirectory) return null
        return localRootDir.listFiles()
            ?.firstOrNull { it.isDirectory && it.name.equals(folderName, ignoreCase = true) }
    }

    override fun listMarkdownFiles(folderName: String): List<VaultFileMeta> {
        requireVaultFolderName(folderName)
        val dir = findExistingSubdir(folderName) ?: return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".md", ignoreCase = true) }
            ?.map { file ->
                VaultFileMeta(
                    folderName = folderName,
                    fileName = file.name,
                    lastModifiedMs = file.lastModified(),
                    sizeBytes = file.length(),
                )
            }
            ?: emptyList()
    }

    override fun readText(folderName: String, fileName: String): String? {
        requireVaultFolderName(folderName)
        requireVaultFileName(fileName)
        val dir = findExistingSubdir(folderName) ?: return null
        val file = dir.listFiles()?.firstOrNull {
            it.isFile && it.name.equals(fileName, ignoreCase = true)
        } ?: return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    override fun writeText(folderName: String, fileName: String, content: String) {
        requireVaultFolderName(folderName)
        requireVaultFileName(fileName)
        val dir = resolveOrCreateSubdir(folderName)
        val existingMatch = dir.listFiles()?.firstOrNull {
            it.isFile && it.name.equals(fileName, ignoreCase = true)
        }
        val target = existingMatch ?: File(dir, fileName)
        val temp = File(dir, ".$fileName.tmp")
        temp.writeText(content, Charsets.UTF_8)
        if (!temp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            temp.delete()
        }
    }

    override fun deleteFile(folderName: String, fileName: String) {
        requireVaultFolderName(folderName)
        requireVaultFileName(fileName)
        val dir = findExistingSubdir(folderName) ?: return
        dir.listFiles()
            ?.filter { it.isFile && it.name.equals(fileName, ignoreCase = true) }
            ?.forEach { it.delete() }
    }

    companion object {
        private val LOCK = Any()
    }
}

class SafTreeVaultStorage(
    private val context: Context,
    override val safTreeUri: Uri,
    override val displayPath: String,
) : MarkdownVaultStorage {

    override val localRootDir: File? = null

    private fun rootDoc(): DocumentFile? =
        runCatching { DocumentFile.fromTreeUri(context, safTreeUri) }.getOrNull()

    override fun isAccessible(): Boolean {
        val hasPersistedGrant = context.contentResolver.persistedUriPermissions.any { perm ->
            perm.uri == safTreeUri && perm.isReadPermission && perm.isWritePermission
        }
        if (!hasPersistedGrant) return false
        val root = rootDoc() ?: return false
        return runCatching { root.exists() && root.isDirectory && root.canRead() }.getOrDefault(false)
    }

    private fun cacheKey(folderName: String): String = "${safTreeUri}::${folderName.lowercase()}"

    /**
     * Strictly checks for existing folders in Google Drive / cloud SAF providers before creating.
     * - Reuses cached folder Uri when still valid so cloud provider latency never causes duplicate creation.
     * - If multiple duplicate folders with [folderName] exist in Google Drive, merges any `.md` files
     *   into the canonical folder and deletes the redundant duplicate folders.
     * - Migrates legacy `Calendar` / `Reminders` / `Settings` folders into `*_Diemleaf` if found.
     */
    private fun getOrCreateSingleDir(folderName: String, legacyName: String? = null): DocumentFile? {
        requireVaultFolderName(folderName)
        if (legacyName != null) requireVaultFolderName(legacyName)
        synchronized(SAF_DIR_LOCK) {
            val root = rootDoc()?.takeIf { it.exists() && it.isDirectory } ?: return null
            val key = cacheKey(folderName)

            val children = runCatching { root.listFiles().toList() }.getOrDefault(emptyList())
            val matchingDirs = children.filter { doc ->
                doc.isDirectory && doc.exists() && doc.name.equals(folderName, ignoreCase = true)
            }

            val canonical: DocumentFile = when {
                matchingDirs.size == 1 -> matchingDirs.first()
                matchingDirs.size > 1 -> {
                    // Consolidate duplicate folders (e.g. Google Drive same-name folders) into one instance
                    val primary = matchingDirs.minByOrNull { it.lastModified().takeIf { ts -> ts > 0 } ?: Long.MAX_VALUE }
                        ?: matchingDirs.first()
                    val primaryNames = primary.listFiles().mapNotNull { it.name?.lowercase() }.toMutableSet()
                    matchingDirs.filter { it.uri != primary.uri }.forEach { dupDir ->
                        dupDir.listFiles().forEach { dupFile ->
                            val fName = dupFile.name
                            if (dupFile.isFile && !fName.isNullOrBlank()) {
                                if (fName.lowercase() !in primaryNames) {
                                    copySafFileText(dupFile, primary, fName)
                                    primaryNames.add(fName.lowercase())
                                }
                                runCatching { dupFile.delete() }
                            }
                        }
                        if (dupDir.listFiles().isEmpty()) {
                            runCatching { dupDir.delete() }
                        }
                    }
                    primary
                }
                else -> {
                    // Check cache in case provider listing lagged right after creation
                    val cachedUri = cachedDirUris[key]
                    val cachedDoc = cachedUri?.let { DocumentFile.fromTreeUri(context, it) }
                        ?.takeIf { it.exists() && it.isDirectory }
                    cachedDoc ?: root.createDirectory(folderName) ?: return null
                }
            }

            cachedDirUris[key] = canonical.uri

            // Migrate legacy folder (`Calendar`, `Reminders`, `Settings`) if present without duplicating
            if (legacyName != null) {
                val legacyDirs = children.filter { doc ->
                    doc.isDirectory &&
                        doc.exists() &&
                        doc.name.equals(legacyName, ignoreCase = true) &&
                        !doc.name.equals(folderName, ignoreCase = true)
                }
                if (legacyDirs.isNotEmpty()) {
                    val existingNames = canonical.listFiles().mapNotNull { it.name?.lowercase() }.toMutableSet()
                    legacyDirs.forEach { legacyDir ->
                        legacyDir.listFiles().forEach { legacyFile ->
                            val fName = legacyFile.name
                            if (legacyFile.isFile && !fName.isNullOrBlank()) {
                                if (fName.lowercase() !in existingNames) {
                                    copySafFileText(legacyFile, canonical, fName)
                                    existingNames.add(fName.lowercase())
                                }
                                runCatching { legacyFile.delete() }
                            }
                        }
                        if (legacyDir.listFiles().isEmpty()) {
                            runCatching { legacyDir.delete() }
                        }
                    }
                }
            }

            return canonical
        }
    }

    private fun findExistingSingleDir(folderName: String): DocumentFile? {
        requireVaultFolderName(folderName)
        synchronized(SAF_DIR_LOCK) {
            val root = rootDoc()?.takeIf { it.exists() && it.isDirectory } ?: return null
            val matches = runCatching { root.listFiles().toList() }
                .getOrDefault(emptyList())
                .filter { it.isDirectory && it.exists() && it.name.equals(folderName, ignoreCase = true) }
            if (matches.size > 1) {
                return getOrCreateSingleDir(folderName)
            }
            val found = matches.firstOrNull()
            if (found != null) {
                cachedDirUris[cacheKey(folderName)] = found.uri
            }
            return found
        }
    }

    private fun copySafFileText(sourceFile: DocumentFile, destDir: DocumentFile, fileName: String) {
        runCatching {
            val text = context.contentResolver.openInputStream(sourceFile.uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            } ?: return
            val created = destDir.createFile("text/markdown", fileName) ?: return
            context.contentResolver.openOutputStream(created.uri, "wt")?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        }
    }

    override fun ensureFolders() {
        getOrCreateSingleDir(MarkdownItemCodec.FOLDER_CALENDAR, MarkdownItemCodec.LEGACY_FOLDER_CALENDAR)
        getOrCreateSingleDir(MarkdownItemCodec.FOLDER_REMINDERS, MarkdownItemCodec.LEGACY_FOLDER_REMINDERS)
        getOrCreateSingleDir(MarkdownItemCodec.FOLDER_UNSCHEDULED)
        getOrCreateSingleDir(MarkdownItemCodec.FOLDER_SETTINGS, MarkdownItemCodec.LEGACY_FOLDER_SETTINGS)
    }

    override fun listMarkdownFiles(folderName: String): List<VaultFileMeta> {
        requireVaultFolderName(folderName)
        val dir = findExistingSingleDir(folderName) ?: return emptyList()
        return runCatching { dir.listFiles().toList() }
            .getOrDefault(emptyList())
            .filter { it.isFile && (it.name?.endsWith(".md", ignoreCase = true) == true) }
            .mapNotNull { doc ->
                val name = doc.name ?: return@mapNotNull null
                VaultFileMeta(
                    folderName = folderName,
                    fileName = name,
                    lastModifiedMs = doc.lastModified(),
                    sizeBytes = doc.length(),
                )
            }
    }

    override fun readText(folderName: String, fileName: String): String? {
        requireVaultFolderName(folderName)
        requireVaultFileName(fileName)
        val dir = findExistingSingleDir(folderName) ?: return null
        val file = dir.listFiles().firstOrNull {
            it.isFile && it.name.equals(fileName, ignoreCase = true)
        } ?: return null
        return runCatching {
            context.contentResolver.openInputStream(file.uri)?.use { stream ->
                stream.readBytes().toString(Charsets.UTF_8)
            }
        }.getOrNull()
    }

    override fun writeText(folderName: String, fileName: String, content: String) {
        requireVaultFolderName(folderName)
        requireVaultFileName(fileName)
        synchronized(SAF_DIR_LOCK) {
            val dir = getOrCreateSingleDir(folderName) ?: return
            val matchingFiles = dir.listFiles().filter {
                it.isFile && it.name.equals(fileName, ignoreCase = true)
            }
            val target = matchingFiles.firstOrNull() ?: dir.createFile("text/markdown", fileName) ?: return
            // Remove any extra duplicate same-named cloud files
            if (matchingFiles.size > 1) {
                matchingFiles.drop(1).forEach { dup -> runCatching { dup.delete() } }
            }
            context.contentResolver.openOutputStream(target.uri, "wt")?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        }
    }

    override fun deleteFile(folderName: String, fileName: String) {
        requireVaultFolderName(folderName)
        requireVaultFileName(fileName)
        synchronized(SAF_DIR_LOCK) {
            val dir = findExistingSingleDir(folderName) ?: return
            dir.listFiles()
                .filter { it.isFile && it.name.equals(fileName, ignoreCase = true) }
                .forEach { doc -> runCatching { doc.delete() } }
        }
    }

    companion object {
        private val SAF_DIR_LOCK = Any()
        private val cachedDirUris = ConcurrentHashMap<String, Uri>()
    }
}
