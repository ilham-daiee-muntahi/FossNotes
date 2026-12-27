package com.fossnotes.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.fossnotes.core.database.LoadedNoteBundle
import com.fossnotes.core.database.NoteRepository
import com.fossnotes.core.database.StrokeEntity
import com.fossnotes.core.model.DebugTraceLogger
import com.fossnotes.core.model.ImageItem
import com.fossnotes.core.model.PaperSpec
import com.fossnotes.core.model.PaperStyle
import com.fossnotes.core.model.PaperTheme
import com.fossnotes.core.model.TextBoxItem
import com.fossnotes.engine.ink.InkStrokeProtoCodec
import com.fossnotes.engine.pdf.FossNotesArchiveCodec
import com.fossnotes.engine.pdf.PdfDocumentEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles incoming Android Share Sheet ([Intent.ACTION_SEND], [Intent.ACTION_SEND_MULTIPLE])
 * and "Open With" ([Intent.ACTION_VIEW]) intents for PDFs, images, `.fossnote` archives,
 * and plain text, creating a ready-to-edit FossNotes document and returning its note ID.
 */
@Singleton
class SharedImportHandler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: NoteRepository,
) {
    fun isImportableIntent(intent: Intent?): Boolean {
        val action = intent?.action ?: return false
        return when (action) {
            Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> true
            Intent.ACTION_VIEW -> {
                val scheme = intent.data?.scheme
                scheme == "content" || scheme == "file"
            }
            else -> false
        }
    }

    suspend fun importFromIntent(intent: Intent?): String? = withContext(Dispatchers.IO) {
        if (intent == null || !isImportableIntent(intent)) return@withContext null
        val action = intent.action ?: return@withContext null
        val mime = intent.type.orEmpty()
        DebugTraceLogger.log("Share", "importFromIntent", "action=$action mime=$mime")

        when (action) {
            Intent.ACTION_SEND -> {
                val uri = extractSingleStreamUri(intent)
                if (uri != null) {
                    importSingleUri(uri, mime)
                } else {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                    if (!sharedText.isNullOrEmpty()) {
                        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()
                        importSharedText(sharedText, subject)
                    } else {
                        null
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = extractMultipleStreamUris(intent)
                if (uris.isEmpty()) return@withContext null
                val firstName = queryDisplayName(uris.first()).orEmpty().lowercase()
                val firstMime = mime.ifBlank { context.contentResolver.getType(uris.first()).orEmpty() }
                if (firstMime.startsWith("image/") || isImageFileName(firstName)) {
                    importImagesAsNote(uris, "Shared Images")
                } else {
                    var firstOpenedId: String? = null
                    for (u in uris) {
                        val imported = importSingleUri(u, firstMime)
                        if (firstOpenedId == null) firstOpenedId = imported
                    }
                    firstOpenedId
                }
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return@withContext null
                importSingleUri(uri, mime)
            }
            else -> null
        }
    }

    private fun extractSingleStreamUri(intent: Intent): Uri? {
        val extra: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        if (extra != null) return extra
        val clip = intent.clipData
        if (clip != null && clip.itemCount > 0) {
            return clip.getItemAt(0)?.uri
        }
        return intent.data
    }

    private fun extractMultipleStreamUris(intent: Intent): List<Uri> {
        val list: List<Uri>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
        }
        if (!list.isNullOrEmpty()) return list
        val clip = intent.clipData ?: return emptyList()
        val out = ArrayList<Uri>(clip.itemCount)
        for (i in 0 until clip.itemCount) {
            clip.getItemAt(i)?.uri?.let { out.add(it) }
        }
        return out
    }

    private suspend fun importSingleUri(uri: Uri, intentMime: String): String? {
        val displayName = queryDisplayName(uri)
        val lowerName = displayName.orEmpty().lowercase()
        val resolvedMime = intentMime.ifBlank { context.contentResolver.getType(uri).orEmpty() }.lowercase()
        val cleanTitle = displayName?.substringBeforeLast('.')?.ifBlank { null } ?: "Shared Document"

        DebugTraceLogger.log("Share", "importSingleUri", "name=$displayName mime=$resolvedMime")

        return when {
            lowerName.endsWith(".fossnote") -> importFossNotesStream(uri)
            resolvedMime == "application/pdf" || lowerName.endsWith(".pdf") -> importPdfStream(uri, cleanTitle)
            resolvedMime.startsWith("image/") || isImageFileName(lowerName) -> importImagesAsNote(listOf(uri), cleanTitle)
            else -> {
                // Probe: try .fossnote archive, then PDF, then image
                importFossNotesStream(uri)
                    ?: importPdfStream(uri, cleanTitle)
                    ?: importImagesAsNote(listOf(uri), cleanTitle)
            }
        }
    }

    private suspend fun importPdfStream(uri: Uri, title: String): String? {
        val pdfDir = File(context.filesDir, "pdfs").apply { mkdirs() }
        val dest = File(pdfDir, "${UUID.randomUUID()}.pdf")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: return null
            val info = PdfDocumentEngine.inspectPdf(context, dest)
            if (info.pageSizesPt.isEmpty()) {
                dest.delete()
                return null
            }
            val meta = repository.createPdfNote(
                title = title,
                pdfFilePath = dest.absolutePath,
                pageSizesPt = info.pageSizesPt,
                outlines = info.outlines,
                parentFolderId = null,
            )
            runCatching {
                val coverBmp = PdfDocumentEngine.renderPdfPageBitmap(dest, 0, 520)
                if (coverBmp != null) {
                    val thumbDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
                    val thumbFile = File(thumbDir, "${meta.id}_cover.png")
                    FileOutputStream(thumbFile).use { out ->
                        coverBmp.compress(Bitmap.CompressFormat.PNG, 90, out)
                    }
                    coverBmp.recycle()
                    repository.updateNoteThumbnail(meta.id, thumbFile.absolutePath)
                }
            }
            DebugTraceLogger.log("Share", "importPdfStream", "created noteId=${meta.id} pages=${info.pageSizesPt.size}")
            meta.id
        }.onFailure {
            runCatching { dest.delete() }
        }.getOrNull()
    }

    private suspend fun importFossNotesStream(uri: Uri): String? {
        return runCatching {
            val payload = context.contentResolver.openInputStream(uri)?.use { input ->
                FossNotesArchiveCodec.readArchive(input)
            } ?: return null
            val strokesEntityMap = payload.strokesByPage.mapValues { (_, list) ->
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
                strokesByPage = strokesEntityMap,
                richElementsByPage = payload.richElementsByPage,
                outlines = payload.outlines,
            )
            val id = repository.importLoadedBundle(bundle, parentFolderId = null).id
            DebugTraceLogger.log("Share", "importFossNotesStream", "imported noteId=$id")
            id
        }.getOrNull()
    }

    private suspend fun importImagesAsNote(uris: List<Uri>, title: String): String? {
        val savedFiles = ArrayList<Pair<File, Pair<Int, Int>>>()
        val imgDir = File(context.filesDir, "images").apply { mkdirs() }
        for (uri in uris) {
            val dest = File(imgDir, "${UUID.randomUUID()}.jpg")
            val ok = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                } ?: return@runCatching false
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(dest.absolutePath, opts)
                opts.outWidth > 0 && opts.outHeight > 0
            }.getOrDefault(false)
            if (ok) {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(dest.absolutePath, opts)
                savedFiles.add(dest to (opts.outWidth to opts.outHeight))
            } else {
                runCatching { dest.delete() }
            }
        }
        if (savedFiles.isEmpty()) return null

        val meta = repository.createNote(
            title = title,
            parentFolderId = null,
            paperSpec = PaperSpec.A4,
            paperTheme = PaperTheme.WHITE.copy(style = PaperStyle.BLANK),
        )
        val bundle = repository.loadNoteBundle(meta.id) ?: return meta.id
        val layerId = bundle.layers.firstOrNull()?.id.orEmpty()
        var currentPage = bundle.pages.firstOrNull() ?: return meta.id
        val (pageW, pageH) = currentPage.resolvedSize()

        savedFiles.forEachIndexed { idx, (file, dims) ->
            if (idx > 0) {
                currentPage = repository.addPage(
                    noteId = meta.id,
                    customSpec = PaperSpec.A4,
                    customTheme = PaperTheme.WHITE.copy(style = PaperStyle.BLANK),
                ) ?: currentPage
            }
            val (imgW, imgH) = dims
            val maxW = (pageW - 120f).coerceAtLeast(300f)
            val maxH = (pageH - 160f).coerceAtLeast(400f)
            val ratio = minOf(maxW / imgW.coerceAtLeast(1), maxH / imgH.coerceAtLeast(1))
            val drawW = (imgW * ratio).coerceAtLeast(120f)
            val drawH = (imgH * ratio).coerceAtLeast(120f)
            val x = ((pageW - drawW) * 0.5f).coerceAtLeast(40f)
            val y = ((pageH - drawH) * 0.5f).coerceAtLeast(60f)
            repository.upsertImage(
                ImageItem(
                    id = UUID.randomUUID().toString(),
                    pageId = currentPage.id,
                    layerId = layerId,
                    filePath = file.absolutePath,
                    x = x,
                    y = y,
                    width = drawW,
                    height = drawH,
                    createdAt = System.currentTimeMillis(),
                ),
            )
        }
        DebugTraceLogger.log("Share", "importImagesAsNote", "created noteId=${meta.id} images=${savedFiles.size}")
        return meta.id
    }

    private suspend fun importSharedText(text: String, subject: String?): String {
        val derivedTitle = subject?.takeIf { it.isNotBlank() }
            ?: text.lineSequence().firstOrNull { it.isNotBlank() }?.take(40)?.trim()
            ?: "Shared Note"
        val meta = repository.createNote(
            title = derivedTitle,
            parentFolderId = null,
            paperSpec = PaperSpec.A4,
            paperTheme = PaperTheme.WHITE,
        )
        val bundle = repository.loadNoteBundle(meta.id)
        val page = bundle?.pages?.firstOrNull()
        val layerId = bundle?.layers?.firstOrNull()?.id.orEmpty()
        if (page != null) {
            val (pageW, _) = page.resolvedSize()
            val now = System.currentTimeMillis()
            val tb = TextBoxItem(
                id = UUID.randomUUID().toString(),
                pageId = page.id,
                layerId = layerId,
                text = text,
                x = 80f,
                y = 100f,
                width = (pageW - 160f).coerceIn(360f, 960f),
                height = (160f + (text.length / 45) * 34f).coerceIn(180f, 1200f),
                createdAt = now,
                modifiedAt = now,
            )
            repository.upsertTextBox(tb)
        }
        DebugTraceLogger.log("Share", "importSharedText", "created noteId=${meta.id} chars=${text.length}")
        return meta.id
    }

    private fun isImageFileName(lower: String): Boolean =
        lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
            lower.endsWith(".webp") || lower.endsWith(".bmp") || lower.endsWith(".heic")

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment
}
