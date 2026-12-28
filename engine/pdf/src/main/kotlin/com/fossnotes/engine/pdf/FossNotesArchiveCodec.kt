package com.fossnotes.engine.pdf

import com.fossnotes.core.model.NoteContent
import com.fossnotes.core.model.NoteMeta
import com.fossnotes.core.model.OutlineEntry
import com.fossnotes.core.model.PageLayer
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.engine.ink.InkStrokeProtoCodec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class FossNotesManifest(
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val appName: String = "FossNotes",
    val exportedAtMs: Long = 0L,
    val pageCount: Int = 0,
    val strokeCount: Int = 0,
    val pdfCount: Int = 0,
) {
    companion object {
        const val CURRENT_FORMAT_VERSION = 2
    }
}

data class FossNotesArchivePayload(
    val meta: NoteMeta,
    val content: NoteContent,
    val pages: List<PageModel>,
    val layers: List<PageLayer>,
    val strokesByPage: Map<String, List<RawStrokeData>>,
    val richElementsByPage: Map<String, PageRichElements> = emptyMap(),
    val outlines: List<OutlineEntry> = emptyList(),
    val mediaFiles: Map<String, ByteArray> = emptyMap(),
    val pdfFiles: Map<String, ByteArray> = emptyMap(),
)

data class ExtractedFossNotesArchive(
    val payload: FossNotesArchivePayload,
    val extractedMediaFiles: Map<String, File>,
    val extractedPdfFiles: Map<String, File>,
)

/**
 * Pure Kotlin/JVM ZIP archive codec for FossNotes's native `.fossnote` format.
 * Supports streaming reads/writes for embedded media and deduplicated PDFs (`pdfs/<sha256>.pdf`)
 * while remaining fully backward-compatible with v1 archives.
 */
