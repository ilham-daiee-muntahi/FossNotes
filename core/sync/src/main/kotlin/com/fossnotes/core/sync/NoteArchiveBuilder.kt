package com.fossnotes.core.sync

import android.content.Context
import com.fossnotes.core.database.LoadedNoteBundle
import com.fossnotes.core.database.NoteRepository
import com.fossnotes.core.database.StrokeEntity
import com.fossnotes.core.model.NoteMeta
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.engine.ink.InkStrokeProtoCodec
import com.fossnotes.engine.pdf.FossNotesArchiveCodec
import com.fossnotes.engine.pdf.FossNotesArchivePayload
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Serializes and deserializes notes to/from `.fossnote` archives, preserving ink strokes,
 * rich elements, outlines, embedded images, and source PDFs (deduplicated by SHA-256 hash)
 * with strict canonical path containment and streaming disk I/O.
 */
@Singleton
class NoteArchiveBuilder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: NoteRepository,
) {
    companion object {
        private const val HASH_BUFFER_BYTES = 64 * 1024
        private val HEX_CHARS = "0123456789abcdef".toCharArray()
    }

    private val pdfHashCache = ConcurrentHashMap<String, String>()

    private fun allowedMediaRoots(): List<File> = listOf(
        File(context.filesDir, "images"),
        File(context.filesDir, "synced_media"),
        File(context.filesDir, "snips"),
        File(context.filesDir, "stickers"),
        File(context.filesDir, "scans"),
    ).map { it.canonicalFile }

    private fun allowedPdfRoots(): List<File> = listOf(
        File(context.filesDir, "pdfs"),
    ).map { it.canonicalFile }

    private fun isInsideDir(file: File, dir: File): Boolean = runCatching {
        val canonicalFile = file.canonicalFile.toPath()
        val canonicalDir = dir.canonicalFile.toPath()
        canonicalFile.startsWith(canonicalDir) && canonicalFile != canonicalDir
    }.getOrDefault(false)

    private fun isAllowedMediaFile(file: File): Boolean =
        allowedMediaRoots().any { root -> isInsideDir(file, root) }

    private fun isAllowedPdfFile(file: File): Boolean =
        allowedPdfRoots().any { root -> isInsideDir(file, root) }

    fun getPdfsDirectory(): File = File(context.filesDir, "pdfs").apply { mkdirs() }

    private fun computeSha256PdfName(file: File): String? {
        if (!file.exists() || !file.isFile) return null
        val canonical = runCatching { file.canonicalPath }.getOrNull() ?: return null
        val cacheKey = "$canonical#${file.length()}#${file.lastModified()}"
        pdfHashCache[cacheKey]?.let { return it }
        val hashName = runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(HASH_BUFFER_BYTES)
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    md.update(buf, 0, read)
                }
            }
            val digest = md.digest()
            val hex = CharArray(digest.size * 2)
            for (i in digest.indices) {
                val v = digest[i].toInt() and 0xFF
                hex[i * 2] = HEX_CHARS[v ushr 4]
                hex[i * 2 + 1] = HEX_CHARS[v and 0x0F]
            }
            "${String(hex)}.pdf"
        }.getOrNull() ?: return null
        pdfHashCache[cacheKey] = hashName
        return hashName
    }

    suspend fun exportNoteToBytes(noteId: String): Pair<LoadedNoteBundle, ByteArray>? {
        val bundle = repository.loadNoteBundle(noteId, markAsOpened = false) ?: return null
        val bytes = serializeBundleToBytes(bundle)
        return bundle to bytes
    }

    /**
     * Streams a single note's `.fossnote` archive straight to [output].
     * When [externalPdfCollector] is provided (full library backup mode), PDF files are registered
     * there for deduplicated storage at the outer backup ZIP level instead of embedded per-note.
     * When null (standalone `.fossnote` mode), PDFs are embedded directly inside the archive.
     */
    suspend fun writeNoteArchiveStreaming(
        noteId: String,
        output: OutputStream,
        externalPdfCollector: MutableMap<String, File>? = null,
        closeOutput: Boolean = true,
    ): NoteMeta? {
        val bundle = repository.loadNoteBundle(noteId, markAsOpened = false) ?: return null
        writeBundleArchiveStreaming(
            bundle = bundle,
            output = output,
            externalPdfCollector = externalPdfCollector,
            closeOutput = closeOutput,
        )
        return bundle.meta
    }

    fun writeBundleArchiveStreaming(
        bundle: LoadedNoteBundle,
        output: OutputStream,
        externalPdfCollector: MutableMap<String, File>? = null,
        closeOutput: Boolean = true,
    ) {
        val (payload, mediaFileSources, localPdfSources) = preparePayload(bundle, externalPdfCollector)
        FossNotesArchiveCodec.writeArchiveStreaming(
            payload = payload,
            output = output,
            mediaFileSources = mediaFileSources,
            pdfFileSources = localPdfSources,
            closeOutput = closeOutput,
        )
    }

    fun serializeBundleToBytes(bundle: LoadedNoteBundle): ByteArray {
        val baos = ByteArrayOutputStream()
        writeBundleArchiveStreaming(bundle, baos, externalPdfCollector = null, closeOutput = true)
        return baos.toByteArray()
    }

    private data class PreparedArchive(
        val payload: FossNotesArchivePayload,
        val mediaFileSources: Map<String, File>,
        val pdfFileSources: Map<String, File>,
    )

    private fun preparePayload(
        bundle: LoadedNoteBundle,
        externalPdfCollector: MutableMap<String, File>?,
    ): PreparedArchive {
        val decodedStrokes = bundle.strokesByPage.mapValues { (pid, list) ->
            list.mapNotNull { entity ->
                runCatching { InkStrokeProtoCodec.decode(pid, entity.inkStrokeBlob) }.getOrNull()
            }
        }

        val mediaFileSources = LinkedHashMap<String, File>()
        for (rich in bundle.richElementsByPage.values) {
            for (img in rich.images) {
                if (img.filePath.isBlank()) continue
                val file = File(img.filePath)
                if (!file.exists() || !file.isFile || !isAllowedMediaFile(file)) continue
                val key = file.name
                if (FossNotesArchiveCodec.isSafeMediaFileName(key) && key !in mediaFileSources) {
                    mediaFileSources[key] = file
                }
            }
        }

        val localPdfSources = LinkedHashMap<String, File>()
        val targetPdfCollector = externalPdfCollector ?: localPdfSources

        fun resolvePdfRef(rawPath: String): String {
            if (rawPath.isBlank()) return ""
            val file = File(rawPath)
            if (!file.exists() || !file.isFile || !isAllowedPdfFile(file)) return ""
            val shaName = computeSha256PdfName(file) ?: return ""
            if (!FossNotesArchiveCodec.isSafePdfFileName(shaName)) return ""
            targetPdfCollector.putIfAbsent(shaName, file)
            return "${FossNotesArchiveCodec.PDF_REF_PREFIX}$shaName"
        }

        // Strip absolute sandbox paths; replace valid PDF paths with portable SHA-256 archive refs
        val sanitizedMeta = bundle.meta.copy(
            pdfFilePath = resolvePdfRef(bundle.meta.pdfFilePath),
            thumbnailPath = "",
        )
        val sanitizedPages = bundle.pages.map { page ->
            page.copy(
                sourcePdfPath = resolvePdfRef(page.sourcePdfPath),
                thumbnailPath = "",
            )
        }
        val sanitizedRich = bundle.richElementsByPage.mapValues { (_, rich) ->
            rich.copy(
                images = rich.images.map { img ->
                    val baseName = img.filePath.substringAfterLast('/').substringAfterLast('\\')
                    img.copy(filePath = if (baseName in mediaFileSources) baseName else "")
                },
                textBoxes = rich.textBoxes.map { it.copy(attachmentFilePath = "") },
                dualLinks = rich.dualLinks.map { it.copy(snippetPath = "") },
            )
        }
        val payload = FossNotesArchivePayload(
            meta = sanitizedMeta,
            content = bundle.content,
            pages = sanitizedPages,
            layers = bundle.layers,
            strokesByPage = decodedStrokes,
            richElementsByPage = sanitizedRich,
            outlines = bundle.outlines,
        )
        return PreparedArchive(payload, mediaFileSources, localPdfSources)
    }

    suspend fun importNoteFromBytes(
        bytes: ByteArray,
        preserveIds: Boolean = true,
        sharedPdfPaths: Map<String, String> = emptyMap(),
    ): LoadedNoteBundle = importNoteFromStream(
        input = ByteArrayInputStream(bytes),
        preserveIds = preserveIds,
        sharedPdfPaths = sharedPdfPaths,
    )

    suspend fun importNoteFromStream(
        input: InputStream,
        preserveIds: Boolean = true,
        sharedPdfPaths: Map<String, String> = emptyMap(),
        parentFolderId: String? = null,
    ): LoadedNoteBundle {
        // Stream media into a temporary note scope, then rename if we need a fresh UUID for non-preserving import
        val tempScope = "tmp_${UUID.randomUUID()}"
        val rootMediaDir = File(context.filesDir, "synced_media").apply { mkdirs() }
        val tempMediaDir = File(rootMediaDir, tempScope)
        val pdfsDir = getPdfsDirectory()

        val extracted = try {
            FossNotesArchiveCodec.readArchiveStreaming(
                input = input,
                mediaTargetDir = tempMediaDir,
                pdfTargetDir = pdfsDir,
            )
        } catch (t: Throwable) {
            runCatching { tempMediaDir.deleteRecursively() }
            throw t
        }
        val payload = extracted.payload

        val finalScope = if (preserveIds && FossNotesArchiveCodec.isSafeId(payload.meta.id)) {
            payload.meta.id
        } else {
            UUID.randomUUID().toString()
        }
        val finalMediaDir = File(rootMediaDir, finalScope)
        val restoredMediaPaths = moveExtractedMediaToScope(
            extractedMedia = extracted.extractedMediaFiles,
            tempMediaDir = tempMediaDir,
            finalMediaDir = finalMediaDir,
            rootMediaDir = rootMediaDir,
        )

        val restoredPdfPaths = HashMap<String, String>(sharedPdfPaths.size + extracted.extractedPdfFiles.size)
        restoredPdfPaths.putAll(sharedPdfPaths)
        for ((pdfName, file) in extracted.extractedPdfFiles) {
            if (FossNotesArchiveCodec.isSafePdfFileName(pdfName) && file.exists() && isInsideDir(file, pdfsDir)) {
                restoredPdfPaths[pdfName] = file.absolutePath
            }
        }

        // Check existing local note only when preserving IDs (sync / overwrite restore)
        val existingBundle = if (preserveIds) {
            repository.loadNoteBundle(payload.meta.id, markAsOpened = false)
        } else {
            null
        }
        val existingMeta = existingBundle?.meta
        val existingPagesById = existingBundle?.pages?.associateBy { it.id }.orEmpty()

        fun rebindPdfPath(rawRef: String, fallbackLocalPath: String): String {
            if (FossNotesArchiveCodec.isSafePdfRef(rawRef)) {
                val pdfName = rawRef.removePrefix(FossNotesArchiveCodec.PDF_REF_PREFIX)
                val restored = restoredPdfPaths[pdfName]
                if (!restored.isNullOrBlank()) return restored
                // Also handle case where PDF already exists locally with that hash name
                val candidate = File(pdfsDir, pdfName)
                if (candidate.exists() && candidate.length() > 0L && isInsideDir(candidate, pdfsDir)) {
                    return candidate.absolutePath
                }
            }
            // Backward compatibility: keep existing valid local PDF binding if legacy archive omitted PDF bytes
            if (fallbackLocalPath.isNotBlank()) {
                val existingFile = File(fallbackLocalPath)
                if (existingFile.exists() && existingFile.isFile && isAllowedPdfFile(existingFile)) {
                    return existingFile.absolutePath
                }
            }
            return ""
        }

        val sanitizedMeta = payload.meta.copy(
            pdfFilePath = rebindPdfPath(payload.meta.pdfFilePath, existingMeta?.pdfFilePath.orEmpty()),
            thumbnailPath = existingMeta?.thumbnailPath.orEmpty(),
            // Never allow remote/restored archives to silently unlock a locally locked note
            isLocked = if (existingMeta?.isLocked == true) true else payload.meta.isLocked,
        )
        val sanitizedPages = payload.pages.map { page ->
            val fallbackPagePdf = existingPagesById[page.id]?.sourcePdfPath.orEmpty()
            page.copy(
                sourcePdfPath = rebindPdfPath(page.sourcePdfPath, fallbackPagePdf),
                thumbnailPath = "",
            )
        }
        val patchedRich = payload.richElementsByPage.mapValues { (_, rich) ->
            sanitizeAndPatchRichPaths(rich, restoredMediaPaths)
        }
        val strokesMap = payload.strokesByPage.mapValues { (_, list) ->
            list.map { raw ->
                val b = raw.computeWorldBounds()
                StrokeEntity(
                    id = raw.id,
                    pageId = raw.pageId,
                    layerId = raw.layerId,
                    creationTimeMs = raw.creationTimeMs,
                    inkStrokeBlob = InkStrokeProtoCodec.encode(raw),
                    left = b.left,
                    top = b.top,
                    right = b.right,
                    bottom = b.bottom,
                    localTransform = raw.transform.serialize(),
                )
            }
        }
        val bundle = LoadedNoteBundle(
            meta = sanitizedMeta,
            content = payload.content,
            pages = sanitizedPages,
            layers = payload.layers,
            strokesByPage = strokesMap,
            richElementsByPage = patchedRich,
            outlines = payload.outlines,
        )
        return if (preserveIds) {
            repository.upsertSyncedBundle(bundle)
            bundle
        } else {
            val importedMeta = repository.importLoadedBundle(bundle, parentFolderId = parentFolderId)
            bundle.copy(meta = importedMeta)
        }
    }

    private fun moveExtractedMediaToScope(
        extractedMedia: Map<String, File>,
        tempMediaDir: File,
        finalMediaDir: File,
        rootMediaDir: File,
    ): Map<String, String> {
        if (extractedMedia.isEmpty()) {
            runCatching { tempMediaDir.deleteRecursively() }
            return emptyMap()
        }
        if (!isInsideDir(finalMediaDir, rootMediaDir)) {
            runCatching { tempMediaDir.deleteRecursively() }
            return emptyMap()
        }
        finalMediaDir.mkdirs()
        val result = HashMap<String, String>(extractedMedia.size)
        for ((safeName, tempFile) in extractedMedia) {
            if (!FossNotesArchiveCodec.isSafeMediaFileName(safeName)) continue
            val target = File(finalMediaDir, safeName)
            if (!isInsideDir(target, finalMediaDir)) continue
            if (tempFile.exists()) {
                if (target.exists() && target.length() == tempFile.length()) {
                    runCatching { tempFile.delete() }
                } else {
                    if (target.exists()) target.delete()
                    if (!tempFile.renameTo(target)) {
                        runCatching {
                            tempFile.copyTo(target, overwrite = true)
                            tempFile.delete()
                        }
                    }
                }
            }
            if (target.exists()) {
                result[safeName] = target.absolutePath
            }
        }
        runCatching { tempMediaDir.deleteRecursively() }
        return result
    }

    private fun sanitizeAndPatchRichPaths(
        rich: PageRichElements,
        restoredMediaPaths: Map<String, String>,
    ): PageRichElements {
        val updatedImages = rich.images.map { img ->
            val fileName = img.filePath.substringAfterLast('/').substringAfterLast('\\')
            val restored = if (FossNotesArchiveCodec.isSafeMediaFileName(fileName)) {
                restoredMediaPaths[fileName]
            } else {
                null
            }
            img.copy(filePath = restored.orEmpty())
        }
        val updatedTextBoxes = rich.textBoxes.map { tb ->
            if (tb.attachmentFilePath.isBlank()) tb else tb.copy(attachmentFilePath = "")
        }
        val updatedDualLinks = rich.dualLinks.map { dl ->
            if (dl.snippetPath.isBlank()) dl else dl.copy(snippetPath = "")
        }
        return rich.copy(
            images = updatedImages,
            textBoxes = updatedTextBoxes,
            dualLinks = updatedDualLinks,
        )
    }
}
