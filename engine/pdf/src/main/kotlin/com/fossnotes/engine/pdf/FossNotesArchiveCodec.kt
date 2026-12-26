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
) {
    companion object {
        const val CURRENT_FORMAT_VERSION = 1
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
)

/**
 * Pure Kotlin/JVM ZIP archive codec for FossNotes's native `.fossnote` format.
 * Stores structured JSON manifests alongside binary protobuf ink strokes and optional media attachments.
 */
object FossNotesArchiveCodec {
    private const val MAX_ARCHIVE_BYTES = 100L * 1024L * 1024L
    private const val MAX_ENTRY_COUNT = 5_000
    private val SAFE_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,64}$")
    private val SAFE_MEDIA_NAME_REGEX = Regex("^[A-Za-z0-9._-]{1,128}$")

    fun isSafeId(id: String): Boolean = SAFE_ID_REGEX.matches(id)

    fun isSafeMediaFileName(name: String): Boolean =
        name.isNotBlank() && name != "." && name != ".." && !name.contains("..") && SAFE_MEDIA_NAME_REGEX.matches(name)

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    fun writeArchive(payload: FossNotesArchivePayload, output: OutputStream) {
        val strokeCount = payload.strokesByPage.values.sumOf { it.size }
        val manifest = FossNotesManifest(
            formatVersion = FossNotesManifest.CURRENT_FORMAT_VERSION,
            exportedAtMs = System.currentTimeMillis(),
            pageCount = payload.pages.size,
            strokeCount = strokeCount,
        )
        ZipOutputStream(output).use { zos ->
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
            for ((mediaName, bytes) in payload.mediaFiles) {
                val safeName = mediaName.substringAfterLast('/').substringAfterLast('\\')
                if (!isSafeMediaFileName(safeName)) continue
                zos.putNextEntry(ZipEntry("media/$safeName"))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
    }

    fun readArchive(input: InputStream): FossNotesArchivePayload {
        val entries = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0L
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
                    val segments = name.split('/')
                    require(
                        name.isNotBlank() &&
                            !name.startsWith("/") &&
                            !name.contains("\\") &&
                            !name.contains('\u0000') &&
                            !name.contains("..") &&
                            segments.none { it == "." || it == ".." },
                    ) {
                        "Unsafe zip entry path: $name"
                    }
                    val bytes = readEntryBytes(zis, MAX_ARCHIVE_BYTES - totalBytes)
                    totalBytes += bytes.size
                    entries[name] = bytes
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
        val mediaFiles = LinkedHashMap<String, ByteArray>()
        for ((name, bytes) in entries) {
            if (name.startsWith("media/")) {
                val mediaName = name.removePrefix("media/")
                if (isSafeMediaFileName(mediaName)) {
                    mediaFiles[mediaName] = bytes
                }
                continue
            }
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

        return FossNotesArchivePayload(
            meta = meta,
            content = content,
            pages = pages,
            layers = layers,
            strokesByPage = strokesByPage,
            richElementsByPage = elements,
            outlines = outlines,
            mediaFiles = mediaFiles,
        )
    }

    private fun writeUtf8Entry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun readEntryBytes(input: InputStream, maxRemainingBytes: Long): ByteArray {
        val baos = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var readTotal = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            readTotal += read
            require(readTotal <= maxRemainingBytes) { "Archive exceeds maximum supported size" }
            baos.write(buffer, 0, read)
        }
        return baos.toByteArray()
    }
}