object FossNotesArchiveCodec {
    const val PDF_REF_PREFIX = "pdfs/"
    private const val MAX_METADATA_BYTES = 100L * 1024L * 1024L
    private const val MAX_ENTRY_COUNT = 20_000
    private const val STREAM_BUFFER_BYTES = 64 * 1024
    private val SAFE_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,64}$")
    private val SAFE_MEDIA_NAME_REGEX = Regex("^[A-Za-z0-9._-]{1,128}$")
    private val SAFE_PDF_SHA_FILE_REGEX = Regex("^[a-f0-9]{64}\\.pdf$")

    fun isSafeId(id: String): Boolean = SAFE_ID_REGEX.matches(id)

    fun isSafeMediaFileName(name: String): Boolean =
        name.isNotBlank() && name != "." && name != ".." && !name.contains("..") && SAFE_MEDIA_NAME_REGEX.matches(name)

    fun isSafePdfFileName(name: String): Boolean = SAFE_PDF_SHA_FILE_REGEX.matches(name)

    fun isSafePdfRef(ref: String): Boolean =
        ref.startsWith(PDF_REF_PREFIX) && isSafePdfFileName(ref.removePrefix(PDF_REF_PREFIX))

    private fun isSafeEntryPath(name: String): Boolean {
        if (name.isBlank() || name.startsWith("/") || name.contains("\\") || name.contains('\u0000') || name.contains("..")) {
            return false
        }
        return name.split('/').none { it == "." || it == ".." }
    }

    private fun isInsideDir(file: File, dir: File): Boolean = runCatching {
        val canonicalFile = file.canonicalFile.toPath()
        val canonicalDir = dir.canonicalFile.toPath()
        canonicalFile.startsWith(canonicalDir) && canonicalFile != canonicalDir
    }.getOrDefault(false)

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    fun writeArchive(payload: FossNotesArchivePayload, output: OutputStream) {
        writeArchiveStreaming(
            payload = payload,
            output = output,
            mediaFileSources = emptyMap(),
            pdfFileSources = emptyMap(),
            closeOutput = true,
        )
    }

    fun writeArchiveStreaming(
        payload: FossNotesArchivePayload,
        output: OutputStream,
        mediaFileSources: Map<String, File> = emptyMap(),
        pdfFileSources: Map<String, File> = emptyMap(),
        closeOutput: Boolean = true,
    ) {
        val strokeCount = payload.strokesByPage.values.sumOf { it.size }
        val totalPdfs = (payload.pdfFiles.keys + pdfFileSources.keys).size
        val manifest = FossNotesManifest(
            formatVersion = FossNotesManifest.CURRENT_FORMAT_VERSION,
            exportedAtMs = System.currentTimeMillis(),
            pageCount = payload.pages.size,
            strokeCount = strokeCount,
            pdfCount = totalPdfs,
        )
        val targetOut = if (closeOutput) output else NonClosingOutputStream(output)
        ZipOutputStream(targetOut).use { zos ->
            writeUtf8Entry(zos, "manifest.json", json.encodeToString(manifest))
            writeUtf8Entry(zos, "meta.json", json.encodeToString(payload.meta))
            writeUtf8Entry(zos, "content.json", json.encodeToString(payload.content))
            writeUtf8Entry(zos, "pages.json", json.encodeToString(payload.pages))
            writeUtf8Entry(zos, "layers.json", json.encodeToString(payload.layers))
            writeUtf8Entry(zos, "elements.json", json.encodeToString(payload.richElementsByPage))
            writeUtf8Entry(zos, "outlines.json", json.encodeToString(payload.outlines))

            for ((pageId, strokes) in payload.strokesByPage) {
                if (!isSafeId(pageId)) continue
                for (stroke in strokes) {
                    if (!isSafeId(stroke.id)) continue
                    val bytes = InkStrokeProtoCodec.encode(stroke)
                    zos.putNextEntry(ZipEntry("strokes/$pageId/${stroke.id}.pb"))
                    zos.write(bytes)
                    zos.closeEntry()
                }
            }

            val writtenMedia = HashSet<String>()
            for ((mediaName, bytes) in payload.mediaFiles) {
                val safeName = mediaName.substringAfterLast('/').substringAfterLast('\\')
                if (!isSafeMediaFileName(safeName) || !writtenMedia.add(safeName)) continue
                zos.putNextEntry(ZipEntry("media/$safeName"))
                zos.write(bytes)
                zos.closeEntry()
            }
            for ((mediaName, file) in mediaFileSources) {
                val safeName = mediaName.substringAfterLast('/').substringAfterLast('\\')
                if (!isSafeMediaFileName(safeName) || !writtenMedia.add(safeName)) continue
                if (!file.exists() || !file.isFile) continue
                zos.putNextEntry(ZipEntry("media/$safeName"))
                streamFile(file, zos)
                zos.closeEntry()
            }

            val writtenPdfs = HashSet<String>()
            for ((pdfName, bytes) in payload.pdfFiles) {
                val safeName = pdfName.substringAfterLast('/').substringAfterLast('\\')
                if (!isSafePdfFileName(safeName) || !writtenPdfs.add(safeName)) continue
                zos.putNextEntry(ZipEntry("$PDF_REF_PREFIX$safeName"))
                zos.write(bytes)
                zos.closeEntry()
            }
            for ((pdfName, file) in pdfFileSources) {
                val safeName = pdfName.substringAfterLast('/').substringAfterLast('\\')
                if (!isSafePdfFileName(safeName) || !writtenPdfs.add(safeName)) continue
                if (!file.exists() || !file.isFile) continue
                zos.putNextEntry(ZipEntry("$PDF_REF_PREFIX$safeName"))
                streamFile(file, zos)
                zos.closeEntry()
            }
        }
    }

    fun readArchive(input: InputStream): FossNotesArchivePayload =
        readArchiveStreaming(
            input = input,
            mediaTargetDir = null,
            pdfTargetDir = null,
        ).payload

    fun readArchiveStreaming(
        input: InputStream,
        mediaTargetDir: File?,
        pdfTargetDir: File?,
    ): ExtractedFossNotesArchive {
        val entries = LinkedHashMap<String, ByteArray>()
        val mediaFiles = LinkedHashMap<String, ByteArray>()
        val pdfFiles = LinkedHashMap<String, ByteArray>()
        val extractedMediaFiles = LinkedHashMap<String, File>()
        val extractedPdfFiles = LinkedHashMap<String, File>()

        var totalMetadataBytes = 0L
        var entryCount = 0
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount++
                require(entryCount <= MAX_ENTRY_COUNT) {
                    "Archive exceeds maximum entry count ($MAX_ENTRY_COUNT)"
                }
                if (!entry.isDirectory) {
                    val name = entry.name
                    require(isSafeEntryPath(name)) { "Unsafe zip entry path: $name" }

                    when {
                        name.startsWith("media/") -> {
                            val mediaName = name.removePrefix("media/")
                            if (isSafeMediaFileName(mediaName)) {
                                if (mediaTargetDir != null) {
                                    mediaTargetDir.mkdirs()
                                    val target = File(mediaTargetDir, mediaName)
                                    if (isInsideDir(target, mediaTargetDir)) {
                                        streamToFileAtomically(zis, target)
                                        if (target.exists() && target.length() > 0L) {
                                            extractedMediaFiles[mediaName] = target
                                        }
                                    }
                                } else {
                                    val bytes = readEntryBytes(zis, MAX_METADATA_BYTES - totalMetadataBytes)
                                    totalMetadataBytes += bytes.size
                                    mediaFiles[mediaName] = bytes
                                }
                            }
                        }
                        name.startsWith(PDF_REF_PREFIX) -> {
                            val pdfName = name.removePrefix(PDF_REF_PREFIX)
                            if (isSafePdfFileName(pdfName)) {
                                if (pdfTargetDir != null) {
                                    pdfTargetDir.mkdirs()
                                    val target = File(pdfTargetDir, pdfName)
                                    if (isInsideDir(target, pdfTargetDir)) {
                                        if (!target.exists() || target.length() == 0L) {
                                            streamToFileAtomically(zis, target)
                                        }
                                        if (target.exists() && target.length() > 0L) {
                                            extractedPdfFiles[pdfName] = target
                                        }
                                    }
                                } else {
                                    val bytes = readEntryBytes(zis, MAX_METADATA_BYTES - totalMetadataBytes)
                                    totalMetadataBytes += bytes.size
                                    pdfFiles[pdfName] = bytes
                                }
                            }
                        }
                        else -> {
                            val bytes = readEntryBytes(zis, MAX_METADATA_BYTES - totalMetadataBytes)
                            totalMetadataBytes += bytes.size
                            entries[name] = bytes
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val manifestRaw = entries["manifest.json"]?.decodeToString()
            ?: throw IllegalArgumentException("Invalid .fossnote archive: missing manifest.json")
        val manifest = json.decodeFromString<FossNotesManifest>(manifestRaw)
        require(manifest.formatVersion <= FossNotesManifest.CURRENT_FORMAT_VERSION) {
            "Unsupported .fossnote formatVersion=${manifest.formatVersion}"
        }

        val meta = json.decodeFromString<NoteMeta>(
            entries["meta.json"]?.decodeToString() ?: throw IllegalArgumentException("Missing meta.json"),
        )
        require(isSafeId(meta.id)) { "Invalid note id in archive" }
        val content = json.decodeFromString<NoteContent>(
            entries["content.json"]?.decodeToString() ?: throw IllegalArgumentException("Missing content.json"),
        )
        val pages = json.decodeFromString<List<PageModel>>(
            entries["pages.json"]?.decodeToString() ?: "[]",
        )
        require(pages.all { isSafeId(it.id) }) { "Invalid page id in archive" }
        val layers = json.decodeFromString<List<PageLayer>>(
            entries["layers.json"]?.decodeToString() ?: "[]",
        )
        val elements = entries["elements.json"]?.decodeToString()?.let {
            json.decodeFromString<Map<String, PageRichElements>>(it)
        }.orEmpty()
        val outlines = entries["outlines.json"]?.decodeToString()?.let {
            json.decodeFromString<List<OutlineEntry>>(it)
        }.orEmpty()

        val strokesByPage = LinkedHashMap<String, MutableList<RawStrokeData>>()
        for (p in pages) strokesByPage[p.id] = ArrayList()
        for ((name, bytes) in entries) {
            if (!name.startsWith("strokes/") || !name.endsWith(".pb")) continue
            val parts = name.split("/")
            if (parts.size < 3) continue
            val pageId = parts[1]
            if (!isSafeId(pageId)) continue
            val decoded = runCatching { InkStrokeProtoCodec.decode(pageId, bytes) }.getOrNull() ?: continue
            strokesByPage.getOrPut(pageId) { ArrayList() }.add(decoded)
        }
        for (list in strokesByPage.values) {
            list.sortBy { it.creationTimeMs }
        }

        val payload = FossNotesArchivePayload(
            meta = meta,
            content = content,
            pages = pages,
            layers = layers,
            strokesByPage = strokesByPage,
            richElementsByPage = elements,
            outlines = outlines,
            mediaFiles = mediaFiles,
            pdfFiles = pdfFiles,
        )
        return ExtractedFossNotesArchive(
            payload = payload,
            extractedMediaFiles = extractedMediaFiles,
            extractedPdfFiles = extractedPdfFiles,
        )
    }

    private fun writeUtf8Entry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun streamFile(file: File, output: OutputStream) {
        val buffer = ByteArray(STREAM_BUFFER_BYTES)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
            }
        }
    }

    private fun streamToFileAtomically(input: InputStream, target: File) {
        val parent = target.parentFile ?: return
        val tmp = File(parent, ".${target.name}.${System.nanoTime()}.tmp")
        try {
            val buffer = ByteArray(STREAM_BUFFER_BYTES)
            FileOutputStream(tmp).use { fos ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    fos.write(buffer, 0, read)
                }
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                FileInputStream(tmp).use { src ->
                    FileOutputStream(target, false).use { dst ->
                        src.copyTo(dst, STREAM_BUFFER_BYTES)
                    }
                }
                tmp.delete()
            }
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }
    }

    private fun readEntryBytes(input: InputStream, maxRemainingBytes: Long): ByteArray {
        val baos = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var readTotal = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            readTotal += read
            require(readTotal <= maxRemainingBytes) { "Archive metadata exceeds maximum supported size" }
            baos.write(buffer, 0, read)
        }
        return baos.toByteArray()
    }

    private class NonClosingOutputStream(private val delegate: OutputStream) : OutputStream() {
        override fun write(b: Int) = delegate.write(b)
        override fun write(b: ByteArray) = delegate.write(b)
        override fun write(b: ByteArray, off: Int, len: Int) = delegate.write(b, off, len)
        override fun flush() = delegate.flush()
        override fun close() = delegate.flush()
    }
}
