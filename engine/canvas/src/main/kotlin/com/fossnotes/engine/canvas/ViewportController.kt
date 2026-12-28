package com.fossnotes.engine.canvas

import com.fossnotes.core.model.DisplayTransform
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.Point2D
import com.fossnotes.core.model.Rect2D
import kotlin.math.max

/**
 * Pure Kotlin paginated & unbounded viewport coordinate controller.
 * Supports extended page margins, free-moving pages with drag resistance,
 * overscroll detection for swipe-up-to-add-page, and minimap viewport math.
 */
class ViewportController(
    val pageGapPx: Float = 32f,
    val horizontalPaddingPx: Float = 24f,
    val minZoom: Float = 0.25f,
    val maxZoom: Float = 10.0f,
) {
    var viewWidth: Float = 1080f
        private set
    var viewHeight: Float = 1920f
        private set
    var zoom: Float = 1f
        private set
    var offsetX: Float = 0f
        private set
    var offsetY: Float = 0f
        private set
    var isUnbounded: Boolean = false
        private set
    var isVerticalScroll: Boolean = false
        private set
    val isInfinite: Boolean
        get() = isUnbounded || isVerticalScroll
    var freeMovingPage: Boolean = false
    var dragResistance: Float = 0.35f

    private val effectiveMinZoom: Float
        get() = if (isUnbounded) 0.1f else minZoom

    private var pages: List<PageModel> = emptyList()
    private val pageWorldFrames = LinkedHashMap<String, Rect2D>()
    private var totalWorldHeight: Float = 0f
    private var maxWorldWidth: Float = 0f

    fun setViewportSize(width: Float, height: Float) {
        if (width <= 0f || height <= 0f) return
        viewWidth = width
        viewHeight = height
        clampOffsets()
    }

    fun setPages(newPages: List<PageModel>, unbounded: Boolean) {
        pages = newPages
        val firstSpec = newPages.firstOrNull()?.paperSpec
        isVerticalScroll = firstSpec?.isVerticalScroll == true
        isUnbounded = (unbounded || firstSpec?.isUnbounded == true) && !isVerticalScroll
        recomputeLayout()
        if (viewWidth > 0f && viewHeight > 0f) {
            clampOffsets()
        }
    }

    fun getPageList(): List<PageModel> = pages

    fun getPageWorldFrame(pageId: String): Rect2D? = pageWorldFrames[pageId]

    fun getPageIndex(pageId: String): Int = pages.indexOfFirst { it.id == pageId }

    private fun recomputeLayout() {
        pageWorldFrames.clear()
        if (pages.isEmpty()) {
            totalWorldHeight = 0f
            maxWorldWidth = 0f
            return
        }
        if (isInfinite) {
            val first = pages.first()
            val (w, h) = first.resolvedSizeWithMargins()
            pageWorldFrames[first.id] = Rect2D(0f, 0f, w, h)
            maxWorldWidth = w
            totalWorldHeight = h
            return
        }
        var maxW = 0f
        for (p in pages) {
            val (w, _) = p.resolvedSizeWithMargins()
            if (w > maxW) maxW = w
        }
        maxWorldWidth = maxW
        var cursorY = pageGapPx
        for (p in pages) {
            val (w, h) = p.resolvedSizeWithMargins()
            val left = (maxW - w) * 0.5f
            pageWorldFrames[p.id] = Rect2D(left, cursorY, left + w, cursorY + h)
            cursorY += h + pageGapPx
        }
        totalWorldHeight = cursorY
    }

    fun fitPageWidth(pageIndex: Int = 0) {
        val page = pages.getOrNull(pageIndex) ?: return
        val frame = pageWorldFrames[page.id] ?: return
        if (frame.width <= 0f || viewWidth <= 0f) return
        if (isUnbounded) {
            zoom = 1f
            offsetX = (viewWidth - frame.width) * 0.5f
            offsetY = (viewHeight - frame.height) * 0.5f
            return
        }
        if (isVerticalScroll) {
            val usableWidth = max(100f, viewWidth - horizontalPaddingPx * 2f)
            zoom = (usableWidth / frame.width).coerceIn(effectiveMinZoom, maxZoom)
            offsetX = (viewWidth - frame.width * zoom) * 0.5f
            offsetY = 16f
            clampOffsets()
            return
        }
        val usableWidth = max(100f, viewWidth - horizontalPaddingPx * 2f)
        val fitWidthZoom = usableWidth / frame.width
        val targetZoom = if (viewWidth > viewHeight && frame.height > frame.width) {
            val fitLandscapeZoom = (viewHeight * 1.25f) / frame.height
            minOf(fitWidthZoom, fitLandscapeZoom)
        } else {
            fitWidthZoom
        }
        zoom = targetZoom.coerceIn(effectiveMinZoom, maxZoom)
        offsetX = (viewWidth - maxWorldWidth * zoom) * 0.5f
        offsetY = -frame.top * zoom + 16f
        clampOffsets()
    }

    /**
     * Double-tap zoom behavior:
     * - Fits exact page width centered horizontally while preserving the tapped vertical reading position.
     * - If already within 8% of exact fit-width, zooms smoothly to 1.8x around the tapped point.
     */
    fun toggleDoubleTapFitWidth(screenX: Float, screenY: Float) {
        if (viewWidth <= 0f || viewHeight <= 0f || pages.isEmpty()) return
        if (isUnbounded) {
            val targetZoom = if (kotlin.math.abs(zoom - 1f) < 0.08f) 1.8f else 1f
            zoomAt(targetZoom / zoom.coerceAtLeast(0.05f), screenX, screenY)
            return
        }
        val pageId = findPageIdAtScreen(screenX, screenY) ?: pages.getOrNull(currentPageIndex())?.id ?: return
        val frame = pageWorldFrames[pageId] ?: return
        if (frame.width <= 0f) return

        val usableWidth = max(100f, viewWidth - horizontalPaddingPx * 2f)
        val fitWidthZoom = (usableWidth / frame.width).coerceIn(effectiveMinZoom, maxZoom)
        val alreadyFitWidth = kotlin.math.abs(zoom - fitWidthZoom) / fitWidthZoom.coerceAtLeast(0.01f) < 0.08f

        if (alreadyFitWidth) {
            val targetZoom = (fitWidthZoom * 1.8f).coerceAtMost(maxZoom)
            zoomAt(targetZoom / zoom.coerceAtLeast(0.01f), screenX, screenY)
        } else {
            val worldY = (screenY - offsetY) / zoom.coerceAtLeast(0.01f)
            zoom = fitWidthZoom
            offsetX = viewWidth * 0.5f - frame.centerX * zoom
            offsetY = screenY - worldY * zoom
            clampOffsets()
        }
    }

    fun fitWorldBounds(bounds: Rect2D, paddingScreenPx: Float = 56f) {
        if (viewWidth <= 0f || viewHeight <= 0f) return
        val bw = bounds.width.coerceAtLeast(100f)
        val bh = bounds.height.coerceAtLeast(100f)
        val usableW = (viewWidth - paddingScreenPx * 2f).coerceAtLeast(120f)
        val usableH = (viewHeight - paddingScreenPx * 2f).coerceAtLeast(120f)
        val targetZoom = minOf(usableW / bw, usableH / bh).coerceIn(effectiveMinZoom, 1.5f)
        zoom = targetZoom
        offsetX = viewWidth * 0.5f - bounds.centerX * zoom
        offsetY = viewHeight * 0.5f - bounds.centerY * zoom
        clampOffsets()
    }

    fun setCamera(newZoom: Float, newOffsetX: Float, newOffsetY: Float) {
        zoom = newZoom.coerceIn(effectiveMinZoom, maxZoom)
        offsetX = newOffsetX
        offsetY = newOffsetY
        clampOffsets()
    }

    fun panBy(dx: Float, dy: Float) {
        val damp = if (freeMovingPage && !isInfinite) (1f - dragResistance.coerceIn(0f, 0.85f) * 0.5f) else 1f
        offsetX += dx * damp
        offsetY += dy
        clampOffsets()
    }

    fun isAtBottomEdge(thresholdPx: Float = 24f): Boolean {
        if (isInfinite || pages.isEmpty()) return false
        val contentH = totalWorldHeight * zoom
        val minY = viewHeight - contentH - pageGapPx
        return contentH <= viewHeight || offsetY <= minY + thresholdPx
    }

    fun zoomAt(scaleFactor: Float, focusScreenX: Float, focusScreenY: Float) {
        if (!scaleFactor.isFinite() || scaleFactor <= 0f) return
        val oldZoom = zoom
        val newZoom = (oldZoom * scaleFactor).coerceIn(effectiveMinZoom, maxZoom)
        if (newZoom == oldZoom) return
        val worldX = (focusScreenX - offsetX) / oldZoom
        val worldY = (focusScreenY - offsetY) / oldZoom
        zoom = newZoom
        offsetX = focusScreenX - worldX * newZoom
        offsetY = focusScreenY - worldY * newZoom
        clampOffsets()
    }

    fun jumpToPage(pageIndex: Int) {
        val page = pages.getOrNull(pageIndex) ?: return
        val frame = pageWorldFrames[page.id] ?: return
        offsetY = -frame.top * zoom + 16f
        clampOffsets()
    }

    fun scrollToVerticalWorldY(worldY: Float) {
        offsetY = -worldY.coerceAtLeast(0f) * zoom + 16f
        clampOffsets()
    }

    fun centerOnWorldPoint(worldX: Float, worldY: Float) {
        offsetX = viewWidth * 0.5f - worldX * zoom
        offsetY = viewHeight * 0.5f - worldY * zoom
        clampOffsets()
    }

    fun visibleWorldRect(): Rect2D {
        val topLeft = screenToWorld(0f, 0f)
        val bottomRight = screenToWorld(viewWidth, viewHeight)
        return Rect2D(topLeft.x, topLeft.y, bottomRight.x, bottomRight.y)
    }

    fun screenToWorld(screenX: Float, screenY: Float): Point2D = Point2D(
        x = (screenX - offsetX) / zoom,
        y = (screenY - offsetY) / zoom,
    )

    fun worldToScreen(worldX: Float, worldY: Float): Point2D = Point2D(
        x = worldX * zoom + offsetX,
        y = worldY * zoom + offsetY,
    )

    fun screenToPage(pageId: String, screenX: Float, screenY: Float): Point2D? {
        val frame = pageWorldFrames[pageId] ?: return null
        val world = screenToWorld(screenX, screenY)
        return Point2D(world.x - frame.left, world.y - frame.top)
    }

    fun pageToScreenTransform(pageId: String): DisplayTransform? {
        val frame = pageWorldFrames[pageId] ?: return null
        return DisplayTransform.fromAffine6(
            a = zoom,
            b = 0f,
            c = 0f,
            d = zoom,
            tx = frame.left * zoom + offsetX,
            ty = frame.top * zoom + offsetY,
        )
    }

    fun findPageIdAtScreen(screenX: Float, screenY: Float): String? {
        if (isUnbounded) return pages.firstOrNull()?.id
        val world = screenToWorld(screenX, screenY)
        if (isVerticalScroll) {
            val first = pages.firstOrNull() ?: return null
            val frame = pageWorldFrames[first.id] ?: return first.id
            return if (world.x in (frame.left - 32f)..(frame.right + 32f) && world.y >= -32f) first.id else null
        }
        for (page in pages) {
            val frame = pageWorldFrames[page.id] ?: continue
            if (frame.contains(world.x, world.y)) return page.id
        }
        return null
    }

    fun currentPageIndex(): Int {
        if (pages.isEmpty()) return 0
        if (isInfinite) return 0
        val centerWorldY = screenToWorld(viewWidth * 0.5f, viewHeight * 0.4f).y
        var bestIdx = 0
        var bestDist = Float.MAX_VALUE
        pages.forEachIndexed { idx, p ->
            val frame = pageWorldFrames[p.id] ?: return@forEachIndexed
            if (centerWorldY in frame.top..frame.bottom) return idx
            val dist = kotlin.math.abs(frame.centerY - centerWorldY)
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = idx
            }
        }
        return bestIdx
    }

    fun visiblePageIndices(): IntRange {
        if (pages.isEmpty()) return IntRange.EMPTY
        if (isInfinite) return 0..0
        val topWorld = -offsetY / zoom - 64f
        val bottomWorld = (viewHeight - offsetY) / zoom + 64f
        var first = -1
        var last = -1
        pages.forEachIndexed { idx, page ->
            val frame = pageWorldFrames[page.id] ?: return@forEachIndexed
            if (frame.bottom >= topWorld && frame.top <= bottomWorld) {
                if (first == -1) first = idx
                last = idx
            }
        }
        return if (first == -1) IntRange.EMPTY else first..last
    }

    fun getTotalWorldHeight(): Float = totalWorldHeight
    fun getMaxWorldWidth(): Float = maxWorldWidth

    private fun clampOffsets() {
        if (isUnbounded || pages.isEmpty()) return
        val contentW = maxWorldWidth * zoom
        if (freeMovingPage && !isVerticalScroll) {
            val slackX = viewWidth * 0.45f
            offsetX = offsetX.coerceIn(viewWidth - contentW - slackX, slackX)
        } else {
            offsetX = if (contentW <= viewWidth) {
                (viewWidth - contentW) * 0.5f
            } else {
                val minX = viewWidth - contentW - horizontalPaddingPx
                val maxX = horizontalPaddingPx
                offsetX.coerceIn(minX, maxX)
            }
        }
        if (isVerticalScroll) {
            // Prevent scrolling above the top edge, allow unlimited downward scrolling
            offsetY = offsetY.coerceAtMost(pageGapPx)
            return
        }
        val contentH = totalWorldHeight * zoom
        offsetY = if (contentH <= viewHeight) {
            (viewHeight - contentH) * 0.2f
        } else {
            val minY = viewHeight - contentH - pageGapPx
            val maxY = pageGapPx
            offsetY.coerceIn(minY, maxY)
        }
    }
}
