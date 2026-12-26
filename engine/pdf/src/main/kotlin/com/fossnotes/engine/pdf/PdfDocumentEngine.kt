package com.fossnotes.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.fossnotes.core.model.PdfInternalLink
import com.fossnotes.core.model.PdfPageGeometry
import com.fossnotes.core.model.PdfWordBox
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ParsedPdfInfo(
    val pageCount: Int,
    val pageSizesPt: List<Pair<Float, Float>>,
    val outlines: List<Pair<String, Int>>,
)

/**
 * Combines Android's native API 29+ PdfRenderer (pooled PDFium sessions + high-DPI clipped
 * viewport tile rasterization) with Apache PDFBox-Android backed by temp-file scratch storage
 * (for low-RAM text extraction, single-pass search, outlines/TOC, and vector authoring).
 */
object PdfDocumentEngine {
    @Volatile
    private var initialized = false

    private const val MAX_RENDERER_POOL_SIZE = 3
    private const val MAX_OUTLINE_PARSE_BYTES = 160L * 1024L * 1024L

    private class RendererSession(
        val key: String,
        val pfd: ParcelFileDescriptor,
        val renderer: PdfRenderer,
    ) {
        val lock = Any()
        var closed: Boolean = false

        fun closeQuietly() {
            synchronized(lock) {
                if (closed) return
                closed = true
                runCatching { renderer.close() }
                runCatching { pfd.close() }
            }
        }
    }

    private val poolLock = Any()
    private val rendererPool = LinkedHashMap<String, RendererSession>(4, 0.75f, true)

