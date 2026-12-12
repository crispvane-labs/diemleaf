package com.crispvanelabs.diemleaf.core.interop.markdown

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File

data class VaultFileMeta(
    val folderName: String,
    val fileName: String,
    val lastModifiedMs: Long,
    val sizeBytes: Long,
)

/**
 * Storage abstraction unifying local filesystem folders and Android SAF DocumentFile trees
 * (Google Drive, OneDrive, Dropbox, iCloud Drive sync providers, or user-chosen local folders).
 *
 * Strictly enforces:
 * - Only `Calendar/`, `Reminders/`, and `Settings/` folders (NEVER `Integrated/`)
 * - Strictly ONE `.md` file per Calendar event or Reminder across the entire vault
 */
interface MarkdownVaultStorage {
    val displayPath: String
    val localRootDir: File?
    val safTreeUri: Uri?

    fun ensureFolders()
    fun listMarkdownFiles(folderName: String): List<VaultFileMeta>
    fun readText(folderName: String, fileName: String): String?
    fun writeText(folderName: String, fileName: String, content: String)
    fun deleteFile(folderName: String, fileName: String)

    /**
     * Enforces single-file-per-item invariant: removes any older file matching [itemShortId]
     * in either `Calendar/` or `Reminders/` except `(keepFolder, keepFileName)`.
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
}

class LocalFileVaultStorage(
    override val localRootDir: File,
) : MarkdownVaultStorage {

    override val displayPath: String = localRootDir.absolutePath
    override val safTreeUri: Uri? = null

    override fun ensureFolders() {
        File(localRootDir, MarkdownItemCodec.FOLDER_CALENDAR).mkdirs()
        File(localRootDir, MarkdownItemCodec.FOLDER_REMINDERS).mkdirs()
        File(localRootDir, MarkdownItemCodec.FOLDER_SETTINGS).mkdirs()
    }

    override fun listMarkdownFiles(folderName: String): List<VaultFileMeta> {
        val dir = File(localRootDir, folderName)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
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
        val file = File(File(localRootDir, folderName), fileName)
        if (!file.exists() || !file.isFile) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    override fun writeText(folderName: String, fileName: String, content: String) {
        val dir = File(localRootDir, folderName).apply { mkdirs() }
        val target = File(dir, fileName)
        val temp = File(dir, ".$fileName.tmp")
        temp.writeText(content, Charsets.UTF_8)
        if (!temp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            temp.delete()
        }
    }

    override fun deleteFile(folderName: String, fileName: String) {
        File(File(localRootDir, folderName), fileName).delete()
    }
}

class SafTreeVaultStorage(
    private val context: Context,
    override val safTreeUri: Uri,
    override val displayPath: String,
) : MarkdownVaultStorage {

    override val localRootDir: File? = null

    private fun rootDoc(): DocumentFile? = DocumentFile.fromTreeUri(context, safTreeUri)

    private fun getOrCreateDir(folderName: String): DocumentFile? {
        val root = rootDoc() ?: return null
        return root.findFile(folderName)?.takeIf { it.isDirectory }
            ?: root.createDirectory(folderName)
    }

    override fun ensureFolders() {
        getOrCreateDir(MarkdownItemCodec.FOLDER_CALENDAR)
        getOrCreateDir(MarkdownItemCodec.FOLDER_REMINDERS)
        getOrCreateDir(MarkdownItemCodec.FOLDER_SETTINGS)
    }

    override fun listMarkdownFiles(folderName: String): List<VaultFileMeta> {
        val dir = rootDoc()?.findFile(folderName)?.takeIf { it.isDirectory } ?: return emptyList()
        return dir.listFiles()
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
        val dir = rootDoc()?.findFile(folderName)?.takeIf { it.isDirectory } ?: return null
        val file = dir.findFile(fileName) ?: return null
        return runCatching {
            context.contentResolver.openInputStream(file.uri)?.use { stream ->
                stream.readBytes().toString(Charsets.UTF_8)
            }
        }.getOrNull()
    }

    override fun writeText(folderName: String, fileName: String, content: String) {
        val dir = getOrCreateDir(folderName) ?: return
        val existing = dir.findFile(fileName)
        val target = existing ?: dir.createFile("text/markdown", fileName) ?: return
        context.contentResolver.openOutputStream(target.uri, "wt")?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            out.flush()
        }
    }

    override fun deleteFile(folderName: String, fileName: String) {
        val dir = rootDoc()?.findFile(folderName)?.takeIf { it.isDirectory } ?: return
        dir.findFile(fileName)?.delete()
    }
}
