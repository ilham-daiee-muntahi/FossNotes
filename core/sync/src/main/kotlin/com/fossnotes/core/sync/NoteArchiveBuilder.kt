package com.fossnotes.core.sync

import android.content.Context
import com.fossnotes.core.database.LoadedNoteBundle
import com.fossnotes.core.database.NoteRepository
import com.fossnotes.core.database.StrokeEntity
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.engine.ink.InkStrokeProtoCodec
import com.fossnotes.engine.pdf.FossNotesArchiveCodec
import com.fossnotes.engine.pdf.FossNotesArchivePayload
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Serializes and deserializes individual notes to/from `.fossnote` archive bytes,
 * preserving ink strokes (including DisplayTransform and masks), rich elements, outlines,
 * and embedded image media files with strict canonical path containment.
 */
@Singleton
class NoteArchiveBuilder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: NoteRepository,
) {
    companion object {
        private const val MAX_SINGLE_MEDIA_BYTES = 12L * 1024L * 1024L
        private const val MAX_TOTAL_MEDIA_BYTES = 40L * 1024L * 1024L
    }

    private fun allowedMediaRoots(): List<File> = listOf(
        File(context.filesDir, "images"),
        File(context.filesDir, "synced_media"),
        File(context.filesDir, "snips"),
        File(context.filesDir, "stickers"),
        File(context.filesDir, "scans"),
    ).map { it.canonicalFile }

    private fun isInsideDir(file: File, dir: File): Boolean = runCatching {
        val canonicalFile = file.canonicalFile.toPath()
        val canonicalDir = dir.canonicalFile.toPath()
        canonicalFile.startsWith(canonicalDir) && canonicalFile != canonicalDir
    }.getOrDefault(false)

    private fun isAllowedMediaFile(file: File): Boolean =
        allowedMediaRoots().any { root -> isInsideDir(file, root) }

    suspend fun exportNoteToBytes(noteId: String): Pair<LoadedNoteBundle, ByteArray>? {
        val bundle = repository.loadNoteBundle(noteId) ?: return null
        val bytes = serializeBundleToBytes(bundle)
        return bundle to bytes
    }

    fun serializeBundleToBytes(bundle: LoadedNoteBundle): ByteArray {
        val decodedStrokes = bundle.strokesByPage.mapValues { (pid, list) ->
            list.mapNotNull { entity ->
                runCatching { InkStrokeProtoCodec.decode(pid, entity.inkStrokeBlob) }.getOrNull()
            }
        }
        val mediaFiles = LinkedHashMap<String, ByteArray>()
        var totalMediaBytes = 0L
        for (rich in bundle.richElementsByPage.values) {
            for (img in rich.images) {
                if (img.filePath.isBlank()) continue
                val file = File(img.filePath)
                if (!file.exists() || !file.isFile || !isAllowedMediaFile(file)) continue
                val len = file.length()
                if (len <= 0L || len > MAX_SINGLE_MEDIA_BYTES || totalMediaBytes + len > MAX_TOTAL_MEDIA_BYTES) {
                    continue
                }
                val key = file.name
                if (FossNotesArchiveCodec.isSafeMediaFileName(key) && key !in mediaFiles) {
                    runCatching { file.readBytes() }.getOrNull()?.let { data ->
                        mediaFiles[key] = data
                        totalMediaBytes += data.size
                    }
                }
            }
        }
        // Strip local absolute paths from exported metadata to avoid leaking sandbox paths across devices
        val sanitizedMeta = bundle.meta.copy(pdfFilePath = "", thumbnailPath = "")
        val sanitizedPages = bundle.pages.map { it.copy(sourcePdfPath = "", thumbnailPath = "") }
        val sanitizedRich = bundle.richElementsByPage.mapValues { (_, rich) ->
            rich.copy(
                images = rich.images.map { img ->
                    val baseName = img.filePath.substringAfterLast('/').substringAfterLast('\\')
                    img.copy(filePath = if (baseName in mediaFiles) baseName else "")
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
            mediaFiles = mediaFiles,
        )
        val baos = ByteArrayOutputStream()
        FossNotesArchiveCodec.writeArchive(payload, baos)
        return baos.toByteArray()
    }

    suspend fun importNoteFromBytes(bytes: ByteArray, preserveIds: Boolean = true): LoadedNoteBundle {
        val payload = FossNotesArchiveCodec.readArchive(ByteArrayInputStream(bytes))
        val safeNoteScope = if (preserveIds && FossNotesArchiveCodec.isSafeId(payload.meta.id)) {
            payload.meta.id
        } else {
            UUID.randomUUID().toString()
        }
        val restoredMediaPaths = restoreMediaFiles(safeNoteScope, payload.mediaFiles)

        // Never trust raw filesystem paths from untrusted archives (prevents file exfiltration/deletion/disclosure)
        val existingLocalMeta = if (preserveIds) repository.getNoteMeta(payload.meta.id) else null
        val sanitizedMeta = payload.meta.copy(
            // Preserve existing local PDF binding if syncing an already-linked PDF note, else strip raw path
            pdfFilePath = existingLocalMeta?.pdfFilePath.orEmpty(),
            thumbnailPath = existingLocalMeta?.thumbnailPath.orEmpty(),
            // Never allow remote/restored archives to silently unlock a locally locked note
            isLocked = if (existingLocalMeta?.isLocked == true) true else payload.meta.isLocked,
        )
        val sanitizedPages = payload.pages.map { page ->
            page.copy(
                sourcePdfPath = "",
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
        if (preserveIds) {
            repository.upsertSyncedBundle(bundle)
        } else {
            repository.importLoadedBundle(bundle)
        }
        return bundle
    }

    private fun restoreMediaFiles(noteScope: String, mediaFiles: Map<String, ByteArray>): Map<String, String> {
        if (mediaFiles.isEmpty()) return emptyMap()
        val rootMediaDir = File(context.filesDir, "synced_media").apply { mkdirs() }
        val scopedDir = File(rootMediaDir, noteScope).apply { mkdirs() }
        if (!isInsideDir(scopedDir, rootMediaDir)) return emptyMap()
        val result = HashMap<String, String>(mediaFiles.size)
        for ((name, bytes) in mediaFiles) {
            val safeName = name.substringAfterLast('/').substringAfterLast('\\')
            if (!FossNotesArchiveCodec.isSafeMediaFileName(safeName)) continue
            if (bytes.size.toLong() > MAX_SINGLE_MEDIA_BYTES) continue
            val target = File(scopedDir, safeName)
            if (!isInsideDir(target, scopedDir)) continue
            if (!target.exists() || target.length() != bytes.size.toLong()) {
                runCatching { target.writeBytes(bytes) }
            }
            if (target.exists()) {
                result[safeName] = target.absolutePath
            }
        }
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
