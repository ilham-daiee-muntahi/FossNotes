package com.fossnotes.core.sync

import android.content.Context
import android.net.Uri
import com.fossnotes.core.database.EditorPreferences
import com.fossnotes.core.database.NoteRepository
import com.fossnotes.engine.pdf.FossNotesArchiveCodec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class LocalBackupResult(
    val success: Boolean,
    val noteCount: Int,
    val sizeBytes: Long,
    val pdfCount: Int = 0,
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

data class ExistingBackupInfo(
    val fileName: String,
    val uri: Uri,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val noteCount: Int? = null,
    val pdfCount: Int? = null,
)

@Serializable
private data class BackupArchiveManifest(
    val formatVersion: Int = 2,
    val createdAtMs: Long = 0L,
    val noteCount: Int = 0,
    val pdfCount: Int = 0,
)

/**
 * Manages manual and periodic automatic local backups.
 * Streams notes (including locked notes, preserving their lock flag), embedded images,
 * and deduplicated PDFs (`pdfs/<sha256>.pdf`) straight to/from disk with zero RAM buffering
 * and atomic rolling overwrite protection.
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
        private const val BACKUP_MANIFEST_NAME = "backup_manifest.json"
        private const val MAX_RESTORE_ENTRIES = 5_000
        private const val STREAM_BUFFER_BYTES = 64 * 1024
        private val backupJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }

    private val backupMutex = Mutex()

    fun getAutoBackupDirectory(): File {
        // Store rolling automatic backups inside app-private internal storage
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
     * Checks if [treeUri] already contains a non-empty `fossnotes_auto_backup.zip` and reads
     * lightweight manifest metadata (if present) without loading the archive into RAM.
     */
    suspend fun inspectBackupInFolder(treeUri: Uri): ExistingBackupInfo? = withContext(Dispatchers.IO) {
        val entry = runCatching {
            SafTreeHelper.listFiles(context.contentResolver, treeUri)
                .firstOrNull { it.name == AUTO_BACKUP_FILE_NAME && it.sizeBytes > 0L }
        }.getOrNull() ?: return@withContext null

        var manifest: BackupArchiveManifest? = null
        runCatching {
            context.contentResolver.openInputStream(entry.uri)?.use { input ->
                ZipInputStream(input).use { zis ->
                    var z = zis.nextEntry
                    while (z != null) {
                        if (!z.isDirectory && z.name == BACKUP_MANIFEST_NAME) {
                            val bytes = readBoundedSmallEntry(zis, 64 * 1024L)
                            manifest = backupJson.decodeFromString<BackupArchiveManifest>(bytes.decodeToString())
                            break
                        }
                        zis.closeEntry()
                        z = zis.nextEntry
                    }
                }
            }
        }
        ExistingBackupInfo(
            fileName = entry.name,
            uri = entry.uri,
            sizeBytes = entry.sizeBytes,
            lastModifiedMs = entry.lastModifiedMs,
            noteCount = manifest?.noteCount,
            pdfCount = manifest?.pdfCount,
        )
    }

    /**
     * Runs the rolling automatic local backup:
     * 1. Streams all active notes (including locked notes) + images + deduplicated PDFs into a temp zip.
     * 2. Refuses to overwrite an existing non-empty backup with 0 notes.
     * 3. Atomically replaces `fossnotes_auto_backup.zip` and optionally mirrors to the chosen SAF folder.
     */
    suspend fun performAutoLocalBackup(): LocalBackupResult = backupMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val backupDir = getAutoBackupDirectory()
                val tmpFile = File(backupDir, AUTO_BACKUP_TMP_NAME)
                val finalFile = File(backupDir, AUTO_BACKUP_FILE_NAME)
                val settings = preferences.settingsFlow.first()

                val (noteCount, pdfCount) = FileOutputStream(tmpFile).use { fos ->
                    writeAllActiveNotesZipDetailed(fos, includeLocked = true)
                }

                // Never overwrite an existing non-empty backup with an empty 0-note snapshot
                val hasExistingLocal = finalFile.exists() && finalFile.length() > 0L
                val hasExistingSaf = settings.autoLocalBackupTreeUri.isNotBlank() && runCatching {
                    val treeUri = Uri.parse(settings.autoLocalBackupTreeUri)
                    SafTreeHelper.listFiles(context.contentResolver, treeUri)
                        .any { it.name == AUTO_BACKUP_FILE_NAME && it.sizeBytes > 0L }
                }.getOrDefault(false)

                if (noteCount == 0 && (hasExistingLocal || hasExistingSaf)) {
                    runCatching { tmpFile.delete() }
                    return@runCatching LocalBackupResult(
                        success = false,
                        noteCount = 0,
                        sizeBytes = finalFile.length(),
                        errorMessage = "Skipped overwriting existing backup with 0 notes",
                    )
                }

                moveFileAtomically(tmpFile, finalFile)

                // Clean up any leftover temp or older backup archives
                backupDir.listFiles()?.forEach { child ->
                    if (child.isFile && child.name != AUTO_BACKUP_FILE_NAME) {
                        runCatching { child.delete() }
                    }
                }

                val sizeBytes = finalFile.length()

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
                            streamFileToOutput(finalFile, out)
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
                    pdfCount = pdfCount,
                    sizeBytes = sizeBytes,
                    filePath = finalFile.absolutePath,
                    mirroredToCustomFolder = mirrored,
                )
            }.getOrElse { err ->
                runCatching { File(getAutoBackupDirectory(), AUTO_BACKUP_TMP_NAME).delete() }
                LocalBackupResult(
                    success = false,
                    noteCount = 0,
                    sizeBytes = 0L,
                    errorMessage = err.message ?: "Automatic local backup failed",
                )
            }
        }
    }

    suspend fun exportBackupToUri(uri: Uri, includeLocked: Boolean = true): LocalBackupResult = backupMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                var writtenBytes = 0L
                val (count, pdfCount) = context.contentResolver.openOutputStream(uri, "wt")
                    ?.use { os ->
                        val counting = CountingOutputStream(os)
                        val res = writeAllActiveNotesZipDetailed(counting, includeLocked = includeLocked)
                        writtenBytes = counting.count
                        res
                    }
                    ?: throw IllegalStateException("Could not open backup destination")
                preferences.recordBackupTimestamp()
                LocalBackupResult(
                    success = true,
                    noteCount = count,
                    pdfCount = pdfCount,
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

    suspend fun writeAllActiveNotesZip(output: OutputStream, includeLocked: Boolean = true): Int =
        writeAllActiveNotesZipDetailed(output, includeLocked).first

    private suspend fun writeAllActiveNotesZipDetailed(
        output: OutputStream,
        includeLocked: Boolean,
    ): Pair<Int, Int> {
        val noteMetas = repository.getAllActiveNoteMetas()
        val collectedPdfs = LinkedHashMap<String, File>()
        var exportedNotes = 0

        ZipOutputStream(output).use { zos ->
            for (meta in noteMetas) {
                if (!includeLocked && meta.isLocked) continue
                if (!FossNotesArchiveCodec.isSafeId(meta.id)) continue
                zos.putNextEntry(ZipEntry("${meta.id}.fossnote"))
                val written = archiveBuilder.writeNoteArchiveStreaming(
                    noteId = meta.id,
                    output = zos,
                    externalPdfCollector = collectedPdfs,
                    closeOutput = false,
                )
                zos.closeEntry()
                if (written != null) exportedNotes++
            }

            // Stream each unique referenced PDF once at the outer backup ZIP level
            var writtenPdfs = 0
            for ((shaName, pdfFile) in collectedPdfs) {
                if (!FossNotesArchiveCodec.isSafePdfFileName(shaName)) continue
                if (!pdfFile.exists() || !pdfFile.isFile) continue
                zos.putNextEntry(ZipEntry("${FossNotesArchiveCodec.PDF_REF_PREFIX}$shaName"))
                streamFileToOutput(pdfFile, zos)
                zos.closeEntry()
                writtenPdfs++
            }

            val manifest = BackupArchiveManifest(
                formatVersion = 2,
                createdAtMs = System.currentTimeMillis(),
                noteCount = exportedNotes,
                pdfCount = writtenPdfs,
            )
            zos.putNextEntry(ZipEntry(BACKUP_MANIFEST_NAME))
            zos.write(backupJson.encodeToString(manifest).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            return exportedNotes to writtenPdfs
        }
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
                return@withContext restoreBackupFromUri(entry.uri, preserveIds = true)
            }
        }
        -1
    }

    /**
     * Two-pass streaming restore:
     * Pass 1 streams `pdfs/<sha256>.pdf` directly to `files/pdfs/` and stages `.fossnote` files
     * in a temporary directory on disk (no RAM buffering, handles huge PDF libraries cleanly).
     * Pass 2 imports each staged `.fossnote` archive with full PDF and image rebinding.
     */
    suspend fun restoreBackupFromStream(input: InputStream, preserveIds: Boolean = true): Int {
        val pdfsDir = archiveBuilder.getPdfsDirectory()
        val stageDir = File(context.cacheDir, "restore_stage_${UUID.randomUUID()}").apply { mkdirs() }
        val restoredPdfPaths = LinkedHashMap<String, String>()
        val stagedNotes = ArrayList<File>()
        var entryCount = 0

        try {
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
                    if (!entry.isDirectory && isSafeOuterName) {
                        when {
                            name.startsWith(FossNotesArchiveCodec.PDF_REF_PREFIX) -> {
                                val pdfName = name.removePrefix(FossNotesArchiveCodec.PDF_REF_PREFIX)
                                if (FossNotesArchiveCodec.isSafePdfFileName(pdfName)) {
                                    val target = File(pdfsDir, pdfName)
                                    if (isInsideDir(target, pdfsDir)) {
                                        if (!target.exists() || target.length() == 0L) {
                                            streamInputToFileAtomically(zis, target)
                                        }
                                        if (target.exists() && target.length() > 0L) {
                                            restoredPdfPaths[pdfName] = target.absolutePath
                                        }
                                    }
                                }
                            }
                            name.endsWith(".fossnote") -> {
                                val baseName = name.substringAfterLast('/')
                                val safeStage = File(stageDir, "${stagedNotes.size}_$baseName")
                                if (isInsideDir(safeStage, stageDir)) {
                                    streamInputToFileAtomically(zis, safeStage)
                                    if (safeStage.exists() && safeStage.length() > 0L) {
                                        stagedNotes.add(safeStage)
                                    }
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            var restored = 0
            for (noteFile in stagedNotes) {
                FileInputStream(noteFile).use { fis ->
                    archiveBuilder.importNoteFromStream(
                        input = fis,
                        preserveIds = preserveIds,
                        sharedPdfPaths = restoredPdfPaths,
                    )
                }
                restored++
            }
            return restored
        } finally {
            runCatching { stageDir.deleteRecursively() }
        }
    }

    private fun isInsideDir(file: File, dir: File): Boolean = runCatching {
        val canonicalFile = file.canonicalFile.toPath()
        val canonicalDir = dir.canonicalFile.toPath()
        canonicalFile.startsWith(canonicalDir) && canonicalFile != canonicalDir
    }.getOrDefault(false)

    private fun streamFileToOutput(file: File, output: OutputStream) {
        val buf = ByteArray(STREAM_BUFFER_BYTES)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                output.write(buf, 0, read)
            }
        }
    }

    private fun streamInputToFileAtomically(input: InputStream, target: File) {
        val parent = target.parentFile ?: return
        val tmp = File(parent, ".${target.name}.${System.nanoTime()}.tmp")
        try {
            val buf = ByteArray(STREAM_BUFFER_BYTES)
            FileOutputStream(tmp).use { fos ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    fos.write(buf, 0, read)
                }
            }
            moveFileAtomically(tmp, target)
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }
    }

    private fun moveFileAtomically(tmp: File, target: File) {
        val moved = runCatching {
            Files.move(
                tmp.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
            true
        }.getOrElse {
            runCatching {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                true
            }.getOrDefault(false)
        }
        if (!moved) {
            FileInputStream(tmp).use { src ->
                FileOutputStream(target, false).use { dst ->
                    src.copyTo(dst, STREAM_BUFFER_BYTES)
                }
            }
            tmp.delete()
        }
    }

    private fun readBoundedSmallEntry(input: InputStream, maxBytes: Long): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            require(total <= maxBytes) { "Backup manifest exceeds size limit" }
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
