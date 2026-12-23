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
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Serializes and deserializes individual notes to/from `.fossnote` archive bytes,
 * preserving ink strokes (including DisplayTransform and masks), rich elements, outlines,
 * and embedded image media files.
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
                if (!file.exists() || !file.isFile) continue
                val len = file.length()
                if (len <= 0L || len > MAX_SINGLE_MEDIA_BYTES || totalMediaBytes + len > MAX_TOTAL_MEDIA_BYTES) {
                    continue
                }
                val key = file.name
                if (key !in mediaFiles) {
                    runCatching { file.readBytes() }.getOrNull()?.let { data ->
                        mediaFiles[key] = data
                        totalMediaBytes += data.size
                    }
                }
            }
        }
        val payload = FossNotesArchivePayload(
            meta = bundle.meta,
            content = bundle.content,
            pages = bundle.pages,
            layers = bundle.layers,
            strokesByPage = decodedStrokes,
            richElementsByPage = bundle.richElementsByPage,
            outlines = bundle.outlines,
            mediaFiles = mediaFiles,
        )
        val baos = ByteArrayOutputStream()
        FossNotesArchiveCodec.writeArchive(payload, baos)
        return baos.toByteArray()
    }

    suspend fun importNoteFromBytes(bytes: ByteArray, preserveIds: Boolean = true): LoadedNoteBundle {
        val payload = FossNotesArchiveCodec.readArchive(ByteArrayInputStream(bytes))
        val restoredMediaPaths = restoreMediaFiles(payload.mediaFiles)
        val patchedRich = if (restoredMediaPaths.isEmpty()) {
            payload.richElementsByPage
        } else {
            payload.richElementsByPage.mapValues { (_, rich) ->
                patchRichMediaPaths(rich, restoredMediaPaths)
            }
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
            meta = payload.meta,
            content = payload.content,
            pages = payload.pages,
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

    private fun restoreMediaFiles(mediaFiles: Map<String, ByteArray>): Map<String, String> {
        if (mediaFiles.isEmpty()) return emptyMap()
        val mediaDir = File(context.filesDir, "synced_media").apply { mkdirs() }
        val result = HashMap<String, String>(mediaFiles.size)
        for ((name, bytes) in mediaFiles) {
            val safeName = name.substringAfterLast('/').substringAfterLast('\\')
            if (safeName.isBlank() || safeName.contains("..")) continue
            val target = File(mediaDir, safeName)
            if (!target.exists() || target.length() != bytes.size.toLong()) {
                runCatching { target.writeBytes(bytes) }
            }
            if (target.exists()) {
                result[safeName] = target.absolutePath
            }
        }
        return result
    }

    private fun patchRichMediaPaths(
        rich: PageRichElements,
        restoredMediaPaths: Map<String, String>,
    ): PageRichElements {
        if (rich.images.isEmpty()) return rich
        val updatedImages = rich.images.map { img ->
            if (img.filePath.isBlank()) {
                img
            } else {
                val existing = File(img.filePath)
                if (existing.exists()) {
                    img
                } else {
                    val fileName = img.filePath.substringAfterLast('/').substringAfterLast('\\')
                    val restored = restoredMediaPaths[fileName]
                    if (restored != null) img.copy(filePath = restored) else img
                }
            }
        }
        return rich.copy(images = updatedImages)
    }
}
