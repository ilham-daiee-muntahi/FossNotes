package com.fossnotes.core.sync

import android.content.Context
import android.net.Uri
import com.fossnotes.core.database.EditorPreferences
import com.fossnotes.core.database.NoteRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class LocalBackupResult(
    val success: Boolean,
    val noteCount: Int,
    val sizeBytes: Long,
    val filePath: String = "",
    val mirroredToCustomFolder: Boolean = false,
    val errorMessage: String? = null,
)

data class AutoBackupStatusInfo(
    val exists: Boolean,
    val filePath: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
)

/**
 * Manages both manual and periodic automatic local backups.
 * Automatic backups always write atomically to a single rolling file (`fossnotes_auto_backup.zip`)
 * and overwrite the previous backup in place to save device storage.
 */
@Singleton
class LocalBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: NoteRepository,
    private val preferences: EditorPreferences,
    private val archiveBuilder: NoteArchiveBuilder,
) {
    companion object {
        const val AUTO_BACKUP_FILE_NAME = "fossnotes_auto_backup.zip"
        private const val AUTO_BACKUP_TMP_NAME = "fossnotes_auto_backup.zip.tmp"
        private const val MAX_RESTORE_ENTRIES = 2_000
        private const val MAX_SINGLE_ENTRY_BYTES = 100L * 1024L * 1024L
        private const val MAX_TOTAL_RESTORE_BYTES = 250L * 1024L * 1024L
    }

    private val backupMutex = Mutex()

    fun getAutoBackupDirectory(): File {
        // Store rolling automatic backups inside app-private internal storage (never world-visible external storage)
        val dir = File(context.filesDir, "backups")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getAutoBackupFile(): File = File(getAutoBackupDirectory(), AUTO_BACKUP_FILE_NAME)

    fun getAutoBackupStatusInfo(): AutoBackupStatusInfo {
        val file = getAutoBackupFile()
        return if (file.exists() && file.isFile) {
            AutoBackupStatusInfo(
                exists = true,
                filePath = file.absolutePath,
                sizeBytes = file.length(),
                lastModifiedMs = file.lastModified(),
            )
        } else {
            AutoBackupStatusInfo(
                exists = false,
                filePath = file.absolutePath,
                sizeBytes = 0L,
                lastModifiedMs = 0L,
            )
        }
    }

    /**
     * Runs the rolling automatic local backup:
     * 1. Exports all active unlocked notes as `.fossnote` entries into a temp zip.
     * 2. Atomically overwrites `fossnotes_auto_backup.zip` (deleting any older backups in the folder so only 1 file exists).
     * 3. If a custom SAF backup folder is configured, also overwrites `fossnotes_auto_backup.zip` in place there.
     */
    suspend fun performAutoLocalBackup(): LocalBackupResult = backupMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val backupDir = getAutoBackupDirectory()
                val tmpFile = File(backupDir, AUTO_BACKUP_TMP_NAME)
                val finalFile = File(backupDir, AUTO_BACKUP_FILE_NAME)

                val noteCount = FileOutputStream(tmpFile).use { fos ->
                    writeAllActiveNotesZip(fos, includeLocked = false)
                }

                // Atomically overwrite previous backup so only 1 rolling backup ever exists
                if (finalFile.exists() && !finalFile.delete()) {
                    FileInputStream(tmpFile).use { input ->
                        FileOutputStream(finalFile, false).use { output ->
                            input.copyTo(output)
                        }
                    }
                    tmpFile.delete()
                } else if (!tmpFile.renameTo(finalFile)) {
                    FileInputStream(tmpFile).use { input ->
                        FileOutputStream(finalFile, false).use { output ->
                            input.copyTo(output)
                        }
                    }
                    tmpFile.delete()
                }

                // Clean up any leftover temp or older backup archives to guarantee minimal disk usage
                backupDir.listFiles()?.forEach { child ->
                    if (child.isFile && child.name != AUTO_BACKUP_FILE_NAME) {
                        runCatching { child.delete() }
                    }
                }

                val sizeBytes = finalFile.length()

                // Optional mirror to user-selected SAF folder (overwrites existing file in place)
                val settings = preferences.settingsFlow.first()
                var mirrored = false
                if (settings.autoLocalBackupTreeUri.isNotBlank()) {
                    val treeUri = Uri.parse(settings.autoLocalBackupTreeUri)
                    runCatching {
                        SafTreeHelper.writeOrOverwriteFile(
                            resolver = context.contentResolver,
                            treeUri = treeUri,
                            fileName = AUTO_BACKUP_FILE_NAME,
                            mimeType = "application/zip",
                        ) { out ->
                            FileInputStream(finalFile).use { it.copyTo(out) }
                        }
                        mirrored = true
                    }
                }

                preferences.recordAutoBackupResult(
                    noteCount = noteCount,
                    sizeBytes = sizeBytes,
                    ts = System.currentTimeMillis(),
                )
                LocalBackupResult(
                    success = true,
                    noteCount = noteCount,
                    sizeBytes = sizeBytes,
                    filePath = finalFile.absolutePath,
                    mirroredToCustomFolder = mirrored,
                )
            }.getOrElse { err ->
                LocalBackupResult(
                    success = false,
                    noteCount = 0,
                    sizeBytes = 0L,
                    errorMessage = err.message ?: "Automatic local backup failed",
                )
            }
        }
    }

    suspend fun exportBackupToUri(uri: Uri, includeLocked: Boolean = false): LocalBackupResult = backupMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                var writtenBytes = 0L
                val count = context.contentResolver.openOutputStream(uri, "wt")
                    ?.use { os ->
                        val counting = CountingOutputStream(os)
                        val c = writeAllActiveNotesZip(counting, includeLocked = includeLocked)
                        writtenBytes = counting.count
                        c
                    }
                    ?: throw IllegalStateException("Could not open backup destination")
                preferences.recordBackupTimestamp()
                LocalBackupResult(
                    success = true,
                    noteCount = count,
                    sizeBytes = writtenBytes,
                    filePath = uri.toString(),
                )
            }.getOrElse { err ->
                LocalBackupResult(
                    success = false,
                    noteCount = 0,
                    sizeBytes = 0L,
                    errorMessage = err.message ?: "Local backup failed",
                )
            }
        }
    }

    suspend fun writeAllActiveNotesZip(output: OutputStream, includeLocked: Boolean = false): Int {
        val noteIds = repository.getAllActiveNoteIds()
        var exported = 0
        ZipOutputStream(output).use { zos ->
            for (id in noteIds) {
                val pair = archiveBuilder.exportNoteToBytes(id) ?: continue
                if (!includeLocked && pair.first.meta.isLocked) continue
                val safeId = pair.first.meta.id
                if (!com.fossnotes.engine.pdf.FossNotesArchiveCodec.isSafeId(safeId)) continue
                zos.putNextEntry(ZipEntry("$safeId.fossnote"))
                zos.write(pair.second)
                zos.closeEntry()
                exported++
            }
        }
        return exported
    }

    suspend fun restoreBackupFromUri(uri: Uri, preserveIds: Boolean = true): Int = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { input ->
            restoreBackupFromStream(input, preserveIds)
        } ?: -1
    }

    suspend fun restoreLatestAutoBackup(): Int = withContext(Dispatchers.IO) {
        val localFile = getAutoBackupFile()
        if (localFile.exists() && localFile.length() > 0L) {
            return@withContext FileInputStream(localFile).use { restoreBackupFromStream(it, preserveIds = true) }
        }
        val settings = preferences.settingsFlow.first()
        if (settings.autoLocalBackupTreeUri.isNotBlank()) {
            val treeUri = Uri.parse(settings.autoLocalBackupTreeUri)
            val entry = SafTreeHelper.listFiles(context.contentResolver, treeUri)
                .firstOrNull { it.name == AUTO_BACKUP_FILE_NAME }
            if (entry != null) {
                val bytes = SafTreeHelper.readFileBytes(context.contentResolver, entry.uri)
                if (bytes != null) {
                    return@withContext bytes.inputStream().use { restoreBackupFromStream(it, preserveIds = true) }
                }
            }
        }
        -1
    }

    suspend fun restoreBackupFromStream(input: InputStream, preserveIds: Boolean = true): Int {
        var restored = 0
        var entryCount = 0
        var totalBytes = 0L
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount++
                require(entryCount <= MAX_RESTORE_ENTRIES) {
                    "Backup archive exceeds maximum entry count ($MAX_RESTORE_ENTRIES)"
                }
                val name = entry.name
                val isSafeOuterName = name.isNotBlank() &&
                    !name.startsWith("/") &&
                    !name.contains("..") &&
                    !name.contains("\\") &&
                    !name.contains('\u0000')
                if (!entry.isDirectory && isSafeOuterName && name.endsWith(".fossnote")) {
                    val remaining = (MAX_TOTAL_RESTORE_BYTES - totalBytes).coerceAtLeast(0L)
                    val limit = minOf(MAX_SINGLE_ENTRY_BYTES, remaining)
                    val bytes = readBoundedBytes(zis, limit)
                    totalBytes += bytes.size
                    archiveBuilder.importNoteFromBytes(bytes, preserveIds = preserveIds)
                    restored++
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return restored
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Long): ByteArray {
        val baos = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16_384)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            require(total <= maxBytes) { "Backup entry exceeds size safety limit" }
            baos.write(buf, 0, n)
        }
        return baos.toByteArray()
    }

    private class CountingOutputStream(private val delegate: OutputStream) : OutputStream() {
        var count: Long = 0L
            private set

        override fun write(b: Int) {
            delegate.write(b)
            count++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            delegate.write(b, off, len)
            count += len
        }

        override fun flush() = delegate.flush()
        override fun close() = delegate.close()
    }
}
