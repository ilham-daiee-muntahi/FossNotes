package com.fossnotes.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File

data class ParsedPdfInfo(
    val pageCount: Int,
    val pageSizesPt: List<Pair<Float, Float>>,
    val outlines: List<Pair<String, Int>>,
)

/**
 * Combines Android's native API 29+ PdfRenderer (fast hardware-safe bitmap rasterization)
 * with Apache PDFBox-Android (text extraction, outlines/TOC, vector authoring).
 */
object PdfDocumentEngine {
    @Volatile
    private var initialized = false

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

    fun inspectPdf(context: Context, pdfFile: File): ParsedPdfInfo {
        ensureInitialized(context)
        if (!pdfFile.exists()) return ParsedPdfInfo(0, emptyList(), emptyList())
        PDDocument.load(pdfFile).use { doc ->
            val sizes = ArrayList<Pair<Float, Float>>(doc.numberOfPages)
            for (i in 0 until doc.numberOfPages) {
                val box = doc.getPage(i).mediaBox
                sizes.add(box.width to box.height)
            }
            val outlines = ArrayList<Pair<String, Int>>()
            val root = doc.documentCatalog?.documentOutline
            if (root != null) {
                collectOutlines(doc, root.firstChild, outlines)
            }
            return ParsedPdfInfo(
                pageCount = doc.numberOfPages,
                pageSizesPt = sizes,
                outlines = outlines,
            )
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
        if (!pdfFile.exists()) return ""
        return runCatching {
            PDDocument.load(pdfFile).use { doc ->
                if (pageIndexZeroBased !in 0 until doc.numberOfPages) return ""
                val stripper = PDFTextStripper().apply {
                    startPage = pageIndexZeroBased + 1
                    endPage = pageIndexZeroBased + 1
                }
                stripper.getText(doc).trim()
            }
        }.getOrDefault("")
    }

    fun extractAllText(context: Context, pdfFile: File, maxPages: Int = 25): Map<Int, String> {
        ensureInitialized(context)
        if (!pdfFile.exists()) return emptyMap()
        return runCatching {
            PDDocument.load(pdfFile).use { doc ->
                val count = minOf(doc.numberOfPages, maxPages)
                val result = LinkedHashMap<Int, String>(count)
                val stripper = PDFTextStripper()
                for (i in 0 until count) {
                    stripper.startPage = i + 1
                    stripper.endPage = i + 1
                    val txt = stripper.getText(doc).trim()
                    if (txt.isNotEmpty()) result[i] = txt
                }
                result
            }
        }.getOrDefault(emptyMap())
    }

    fun renderPdfPageBitmap(pdfFile: File, pageIndex: Int, targetWidthPx: Int): Bitmap? {
        if (!pdfFile.exists() || pageIndex < 0) return null
        return runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex >= renderer.pageCount) return null
                    renderer.openPage(pageIndex).use { page ->
                        val safeW = targetWidthPx.coerceIn(128, 2400)
                        val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val safeH = (safeW * aspect).toInt().coerceIn(128, 3400)
                        val bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        }.getOrNull()
    }

    fun renderPdfThumbnailsBatch(
        pdfFile: File,
        pageIndices: List<Int>,
        targetWidthPx: Int = 240,
    ): Map<Int, Bitmap> {
        if (!pdfFile.exists() || pageIndices.isEmpty()) return emptyMap()
        val result = LinkedHashMap<Int, Bitmap>(pageIndices.size)
        runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for (idx in pageIndices) {
                        if (idx !in 0 until renderer.pageCount) continue
                        renderer.openPage(idx).use { page ->
                            val safeW = targetWidthPx.coerceIn(96, 600)
                            val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                            val safeH = (safeW * aspect).toInt().coerceIn(96, 900)
                            val bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            result[idx] = bmp
                        }
                    }
                }
            }
        }
        return result
    }
}