    fun ensureInitialized(context: Context) {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    initialized = true
                }
            }
        }
    }

    private fun acquireSession(pdfFile: File): RendererSession? {
        if (!pdfFile.exists() || !pdfFile.canRead()) return null
        val key = "${pdfFile.absolutePath}:${pdfFile.lastModified()}:${pdfFile.length()}"
        var evicted: RendererSession? = null
        val session = synchronized(poolLock) {
            val existing = rendererPool[key]
            if (existing != null && !existing.closed) {
                return existing
            }
            val created = runCatching {
                val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                try {
                    RendererSession(key, pfd, PdfRenderer(pfd))
                } catch (t: Throwable) {
                    runCatching { pfd.close() }
                    throw t
                }
            }.getOrNull() ?: return null
            rendererPool[key] = created
            if (rendererPool.size > MAX_RENDERER_POOL_SIZE) {
                val eldestKey = rendererPool.entries.firstOrNull()?.key
                if (eldestKey != null && eldestKey != key) {
                    evicted = rendererPool.remove(eldestKey)
                }
            }
            created
        }
        evicted?.closeQuietly()
        return session
    }

    fun closeCachedRenderer(pdfFile: File) {
        val prefix = "${pdfFile.absolutePath}:"
        val toClose = ArrayList<RendererSession>()
        synchronized(poolLock) {
            val it = rendererPool.entries.iterator()
            while (it.hasNext()) {
                val entry = it.next()
                if (entry.key.startsWith(prefix)) {
                    toClose.add(entry.value)
                    it.remove()
                }
            }
        }
        toClose.forEach { it.closeQuietly() }
    }

    fun closeAllRenderers() {
        val toClose = synchronized(poolLock) {
            val list = rendererPool.values.toList()
            rendererPool.clear()
            list
        }
        toClose.forEach { it.closeQuietly() }
    }

    private fun <T> withRenderer(pdfFile: File, block: (PdfRenderer) -> T): T? {
        val session = acquireSession(pdfFile) ?: return null
        return synchronized(session.lock) {
            if (session.closed) {
                null
            } else {
                runCatching { block(session.renderer) }.getOrNull()
            }
        }
    }

    /**
     * Reads page count and page dimensions natively via PDFium (fast, near-zero JVM heap),
     * then optionally extracts embedded PDF outlines via temp-file-backed PDFBox.
     */
    fun inspectPdf(context: Context, pdfFile: File, includeOutlines: Boolean = true): ParsedPdfInfo {
        ensureInitialized(context)
        if (!pdfFile.exists()) return ParsedPdfInfo(0, emptyList(), emptyList())

        val nativeSizes = withRenderer(pdfFile) { renderer ->
            val count = renderer.pageCount
            val sizes = ArrayList<Pair<Float, Float>>(count)
            for (i in 0 until count) {
                renderer.openPage(i).use { page ->
                    sizes.add(page.width.toFloat().coerceAtLeast(72f) to page.height.toFloat().coerceAtLeast(72f))
                }
            }
            sizes
        }

        if (nativeSizes != null) {
            val outlines = if (includeOutlines && pdfFile.length() <= MAX_OUTLINE_PARSE_BYTES) {
                extractOutlinesSafe(pdfFile)
            } else {
                emptyList()
            }
            return ParsedPdfInfo(
                pageCount = nativeSizes.size,
                pageSizesPt = nativeSizes,
                outlines = outlines,
            )
        }

        // Fallback to temp-file-backed PDFBox (e.g., on JVM unit tests where native PdfRenderer isn't available)
        return runCatching {
            PDDocument.load(pdfFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                val sizes = ArrayList<Pair<Float, Float>>(doc.numberOfPages)
                for (i in 0 until doc.numberOfPages) {
                    val box = doc.getPage(i).mediaBox
                    sizes.add(box.width to box.height)
                }
                val outlines = if (includeOutlines) {
                    val out = ArrayList<Pair<String, Int>>()
                    doc.documentCatalog?.documentOutline?.firstChild?.let { collectOutlines(doc, it, out) }
                    out
                } else {
                    emptyList()
                }
                ParsedPdfInfo(doc.numberOfPages, sizes, outlines)
            }
        }.getOrDefault(ParsedPdfInfo(0, emptyList(), emptyList()))
    }

    private fun extractOutlinesSafe(pdfFile: File): List<Pair<String, Int>> {
        return try {
            PDDocument.load(pdfFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                val outlines = ArrayList<Pair<String, Int>>()
                val root = doc.documentCatalog?.documentOutline
                if (root != null) {
                    collectOutlines(doc, root.firstChild, outlines)
                }
                outlines
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun collectOutlines(
        doc: PDDocument,
        start: PDOutlineItem?,
        out: MutableList<Pair<String, Int>>,
    ) {
        var current = start
        while (current != null && out.size < 200) {
            val title = current.title?.trim().orEmpty()
            val page = runCatching { current.findDestinationPage(doc) }.getOrNull()
            val idx = if (page != null) doc.pages.indexOf(page) else -1
            if (title.isNotEmpty() && idx >= 0) {
                out.add(title to idx)
            }
            current.firstChild?.let { collectOutlines(doc, it, out) }
            current = current.nextSibling
        }
    }

    fun extractPageText(context: Context, pdfFile: File, pageIndexZeroBased: Int): String {
        ensureInitialized(context)
        if (!pdfFile.exists() || pageIndexZeroBased < 0) return ""
        return try {
            PDDocument.load(pdfFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (pageIndexZeroBased !in 0 until doc.numberOfPages) return ""
                val stripper = PDFTextStripper().apply {
                    startPage = pageIndexZeroBased + 1
                    endPage = pageIndexZeroBased + 1
                }
                stripper.getText(doc).trim()
            }
        } catch (_: Throwable) {
            ""
        }
    }

    /**
     * Opens the PDF once with temp-file scratch storage and extracts text for the requested page indices.
     * Prevents loading multi-hundred-MB PDFs repeatedly during Search or AI Outline generation.
     */
    fun extractPagesTextBatch(
        context: Context,
        pdfFile: File,
        pageIndicesZeroBased: Collection<Int>,
    ): Map<Int, String> {
        ensureInitialized(context)
        if (!pdfFile.exists() || pageIndicesZeroBased.isEmpty()) return emptyMap()
        return try {
            PDDocument.load(pdfFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                val result = LinkedHashMap<Int, String>(pageIndicesZeroBased.size)
                val stripper = PDFTextStripper()
                for (idx in pageIndicesZeroBased.distinct().sorted()) {
                    if (idx !in 0 until doc.numberOfPages) continue
                    stripper.startPage = idx + 1
                    stripper.endPage = idx + 1
                    result[idx] = runCatching { stripper.getText(doc).trim() }.getOrDefault("")
                }
                result
            }
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    fun extractAllText(context: Context, pdfFile: File, maxPages: Int = 25): Map<Int, String> {
        ensureInitialized(context)
        if (!pdfFile.exists()) return emptyMap()
        return try {
            PDDocument.load(pdfFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                val count = minOf(doc.numberOfPages, maxPages)
                val result = LinkedHashMap<Int, String>(count)
                val stripper = PDFTextStripper()
                for (i in 0 until count) {
                    stripper.startPage = i + 1
                    stripper.endPage = i + 1
                    val txt = runCatching { stripper.getText(doc).trim() }.getOrDefault("")
                    if (txt.isNotEmpty()) result[i] = txt
                }
                result
            }
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    /**
     * Lazily extracts per-word normalized bounding boxes (for long-press PDF text selection)
     * AND clickable internal PDF link annotations (TOC / cross-references) for a single page
     * in one temp-file-backed PDFBox pass.
     */
    fun extractPageGeometry(
        context: Context,
        pdfFile: File,
        pageIndexZeroBased: Int,
    ): PdfPageGeometry {
        ensureInitialized(context)
        if (!pdfFile.exists() || pageIndexZeroBased < 0) return PdfPageGeometry()
        return try {
            PDDocument.load(pdfFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (pageIndexZeroBased !in 0 until doc.numberOfPages) return PdfPageGeometry()

                // 1. Extract word bounding boxes via custom PDFTextStripper
                val words = ArrayList<PdfWordBox>()
                var curLineIndex = 0
                var lastBaselineY = Float.NaN
                var lastLineHeight = 12f

                val stripper = object : PDFTextStripper() {
                    override fun writeLineSeparator() {
                        curLineIndex++
                        super.writeLineSeparator()
                    }

                    override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
                        if (textPositions.isNullOrEmpty()) return
                        val wordBuf = StringBuilder()
                        var minX = Float.MAX_VALUE
                        var minY = Float.MAX_VALUE
                        var maxX = -Float.MAX_VALUE
                        var maxY = -Float.MAX_VALUE
                        var pageW = 1f
                        var pageH = 1f

                        fun flushWord() {
                            val token = wordBuf.toString().trim()
                            if (token.isNotEmpty() && minX < maxX && minY < maxY && pageW > 1f && pageH > 1f) {
                                val nl = (minX / pageW).coerceIn(0f, 1f)
                                val nt = (minY / pageH).coerceIn(0f, 1f)
                                val nr = (maxX / pageW).coerceIn(nl, 1f)
                                val nb = (maxY / pageH).coerceIn(nt, 1f)
                                words.add(
                                    PdfWordBox(
                                        index = words.size,
                                        lineIndex = curLineIndex,
                                        text = token,
                                        normLeft = nl,
                                        normTop = nt,
                                        normRight = nr,
                                        normBottom = nb,
                                    ),
                                )
                            }
                            wordBuf.setLength(0)
                            minX = Float.MAX_VALUE
                            minY = Float.MAX_VALUE
                            maxX = -Float.MAX_VALUE
                            maxY = -Float.MAX_VALUE
                        }

                        for (tp in textPositions) {
                            val u = tp.unicode ?: continue
                            if (u.isBlank()) {
                                flushWord()
                                continue
                            }
                            val h = max(tp.heightDir, tp.fontSizeInPt.coerceAtLeast(6f))
                            val baseline = tp.yDirAdj
                            if (!lastBaselineY.isNaN() && kotlin.math.abs(baseline - lastBaselineY) > max(h, lastLineHeight) * 0.65f) {
                                flushWord()
                                curLineIndex++
                            }
                            lastBaselineY = baseline
                            lastLineHeight = h

                            pageW = tp.pageWidth.coerceAtLeast(1f)
                            pageH = tp.pageHeight.coerceAtLeast(1f)
                            val x1 = tp.xDirAdj
                            val x2 = x1 + tp.widthDirAdj.coerceAtLeast(1f)
                            val y1 = baseline - h * 1.05f
                            val y2 = baseline + h * 0.28f

                            if (x1 < minX) minX = x1
                            if (y1 < minY) minY = y1
                            if (x2 > maxX) maxX = x2
                            if (y2 > maxY) maxY = y2
                            wordBuf.append(u)
                        }
                        flushWord()
                    }
                }.apply {
                    sortByPosition = true
                    startPage = pageIndexZeroBased + 1
                    endPage = pageIndexZeroBased + 1
                }
                runCatching { stripper.getText(doc) }

                // 2. Extract clickable internal page links on this page
                val links = ArrayList<PdfInternalLink>()
                val pdPage = doc.getPage(pageIndexZeroBased)
                val box = pdPage.cropBox ?: pdPage.mediaBox
                val bw = box.width.coerceAtLeast(1f)
                val bh = box.height.coerceAtLeast(1f)
                val rot = ((pdPage.rotation % 360) + 360) % 360

                val annotations = runCatching { pdPage.annotations }.getOrNull().orEmpty()
                for (annot in annotations) {
                    if (annot !is PDAnnotationLink) continue
                    val targetIdx = resolveLinkTargetPage(doc, annot)
                    if (targetIdx !in 0 until doc.numberOfPages) continue
                    val r = annot.rectangle ?: continue
                    val ux1 = ((r.lowerLeftX - box.lowerLeftX) / bw).coerceIn(0f, 1f)
                    val ux2 = ((r.upperRightX - box.lowerLeftX) / bw).coerceIn(0f, 1f)
                    val uy1 = ((r.lowerLeftY - box.lowerLeftY) / bh).coerceIn(0f, 1f)
                    val uy2 = ((r.upperRightY - box.lowerLeftY) / bh).coerceIn(0f, 1f)
                    val (nl, nt, nr, nb) = when (rot) {
                        90 -> floatArrayOf(uy1, ux1, uy2, ux2)
                        180 -> floatArrayOf(1f - ux2, uy1, 1f - ux1, uy2)
                        270 -> floatArrayOf(1f - uy2, 1f - ux2, 1f - uy1, 1f - ux1)
                        else -> floatArrayOf(ux1, 1f - uy2, ux2, 1f - uy1)
                    }
                    val left = min(nl, nr).coerceIn(0f, 1f)
                    val right = max(nl, nr).coerceIn(left, 1f)
                    val top = min(nt, nb).coerceIn(0f, 1f)
                    val bottom = max(nt, nb).coerceIn(top, 1f)
                    if (right - left > 0.002f && bottom - top > 0.002f) {
                        links.add(PdfInternalLink(left, top, right, bottom, targetIdx))
                    }
                }

                PdfPageGeometry(words = words, internalLinks = links)
            }
        } catch (_: Throwable) {
            PdfPageGeometry()
        }
    }

    private fun resolveLinkTargetPage(doc: PDDocument, link: PDAnnotationLink): Int {
        val directDest = runCatching { link.destination }.getOrNull()
        val fromDirect = resolveDestinationPageIndex(doc, directDest)
        if (fromDirect >= 0) return fromDirect
        val action = runCatching { link.action }.getOrNull()
        if (action is PDActionGoTo) {
            return resolveDestinationPageIndex(doc, runCatching { action.destination }.getOrNull())
        }
        return -1
    }

    private fun resolveDestinationPageIndex(doc: PDDocument, dest: PDDestination?): Int {
        if (dest == null) return -1
        val pageDest: PDPageDestination? = when (dest) {
            is PDPageDestination -> dest
            is PDNamedDestination -> runCatching { doc.documentCatalog?.findNamedDestinationPage(dest) }.getOrNull()
            else -> null
        }
        if (pageDest == null) return -1
        val explicitPage = runCatching { pageDest.page }.getOrNull()
        if (explicitPage != null) {
            val idx = doc.pages.indexOf(explicitPage)
            if (idx >= 0) return idx
        }
        val num = runCatching { pageDest.retrievePageNumber() }.getOrDefault(-1)
        return if (num in 0 until doc.numberOfPages) num else -1
    }

    /**
     * Computes aspect-ratio-preserving pixel dimensions within [maxWidthPx] x [maxHeightPx].
     */
    fun computeUniformTargetSize(
        pageWidthPt: Int,
        pageHeightPt: Int,
        targetWidthPx: Int,
        maxWidthPx: Int = 2400,
        maxHeightPx: Int = 3400,
    ): Pair<Int, Int> {
        val pw = pageWidthPt.coerceAtLeast(1).toFloat()
        val ph = pageHeightPt.coerceAtLeast(1).toFloat()
        val desiredScale = targetWidthPx.coerceAtLeast(64).toFloat() / pw
        val maxScaleW = maxWidthPx.toFloat() / pw
        val maxScaleH = maxHeightPx.toFloat() / ph
        val scale = min(desiredScale, min(maxScaleW, maxScaleH)).coerceAtLeast(0.05f)
        val outW = (pw * scale).roundToInt().coerceAtLeast(64)
        val outH = (ph * scale).roundToInt().coerceAtLeast(64)
        return outW to outH
    }

    /**
     * Renders a full PDF page using the pooled native PdfRenderer session.
     * Converts to [Bitmap.Config.RGB_565] when [compactRgb565] is true, cutting RAM usage by 50%.
     */
    fun renderPdfPageBitmap(
        pdfFile: File,
        pageIndex: Int,
        targetWidthPx: Int,
        compactRgb565: Boolean = true,
    ): Bitmap? {
        if (!pdfFile.exists() || pageIndex < 0) return null
        return withRenderer(pdfFile) { renderer ->
            if (pageIndex >= renderer.pageCount) return@withRenderer null
            renderer.openPage(pageIndex).use { page ->
                val (safeW, safeH) = computeUniformTargetSize(page.width, page.height, targetWidthPx)
                val argb = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
                Canvas(argb).drawColor(Color.WHITE)
                page.render(argb, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                if (compactRgb565) {
                    val compact = runCatching { argb.copy(Bitmap.Config.RGB_565, false) }.getOrNull()
                    if (compact != null) {
                        argb.recycle()
                        compact
                    } else {
                        argb
                    }
                } else {
                    argb
                }
            }
        }
    }

    /**
     * Renders a razor-sharp clipped high-DPI sub-region of a PDF page for zoomed-in reading up to 10x.
     * Normalized rect coordinates are in [0f..1f] relative to the unrotated PDF page.
     */
    fun renderPdfViewportTile(
        pdfFile: File,
        pageIndex: Int,
        normLeft: Float,
        normTop: Float,
        normRight: Float,
        normBottom: Float,
        tileWidthPx: Int,
        tileHeightPx: Int,
    ): Bitmap? {
        if (!pdfFile.exists() || pageIndex < 0) return null
        val nl = normLeft.coerceIn(0f, 0.99f)
        val nt = normTop.coerceIn(0f, 0.99f)
        val nr = normRight.coerceIn(nl + 0.01f, 1f)
        val nb = normBottom.coerceIn(nt + 0.01f, 1f)

        return withRenderer(pdfFile) { renderer ->
            if (pageIndex >= renderer.pageCount) return@withRenderer null
            renderer.openPage(pageIndex).use { page ->
                val srcLeft = nl * page.width
                val srcTop = nt * page.height
                val srcW = ((nr - nl) * page.width).coerceAtLeast(1f)
                val srcH = ((nb - nt) * page.height).coerceAtLeast(1f)

                val maxSide = 2048
                val reqW = tileWidthPx.coerceAtLeast(64)
                val reqH = tileHeightPx.coerceAtLeast(64)
                val downscale = min(1f, min(maxSide.toFloat() / reqW, maxSide.toFloat() / reqH))
                val outW = (reqW * downscale).roundToInt().coerceIn(64, maxSide)
                val outH = (reqH * downscale).roundToInt().coerceIn(64, maxSide)

                val scaleX = outW.toFloat() / srcW
                val scaleY = outH.toFloat() / srcH
                val matrix = Matrix().apply {
                    setScale(scaleX, scaleY)
                    postTranslate(-srcLeft * scaleX, -srcTop * scaleY)
                }

                val argb = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                Canvas(argb).drawColor(Color.WHITE)
                page.render(argb, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val compact = runCatching { argb.copy(Bitmap.Config.RGB_565, false) }.getOrNull()
                if (compact != null) {
                    argb.recycle()
                    compact
                } else {
                    argb
                }
            }
        }
    }

    fun renderPdfThumbnailsBatch(
        pdfFile: File,
        pageIndices: List<Int>,
        targetWidthPx: Int = 240,
    ): Map<Int, Bitmap> {
        if (!pdfFile.exists() || pageIndices.isEmpty()) return emptyMap()
        val result = LinkedHashMap<Int, Bitmap>(pageIndices.size)
        withRenderer(pdfFile) { renderer ->
            for (idx in pageIndices) {
                if (idx !in 0 until renderer.pageCount) continue
                renderer.openPage(idx).use { page ->
                    val (safeW, safeH) = computeUniformTargetSize(
                        pageWidthPt = page.width,
                        pageHeightPt = page.height,
                        targetWidthPx = targetWidthPx.coerceIn(96, 600),
                        maxWidthPx = 600,
                        maxHeightPx = 900,
                    )
                    val argb = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
                    Canvas(argb).drawColor(Color.WHITE)
                    page.render(argb, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val compact = runCatching { argb.copy(Bitmap.Config.RGB_565, false) }.getOrNull()
                    if (compact != null) {
                        argb.recycle()
                        result[idx] = compact
                    } else {
                        result[idx] = argb
                    }
                }
            }
        }
        return result
    }
}
