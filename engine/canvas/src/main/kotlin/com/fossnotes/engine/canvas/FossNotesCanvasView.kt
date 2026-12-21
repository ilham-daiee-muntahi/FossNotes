package com.fossnotes.engine.canvas

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.annotation.UiThread
import androidx.ink.authoring.InProgressStrokeId
import androidx.ink.authoring.InProgressStrokesFinishedListener
import androidx.ink.authoring.InProgressStrokesView
import androidx.ink.strokes.Stroke
import com.fossnotes.core.model.DisplayTransform
import com.fossnotes.core.model.DualLinkItem
import com.fossnotes.core.model.EraserMode
import com.fossnotes.core.model.PageLayer
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.core.model.Point2D
import com.fossnotes.core.model.QuoteMarkupItem
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.Rect2D
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.StrokeMask
import com.fossnotes.core.model.StrokeSamplePoint
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextBoxItem
import com.fossnotes.core.model.ToolKind
import com.fossnotes.engine.ink.BrushRegistry
import com.fossnotes.engine.ink.InkStrokeAdapter
import com.fossnotes.engine.ink.LassoHitTester
import com.fossnotes.engine.ink.StrokeMaskEngine
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Modular FossNotes canvas view host stacking:
 *  1) DryCanvasView — GPU RenderNode cached paper, PDF background, rich elements & committed ink
 *  2) InProgressStrokesView — Jetpack Ink front-buffer wet ink
 *  3) SelectionOverlayView — Lasso, Eraser ring, Shape/Snip/Annotation previews, Ruler+Protractor, Infinite Canvas Mini Map
 */
@SuppressLint("ViewConstructor")
class FossNotesCanvasView(
    context: Context,
) : FrameLayout(context), InProgressStrokesFinishedListener, GestureRouter.Listener {

    interface Callbacks {
        fun onStrokesChanged(delta: MutationDelta)
        fun onHistoryStateChanged(canUndo: Boolean, canRedo: Boolean)
        fun onCurrentPageChanged(pageIndex: Int)
        fun onSelectionChanged(selectedCount: Int)
        fun onViewportChanged(pageIndex: Int, zoom: Float, offsetX: Float, offsetY: Float)
        fun onSwipeUpAddPage() {}
        fun onShapeCreated(shape: ShapeItem) {}
        fun onStudyTapeToggled(shape: ShapeItem) {}
        fun onTapPlaceTextBox(pageId: String, pageX: Float, pageY: Float) {}
        fun onTextBoxTapped(item: TextBoxItem) {}
        fun onTableTapped(item: TableItem) {}
        fun onDualLinkTapped(item: DualLinkItem) {}
        fun onAnnotationCreated(quote: QuoteMarkupItem) {}
        fun onRegionSnipped(pageId: String, pageRect: Rect2D, croppedBitmap: Bitmap?, isCircleToAsk: Boolean) {}
    }

    var callbacks: Callbacks? = null
    var pdfPageBitmapProvider: ((Int) -> Bitmap?)? = null

    val viewport = ViewportController()
    val pageCache = RenderNodePageCache(maxEntries = 12)
    val undoRedo = UndoRedoManager(maxDepth = 100)

    private val dryView = DryCanvasView(context)
    private val wetInkView = InProgressStrokesView(context)
    private val overlayView = SelectionOverlayView(context)
    private val gestureRouter = GestureRouter(context, wetInkView, this)

    private var boundNoteId: String? = null
    private var pages: List<PageModel> = emptyList()
    private var layers: List<PageLayer> = emptyList()
    private var activeLayerId: String = ""
    private val strokesByPage = LinkedHashMap<String, MutableList<RawStrokeData>>()
    private val richByPage = LinkedHashMap<String, PageRichElements>()

    private var activeTool: ToolKind = ToolKind.FOUNTAIN
    private var activeShapeKind: ShapeKind = ShapeKind.RECTANGLE
    private var activeAnnotationKind: QuoteMarkupKind = QuoteMarkupKind.HIGHLIGHT
    private var activeAnnotationColorArgb: Int = 0x66FFEB3B
    private var activeColorArgb: Int = 0xFF1A1C1E.toInt()
    private var activeBrushSize: Float = 4f
    private var eraserMode: EraserMode = EraserMode.PIXEL
    private var eraseHighlighterOnly: Boolean = false
    private var eraserRadiusPx: Float = 24f
    private var darkInversionEnabled: Boolean = false
    private var readingModeEnabled: Boolean = false
    private var adaptiveStrokeWidthEnabled: Boolean = false
    private var swipeUpToAddPageEnabled: Boolean = true
    private var showMiniMapEnabled: Boolean = true

    // Ruler & Protractor state
    private var ruler = RulerState(visible = false)
    private var draggingRulerBody = false
    private var rotatingRulerHandle = false
    private var rulerLastTouchX = 0f
    private var rulerLastTouchY = 0f
    private var rulerDragStartAngle = 0f
    private var rulerInitialAngle = 0f
    private var rulerLinePageId: String? = null
    private var rulerLineStartPage: Point2D? = null
    private var rulerLineEndPage: Point2D? = null

    // Minimap drag
    private var draggingMiniMap = false
    private var miniMapRect = RectF()

    // Swipe-up-to-add-page overscroll accumulator
    private var bottomOverscrollAccum = 0f
    private var lastSwipeAddTriggerMs = 0L

    // Active wet stroke tracking
    private val activeStrokeMeta = HashMap<InProgressStrokeId, PendingStrokeMeta>()
    private var currentWetStrokeId: InProgressStrokeId? = null
    private var finishedListenerAttached: Boolean = false

    // Shape / Snip / Circle-to-Ask / Annotation drag state
    private var dragBoxPageId: String? = null
    private var dragBoxStartPage: Point2D? = null
    private var dragBoxEndPage: Point2D? = null

    // Eraser gesture state
    private var lastEraserPageId: String? = null
    private var lastEraserPagePoint: Point2D? = null
    private var eraserCursorScreen: Point2D? = null
    private val pendingMaskBefore = LinkedHashMap<String, List<StrokeMask>>()
    private val pendingMaskAfter = LinkedHashMap<String, List<StrokeMask>>()
    private val pendingDeletedStrokes = ArrayList<RawStrokeData>()

    // Lasso gesture state
    private var lassoPageId: String? = null
    private val lassoScreenPath = ArrayList<Point2D>()
    private val lassoPagePath = ArrayList<Point2D>()
    private var selectedPageId: String? = null
    private var selectedIds: Set<String> = emptySet()
    private var isDraggingSelection: Boolean = false
    private var dragStartScreen: Point2D? = null
    private val dragBeforeTransforms = LinkedHashMap<String, DisplayTransform>()
    private val dragCurrentTransforms = LinkedHashMap<String, DisplayTransform>()
    private var dragAccumDx: Float = 0f
    private var dragAccumDy: Float = 0f

    private var lastReportedPageIndex: Int = -1
    private var hasFittedInitialViewport: Boolean = false
    private var initialPageIndex: Int = 0
    private var initialZoom: Float? = null
    private var initialOffsetX: Float? = null
    private var initialOffsetY: Float? = null

    private data class PendingStrokeMeta(
        val pageId: String,
        val layerId: String,
        val brushFamilyId: String,
        val originalColorArgb: Int,
    )

    init {
        setBackgroundColor(Color.TRANSPARENT)
        addView(dryView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(wetInkView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(overlayView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        attachFinishedStrokesListener()
    }

    private fun attachFinishedStrokesListener() {
        if (!finishedListenerAttached) {
            wetInkView.addFinishedStrokesListener(this)
            finishedListenerAttached = true
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attachFinishedStrokesListener()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        viewport.setViewportSize(w.toFloat(), h.toFloat())
        if (w > 0 && h > 0) {
            if (!hasFittedInitialViewport && pages.isNotEmpty()) {
                applyInitialCamera()
            }
            if (!ruler.visible) {
                ruler = ruler.copy(centerX = w * 0.5f, centerY = h * 0.5f, lengthPx = min(w * 0.72f, 760f))
            }
            miniMapRect.set(w - 188f, h - 220f, w - 20f, h - 52f)
        }
        dryView.invalidate()
        overlayView.invalidate()
    }

    fun bindDocument(
        noteId: String,
        newPages: List<PageModel>,
        newLayers: List<PageLayer>,
        newActiveLayerId: String,
        newStrokes: Map<String, List<RawStrokeData>>,
        newRichElements: Map<String, PageRichElements> = emptyMap(),
        unbounded: Boolean,
        savedPageIndex: Int = 0,
        savedZoom: Float = 1f,
        savedOffsetX: Float = 0f,
        savedOffsetY: Float = 0f,
    ) {
        val isNewNote = boundNoteId != noteId
        pages = newPages
        layers = newLayers
        activeLayerId = newActiveLayerId
        viewport.setPages(newPages, unbounded)

        richByPage.clear()
        for ((pid, rich) in newRichElements) {
            richByPage[pid] = rich
        }

        if (isNewNote) {
            boundNoteId = noteId
            undoRedo.clear()
            pageCache.trimMemory()
            pageCache.clearStrokeCache()
            strokesByPage.clear()
            for ((pid, list) in newStrokes) {
                strokesByPage[pid] = list.toMutableList()
            }
            clearSelection()
            initialPageIndex = savedPageIndex.coerceIn(0, (newPages.size - 1).coerceAtLeast(0))
            if (savedZoom > 0.1f && (savedOffsetX != 0f || savedOffsetY != 0f)) {
                initialZoom = savedZoom
                initialOffsetX = savedOffsetX
                initialOffsetY = savedOffsetY
            } else {
                initialZoom = null
                initialOffsetX = null
                initialOffsetY = null
            }
            hasFittedInitialViewport = false
            if (width > 0 && height > 0) {
                applyInitialCamera()
            }
            callbacks?.onHistoryStateChanged(undoRedo.canUndo, undoRedo.canRedo)
        } else {
            val validPageIds = newPages.mapTo(HashSet()) { it.id }
            val validLayerIds = newLayers.mapTo(HashSet()) { it.id }
            strokesByPage.keys.retainAll(validPageIds)
            for (p in newPages) {
                val existing = strokesByPage[p.id]
                if (existing == null) {
                    strokesByPage[p.id] = newStrokes[p.id]?.toMutableList() ?: mutableListOf()
                } else if (validLayerIds.isNotEmpty()) {
                    existing.removeAll { it.layerId !in validLayerIds }
                }
                pageCache.invalidatePage(p.id)
            }
        }
        dryView.invalidate()
        overlayView.invalidate()
    }

    fun updateRichElements(newRichElements: Map<String, PageRichElements>) {
        richByPage.clear()
        richByPage.putAll(newRichElements)
        for (p in pages) pageCache.invalidatePage(p.id)
        dryView.invalidate()
        overlayView.invalidate()
    }

    private fun applyInitialCamera() {
        val z = initialZoom
        val ox = initialOffsetX
        val oy = initialOffsetY
        if (z != null && ox != null && oy != null) {
            viewport.setCamera(z, ox, oy)
        } else {
            viewport.fitPageWidth(initialPageIndex)
        }
        hasFittedInitialViewport = true
        notifyViewportChanged()
    }

    fun setToolState(
        toolKind: ToolKind,
        colorArgb: Int,
        brushSize: Float,
        newEraserMode: EraserMode,
        newEraseHighlighterOnly: Boolean,
        newEraserRadiusPx: Float,
        shapeKind: ShapeKind = activeShapeKind,
        annotationKind: QuoteMarkupKind = activeAnnotationKind,
        annotationColorArgb: Int = activeAnnotationColorArgb,
    ) {
        if (toolKind != ToolKind.LASSO && activeTool == ToolKind.LASSO) {
            clearSelection()
        }
        activeTool = toolKind
        activeShapeKind = shapeKind
        activeAnnotationKind = annotationKind
        activeAnnotationColorArgb = annotationColorArgb
        activeColorArgb = colorArgb
        activeBrushSize = brushSize
        eraserMode = newEraserMode
        eraseHighlighterOnly = newEraseHighlighterOnly
        eraserRadiusPx = newEraserRadiusPx
        gestureRouter.activeTool = if (readingModeEnabled) ToolKind.HAND else toolKind
    }

    fun setEditorOptions(
        darkInversion: Boolean,
        stylusOnly: Boolean,
        undoGestureEnabled: Boolean,
        readingMode: Boolean,
        freeMovingPage: Boolean,
        dragResistance: Float,
        adaptiveStrokeWidth: Boolean,
        swipeUpToAddPage: Boolean,
        showMiniMap: Boolean,
    ) {
        val needsRedraw = darkInversionEnabled != darkInversion || showMiniMapEnabled != showMiniMap
        darkInversionEnabled = darkInversion
        readingModeEnabled = readingMode
        adaptiveStrokeWidthEnabled = adaptiveStrokeWidth
        swipeUpToAddPageEnabled = swipeUpToAddPage
        showMiniMapEnabled = showMiniMap
        gestureRouter.stylusOnlyMode = stylusOnly
        gestureRouter.undoGestureEnabled = undoGestureEnabled
        gestureRouter.activeTool = if (readingMode) ToolKind.HAND else activeTool
        viewport.freeMovingPage = freeMovingPage
        viewport.dragResistance = dragResistance
        if (needsRedraw) {
            dryView.invalidate()
            overlayView.invalidate()
        }
    }

    fun setDarkInversion(enabled: Boolean) {
        if (darkInversionEnabled == enabled) return
        darkInversionEnabled = enabled
        dryView.invalidate()
    }

    fun setStylusOnly(enabled: Boolean) {
        gestureRouter.stylusOnlyMode = enabled
    }

    fun setRulerVisible(visible: Boolean) {
        if (ruler.visible == visible) return
        ruler = ruler.copy(
            visible = visible,
            centerX = if (width > 0) width * 0.5f else ruler.centerX,
            centerY = if (height > 0) height * 0.5f else ruler.centerY,
        )
        overlayView.invalidate()
    }

    fun isRulerVisible(): Boolean = ruler.visible

    fun invalidatePageVisual(pageId: String) {
        pageCache.invalidatePage(pageId)
        dryView.invalidate()
        overlayView.invalidate()
    }

    fun invalidateAllPages() {
        for (p in pages) pageCache.invalidatePage(p.id)
        dryView.invalidate()
        overlayView.invalidate()
    }

    fun jumpToPage(pageIndex: Int) {
        viewport.jumpToPage(pageIndex)
        dryView.invalidate()
        overlayView.invalidate()
        notifyViewportChanged()
    }

    fun undo() {
        val delta = undoRedo.undo(strokesByPage) ?: return
        handleMutationDelta(delta)
    }

    fun redo() {
        val delta = undoRedo.redo(strokesByPage) ?: return
        handleMutationDelta(delta)
    }

    fun deleteSelection() {
        val pageId = selectedPageId ?: return
        if (selectedIds.isEmpty()) return
        val targets = strokesByPage[pageId]?.filter { it.id in selectedIds }.orEmpty()
        if (targets.isEmpty()) return
        val delta = undoRedo.execute(CanvasCommand.DeleteStrokes(targets), strokesByPage)
        clearSelection()
        handleMutationDelta(delta)
    }

    fun recolorSelection(colorArgb: Int) {
        val pageId = selectedPageId ?: return
        if (selectedIds.isEmpty()) return
        val before = LinkedHashMap<String, Int>()
        val after = LinkedHashMap<String, Int>()
        for (s in strokesByPage[pageId].orEmpty()) {
            if (s.id in selectedIds) {
                before[s.id] = s.brushColorArgb
                after[s.id] = colorArgb
            }
        }
        if (before.isEmpty()) return
        val delta = undoRedo.execute(CanvasCommand.RecolorStrokes(pageId, before, after), strokesByPage)
        handleMutationDelta(delta)
    }

    fun clearSelection() {
        selectedPageId = null
        selectedIds = emptySet()
        lassoPageId = null
        lassoScreenPath.clear()
        lassoPagePath.clear()
        isDraggingSelection = false
        callbacks?.onSelectionChanged(0)
        overlayView.invalidate()
    }

    fun renderPageThumbnail(pageId: String, maxSidePx: Int = 256): Bitmap? {
        val page = pages.firstOrNull { it.id == pageId } ?: return null
        return renderPageBitmap(page, maxSidePx, withBackground = true, withElements = true, includeMargins = true)
    }

    fun renderPageBitmap(
        page: PageModel,
        maxSidePx: Int = 1600,
        withBackground: Boolean = true,
        withElements: Boolean = true,
        includeMargins: Boolean = true,
    ): Bitmap {
        val (pageW, pageH) = if (includeMargins) page.resolvedSizeWithMargins() else page.resolvedSize()
        val scale = (maxSidePx.toFloat() / max(pageW, pageH)).coerceAtMost(1.25f)
        val bmpW = (pageW * scale).toInt().coerceAtLeast(1)
        val bmpH = (pageH * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        val visibleIds = layers.filter { it.visible }.mapTo(LinkedHashSet()) { it.id }
        val order = layers.map { it.id }
        val pdfBmp = if (page.pdfPageIndex >= 0) pdfPageBitmapProvider?.invoke(page.pdfPageIndex) else null
        pageCache.drawPageDirect(
            canvas = canvas,
            pageW = pageW,
            pageH = pageH,
            page = page,
            strokes = strokesByPage[page.id].orEmpty(),
            richElements = richByPage[page.id] ?: PageRichElements(),
            pdfPageBitmap = pdfBmp,
            visibleLayerIds = visibleIds,
            layerOrder = order,
            darkInvert = false,
            withBackground = withBackground,
            withElements = withElements,
        )
        return bitmap
    }

    fun captureCurrentViewportBitmap(): Bitmap {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        dryView.draw(c)
        return bmp
    }

    fun capturePageRegionBitmap(pageId: String, rect: Rect2D): Bitmap? {
        val page = pages.firstOrNull { it.id == pageId } ?: return null
        val full = renderPageBitmap(page, maxSidePx = 1400)
        val (pageW, pageH) = page.resolvedSizeWithMargins()
        val sx = full.width / pageW
        val sy = full.height / pageH
        val left = (rect.left * sx).toInt().coerceIn(0, (full.width - 1).coerceAtLeast(0))
        val top = (rect.top * sy).toInt().coerceIn(0, (full.height - 1).coerceAtLeast(0))
        val cw = (rect.width * sx).toInt().coerceIn(1, (full.width - left).coerceAtLeast(1))
        val ch = (rect.height * sy).toInt().coerceIn(1, (full.height - top).coerceAtLeast(1))
        val cropped = Bitmap.createBitmap(full, left, top, cw, ch)
        full.recycle()
        return cropped
    }

    fun getCurrentPageStrokes(pageId: String): List<RawStrokeData> =
        strokesByPage[pageId]?.toList().orEmpty()

    fun getAllStrokesSnapshot(): Map<String, List<RawStrokeData>> =
        strokesByPage.mapValues { it.value.toList() }

    fun trimMemory() {
        pageCache.trimMemory()
        RichElementPainter.clearBitmapCache()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (finishedListenerAttached) {
            wetInkView.removeFinishedStrokesListener(this)
            finishedListenerAttached = false
        }
        pageCache.trimMemory()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // 1. Infinite Canvas Mini Map interaction
        if (viewport.isUnbounded && showMiniMapEnabled && handleMiniMapTouch(event)) {
            return true
        }
        // 2. Ruler & Protractor manipulation (drag body or rotate handle)
        if (ruler.visible && handleRulerTouch(event)) {
            return true
        }
        return gestureRouter.onTouchEvent(event)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean = true

    private fun handleMiniMapTouch(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (miniMapRect.contains(x, y)) {
                    draggingMiniMap = true
                    panCameraFromMiniMap(x, y)
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (draggingMiniMap) {
                    panCameraFromMiniMap(x, y)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (draggingMiniMap) {
                    draggingMiniMap = false
                    return true
                }
            }
        }
        return false
    }

    private fun panCameraFromMiniMap(sx: Float, sy: Float) {
        val bounds = computeUnboundedWorldBounds()
        val fx = ((sx - miniMapRect.left) / miniMapRect.width().coerceAtLeast(1f)).coerceIn(0f, 1f)
        val fy = ((sy - miniMapRect.top) / miniMapRect.height().coerceAtLeast(1f)).coerceIn(0f, 1f)
        val worldX = bounds.left + fx * bounds.width
        val worldY = bounds.top + fy * bounds.height
        viewport.centerOnWorldPoint(worldX, worldY)
        dryView.invalidate()
        overlayView.invalidate()
        notifyViewportChanged()
    }

    private fun handleRulerTouch(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        val rotHandle = ruler.toScreen(ruler.lengthPx * 0.42f, 0f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val distRot = hypot((x - rotHandle.x).toDouble(), (y - rotHandle.y).toDouble()).toFloat()
                if (distRot <= 44f) {
                    rotatingRulerHandle = true
                    rulerDragStartAngle = Math.toDegrees(atan2((y - ruler.centerY).toDouble(), (x - ruler.centerX).toDouble())).toFloat()
                    rulerInitialAngle = ruler.angleDeg
                    return true
                }
                if (ruler.isPointInsideBody(x, y) && ruler.snapToEdge(x, y, 22f) == null) {
                    draggingRulerBody = true
                    rulerLastTouchX = x
                    rulerLastTouchY = y
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (rotatingRulerHandle) {
                    val curAngle = Math.toDegrees(atan2((y - ruler.centerY).toDouble(), (x - ruler.centerX).toDouble())).toFloat()
                    val nextAngle = ruler.snappedAngle(rulerInitialAngle + (curAngle - rulerDragStartAngle))
                    ruler = ruler.copy(angleDeg = nextAngle)
                    overlayView.invalidate()
                    return true
                }
                if (draggingRulerBody) {
                    ruler = ruler.copy(
                        centerX = ruler.centerX + (x - rulerLastTouchX),
                        centerY = ruler.centerY + (y - rulerLastTouchY),
                    )
                    rulerLastTouchX = x
                    rulerLastTouchY = y
                    overlayView.invalidate()
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (rotatingRulerHandle || draggingRulerBody) {
                    rotatingRulerHandle = false
                    draggingRulerBody = false
                    return true
                }
            }
        }
        return false
    }

    // region GestureRouter.Listener

    override fun onPan(dx: Float, dy: Float) {
        val atBottomBefore = viewport.isAtBottomEdge()
        viewport.panBy(dx, dy)
        if (swipeUpToAddPageEnabled && !viewport.isUnbounded && atBottomBefore && dy < -4f) {
            bottomOverscrollAccum += -dy
            val now = System.currentTimeMillis()
            if (bottomOverscrollAccum > 220f && now - lastSwipeAddTriggerMs > 1200L) {
                bottomOverscrollAccum = 0f
                lastSwipeAddTriggerMs = now
                callbacks?.onSwipeUpAddPage()
            }
        } else if (dy > 4f) {
            bottomOverscrollAccum = 0f
        }
        dryView.invalidate()
        overlayView.invalidate()
        notifyViewportChanged()
    }

    override fun onZoom(scaleFactor: Float, focusX: Float, focusY: Float) {
        viewport.zoomAt(scaleFactor, focusX, focusY)
        dryView.invalidate()
        overlayView.invalidate()
        notifyViewportChanged()
    }

    override fun onUndoGesture() {
        if (!readingModeEnabled) undo()
    }

    override fun onRedoGesture() {
        if (!readingModeEnabled) redo()
    }

    override fun onSingleTap(screenX: Float, screenY: Float) {
        val pageId = viewport.findPageIdAtScreen(screenX, screenY) ?: return
        val pagePt = viewport.screenToPage(pageId, screenX, screenY) ?: return
        val effectiveTool = if (readingModeEnabled) ToolKind.STUDY_TAPE else ToolKind.HAND
        tryHandleElementTap(pageId, pagePt, effectiveTool)
    }

    override fun onToolDown(event: MotionEvent, pointerId: Int, predicted: MotionEvent?, forceEraser: Boolean) {
        if (readingModeEnabled) return
        val tool = if (forceEraser) ToolKind.ERASER else activeTool
        val idx = event.findPointerIndex(pointerId).takeIf { it >= 0 } ?: 0
        val sx = event.getX(idx)
        val sy = event.getY(idx)
        val pageId = viewport.findPageIdAtScreen(sx, sy) ?: pages.getOrNull(viewport.currentPageIndex())?.id ?: return
        val pagePt = viewport.screenToPage(pageId, sx, sy)

        // Check tap on interactive rich elements (Study Tape reveal/hide, Dual Link jump, TextBox/Table edit)
        if (pagePt != null && (tool == ToolKind.HAND || tool == ToolKind.TEXT_BOX || tool == ToolKind.STUDY_TAPE)) {
            if (tryHandleElementTap(pageId, pagePt, tool)) return
        }

        // Ruler straightedge snapping when drawing with an ink tool near the ruler edge!
        if (tool.isInkTool && ruler.visible) {
            val snapped = ruler.snapToEdge(sx, sy)
            if (snapped != null) {
                val snappedPage = viewport.screenToPage(pageId, snapped.x, snapped.y)
                if (snappedPage != null) {
                    rulerLinePageId = pageId
                    rulerLineStartPage = snappedPage
                    rulerLineEndPage = snappedPage
                    overlayView.invalidate()
                    return
                }
            }
        }

        when {
            tool.isInkTool -> {
                val transform = viewport.pageToScreenTransform(pageId) ?: return
                val page = pages.firstOrNull { it.id == pageId } ?: return
                val darkInvert = PaperStylePainter.shouldInvertForDarkMode(page.paperTheme.backgroundColorArgb, darkInversionEnabled)
                val wetColor = if (darkInvert) PaperStylePainter.invertColorPreservingHue(activeColorArgb) else activeColorArgb
                val effectiveSize = if (adaptiveStrokeWidthEnabled) {
                    (activeBrushSize / viewport.zoom.coerceIn(0.4f, 4f)).coerceIn(1.2f, 48f)
                } else {
                    activeBrushSize
                }
                val brush = BrushRegistry.createBrush(tool, wetColor, effectiveSize)
                val pageToScreenMatrix = Matrix().apply { setValues(transform.toMatrix9()) }

                val strokeId = wetInkView.startStroke(
                    event = event,
                    pointerId = pointerId,
                    brush = brush,
                    motionEventToWorldTransform = Matrix(),
                    strokeToWorldTransform = pageToScreenMatrix,
                )
                currentWetStrokeId = strokeId
                activeStrokeMeta[strokeId] = PendingStrokeMeta(
                    pageId = pageId,
                    layerId = activeLayerId.ifEmpty { layers.firstOrNull()?.id.orEmpty() },
                    brushFamilyId = BrushRegistry.brushFamilyIdFor(tool),
                    originalColorArgb = activeColorArgb,
                )
                dryView.invalidate()
            }

            tool == ToolKind.ERASER -> {
                lastEraserPageId = pageId
                lastEraserPagePoint = pagePt
                eraserCursorScreen = Point2D(sx, sy)
                pendingMaskBefore.clear()
                pendingMaskAfter.clear()
                pendingDeletedStrokes.clear()
                lastEraserPagePoint?.let { pt -> applyEraserSegment(pageId, pt, pt) }
                overlayView.invalidate()
            }

            tool == ToolKind.LASSO -> {
                val existingBox = computeSelectionScreenBounds()
                if (existingBox != null && existingBox.contains(sx, sy)) {
                    isDraggingSelection = true
                    dragStartScreen = Point2D(sx, sy)
                    dragAccumDx = 0f
                    dragAccumDy = 0f
                    dragBeforeTransforms.clear()
                    dragCurrentTransforms.clear()
                    val pid = selectedPageId
                    if (pid != null) {
                        for (s in strokesByPage[pid].orEmpty()) {
                            if (s.id in selectedIds) {
                                dragBeforeTransforms[s.id] = s.transform
                                dragCurrentTransforms[s.id] = s.transform
                            }
                        }
                    }
                } else {
                    clearSelection()
                    lassoPageId = pageId
                    lassoScreenPath.add(Point2D(sx, sy))
                    pagePt?.let { lassoPagePath.add(it) }
                    overlayView.invalidate()
                }
            }

            tool == ToolKind.TEXT_BOX -> {
                if (pagePt != null) {
                    callbacks?.onTapPlaceTextBox(pageId, pagePt.x, pagePt.y)
                }
            }

            tool == ToolKind.SHAPE || tool == ToolKind.STUDY_TAPE || tool == ToolKind.SNIP_LINK ||
                tool == ToolKind.CIRCLE_ASK || tool == ToolKind.ANNOTATION -> {
                if (pagePt != null) {
                    dragBoxPageId = pageId
                    dragBoxStartPage = pagePt
                    dragBoxEndPage = pagePt
                    overlayView.invalidate()
                }
            }
        }
    }

    override fun onToolMove(event: MotionEvent, pointerId: Int, predicted: MotionEvent?, forceEraser: Boolean) {
        if (readingModeEnabled) return
        val tool = if (forceEraser) ToolKind.ERASER else activeTool
        val idx = event.findPointerIndex(pointerId).takeIf { it >= 0 } ?: 0
        val sx = event.getX(idx)
        val sy = event.getY(idx)

        if (rulerLinePageId != null && rulerLineStartPage != null) {
            val pid = rulerLinePageId!!
            val snapped = ruler.snapToEdge(sx, sy, 220f) ?: Point2D(sx, sy)
            rulerLineEndPage = viewport.screenToPage(pid, snapped.x, snapped.y)
            overlayView.invalidate()
            return
        }

        when {
            tool.isInkTool -> {
                val strokeId = currentWetStrokeId ?: return
                wetInkView.addToStroke(event, pointerId, strokeId, predicted)
            }

            tool == ToolKind.ERASER -> {
                val pageId = lastEraserPageId ?: return
                val prev = lastEraserPagePoint ?: return
                val curr = viewport.screenToPage(pageId, sx, sy) ?: return
                eraserCursorScreen = Point2D(sx, sy)
                applyEraserSegment(pageId, prev, curr)
                lastEraserPagePoint = curr
                overlayView.invalidate()
            }

            tool == ToolKind.LASSO -> {
                if (isDraggingSelection) {
                    val start = dragStartScreen ?: return
                    val pid = selectedPageId ?: return
                    val totalDx = (sx - start.x) / viewport.zoom
                    val totalDy = (sy - start.y) / viewport.zoom
                    dragAccumDx = totalDx
                    dragAccumDy = totalDy
                    val list = strokesByPage[pid] ?: return
                    for (i in list.indices) {
                        val s = list[i]
                        val orig = dragBeforeTransforms[s.id] ?: continue
                        val updated = orig.translated(totalDx, totalDy)
                        dragCurrentTransforms[s.id] = updated
                        list[i] = s.copy(transform = updated)
                    }
                    pageCache.invalidatePage(pid)
                    dryView.invalidate()
                    overlayView.invalidate()
                } else {
                    val pid = lassoPageId ?: return
                    lassoScreenPath.add(Point2D(sx, sy))
                    viewport.screenToPage(pid, sx, sy)?.let { lassoPagePath.add(it) }
                    overlayView.invalidate()
                }
            }

            tool == ToolKind.SHAPE || tool == ToolKind.STUDY_TAPE || tool == ToolKind.SNIP_LINK ||
                tool == ToolKind.CIRCLE_ASK || tool == ToolKind.ANNOTATION -> {
                val pid = dragBoxPageId ?: return
                dragBoxEndPage = viewport.screenToPage(pid, sx, sy)
                overlayView.invalidate()
            }
        }
    }

    override fun onToolUp(event: MotionEvent, pointerId: Int, forceEraser: Boolean) {
        if (readingModeEnabled) return
        val tool = if (forceEraser) ToolKind.ERASER else activeTool

        if (rulerLinePageId != null && rulerLineStartPage != null && rulerLineEndPage != null) {
            commitRulerStroke(rulerLinePageId!!, rulerLineStartPage!!, rulerLineEndPage!!, tool)
            rulerLinePageId = null
            rulerLineStartPage = null
            rulerLineEndPage = null
            overlayView.invalidate()
            return
        }

        when {
            tool.isInkTool -> {
                val strokeId = currentWetStrokeId ?: return
                wetInkView.finishStroke(event, pointerId, strokeId)
                currentWetStrokeId = null
            }

            tool == ToolKind.ERASER -> {
                val pageId = lastEraserPageId
                if (pageId != null) {
                    if (pendingMaskAfter.isNotEmpty()) {
                        val delta = undoRedo.execute(
                            CanvasCommand.UpdateStrokeMasks(
                                pageId = pageId,
                                before = LinkedHashMap(pendingMaskBefore),
                                after = LinkedHashMap(pendingMaskAfter),
                            ),
                            strokesByPage,
                        )
                        handleMutationDelta(delta)
                    } else if (pendingDeletedStrokes.isNotEmpty()) {
                        val delta = undoRedo.execute(
                            CanvasCommand.DeleteStrokes(pendingDeletedStrokes.toList()),
                            strokesByPage,
                        )
                        handleMutationDelta(delta)
                    }
                }
                pendingMaskBefore.clear()
                pendingMaskAfter.clear()
                pendingDeletedStrokes.clear()
                lastEraserPageId = null
                lastEraserPagePoint = null
                eraserCursorScreen = null
                overlayView.invalidate()
            }

            tool == ToolKind.LASSO -> {
                if (isDraggingSelection) {
                    val pid = selectedPageId
                    if (pid != null && (abs(dragAccumDx) > 0.5f || abs(dragAccumDy) > 0.5f)) {
                        val delta = undoRedo.execute(
                            CanvasCommand.TransformStrokes(
                                pageId = pid,
                                before = LinkedHashMap(dragBeforeTransforms),
                                after = LinkedHashMap(dragCurrentTransforms),
                            ),
                            strokesByPage,
                        )
                        callbacks?.onStrokesChanged(delta)
                        callbacks?.onHistoryStateChanged(undoRedo.canUndo, undoRedo.canRedo)
                    }
                    isDraggingSelection = false
                    dragStartScreen = null
                } else {
                    val pid = lassoPageId
                    if (pid != null && lassoPagePath.size >= 3) {
                        val visibleLayerIds = layers.filter { it.visible }.mapTo(HashSet()) { it.id }
                        val candidates = strokesByPage[pid].orEmpty().filter { it.layerId in visibleLayerIds }
                        val hit = LassoHitTester.findSelectedStrokeIds(candidates, lassoPagePath)
                        selectedPageId = if (hit.isNotEmpty()) pid else null
                        selectedIds = hit
                        callbacks?.onSelectionChanged(hit.size)
                    }
                    lassoPageId = null
                    lassoScreenPath.clear()
                    lassoPagePath.clear()
                    overlayView.invalidate()
                }
            }

            tool == ToolKind.SHAPE || tool == ToolKind.STUDY_TAPE -> {
                val pid = dragBoxPageId
                val start = dragBoxStartPage
                val end = dragBoxEndPage
                if (pid != null && start != null && end != null && hypot((end.x - start.x).toDouble(), (end.y - start.y).toDouble()) > 12.0) {
                    val kind = if (tool == ToolKind.STUDY_TAPE) ShapeKind.STUDY_TAPE else activeShapeKind
                    val shape = ShapeItem(
                        id = UUID.randomUUID().toString(),
                        pageId = pid,
                        layerId = activeLayerId.ifEmpty { layers.firstOrNull()?.id.orEmpty() },
                        kind = kind,
                        startX = start.x,
                        startY = start.y,
                        endX = end.x,
                        endY = end.y,
                        strokeColorArgb = activeColorArgb,
                        fillColorArgb = if (kind == ShapeKind.STUDY_TAPE) 0xF0FFCA28.toInt() else 0x00000000,
                        strokeWidth = activeBrushSize,
                        createdAt = System.currentTimeMillis(),
                    )
                    callbacks?.onShapeCreated(shape)
                }
                clearDragBox()
            }

            tool == ToolKind.ANNOTATION -> {
                val pid = dragBoxPageId
                val start = dragBoxStartPage
                val end = dragBoxEndPage
                if (pid != null && start != null && end != null) {
                    val rect = Rect2D(
                        min(start.x, end.x),
                        min(start.y, end.y),
                        max(start.x, end.x),
                        max(start.y, end.y).coerceAtLeast(min(start.y, end.y) + 22f),
                    )
                    if (rect.width > 12f) {
                        val quote = QuoteMarkupItem(
                            id = UUID.randomUUID().toString(),
                            pageId = pid,
                            kind = activeAnnotationKind,
                            colorArgb = activeAnnotationColorArgb,
                            rects = listOf(rect),
                            quotedText = "",
                            createdAt = System.currentTimeMillis(),
                        )
                        callbacks?.onAnnotationCreated(quote)
                    }
                }
                clearDragBox()
            }

            tool == ToolKind.SNIP_LINK || tool == ToolKind.CIRCLE_ASK -> {
                val pid = dragBoxPageId
                val start = dragBoxStartPage
                val end = dragBoxEndPage
                if (pid != null && start != null && end != null) {
                    val rect = Rect2D(
                        min(start.x, end.x),
                        min(start.y, end.y),
                        max(start.x, end.x),
                        max(start.y, end.y),
                    )
                    if (rect.width > 20f && rect.height > 20f) {
                        val crop = capturePageRegionBitmap(pid, rect)
                        callbacks?.onRegionSnipped(pid, rect, crop, isCircleToAsk = tool == ToolKind.CIRCLE_ASK)
                    }
                }
                clearDragBox()
            }
        }
    }

    override fun onToolCancel(pointerId: Int) {
        val strokeId = currentWetStrokeId
        if (strokeId != null) {
            wetInkView.cancelStroke(strokeId)
            activeStrokeMeta.remove(strokeId)
            currentWetStrokeId = null
        }
        // Rollback uncommitted lasso drag mutations
        if (isDraggingSelection) {
            val pid = selectedPageId
            if (pid != null && dragBeforeTransforms.isNotEmpty()) {
                val list = strokesByPage[pid]
                if (list != null) {
                    for (i in list.indices) {
                        val orig = dragBeforeTransforms[list[i].id] ?: continue
                        list[i] = list[i].copy(transform = orig)
                    }
                    pageCache.invalidatePage(pid)
                    dryView.invalidate()
                }
            }
            dragBeforeTransforms.clear()
            dragCurrentTransforms.clear()
            isDraggingSelection = false
            dragStartScreen = null
        }
        // Rollback uncommitted eraser mutations
        val eraserPid = lastEraserPageId
        if (eraserPid != null && (pendingMaskBefore.isNotEmpty() || pendingDeletedStrokes.isNotEmpty())) {
            val list = strokesByPage[eraserPid]
            if (list != null) {
                for (i in list.indices) {
                    val before = pendingMaskBefore[list[i].id] ?: continue
                    list[i] = list[i].copy(masks = before)
                    pageCache.invalidateStroke(list[i].id)
                }
                for (deleted in pendingDeletedStrokes) {
                    if (list.none { it.id == deleted.id }) list.add(deleted)
                }
                pageCache.invalidatePage(eraserPid)
                dryView.invalidate()
            }
            pendingMaskBefore.clear()
            pendingMaskAfter.clear()
            pendingDeletedStrokes.clear()
            lastEraserPageId = null
            lastEraserPagePoint = null
        }
        rulerLinePageId = null
        rulerLineStartPage = null
        rulerLineEndPage = null
        clearDragBox()
        eraserCursorScreen = null
        lassoScreenPath.clear()
        lassoPagePath.clear()
        overlayView.invalidate()
    }

    // endregion

    private fun commitRulerStroke(pageId: String, start: Point2D, end: Point2D, tool: ToolKind) {
        val dist = hypot((end.x - start.x).toDouble(), (end.y - start.y).toDouble()).toFloat()
        if (dist < 4f) return
        val steps = (dist / 12f).toInt().coerceIn(4, 80)
        val pts = ArrayList<StrokeSamplePoint>(steps + 1)
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            pts.add(
                StrokeSamplePoint(
                    x = start.x + (end.x - start.x) * t,
                    y = start.y + (end.y - start.y) * t,
                    elapsedTimeMs = (i * 4L),
                    pressure = 0.6f,
                ),
            )
        }
        val raw = RawStrokeData(
            id = UUID.randomUUID().toString(),
            pageId = pageId,
            layerId = activeLayerId.ifEmpty { layers.firstOrNull()?.id.orEmpty() },
            creationTimeMs = System.currentTimeMillis(),
            brushFamilyId = BrushRegistry.brushFamilyIdFor(tool),
            brushSize = activeBrushSize,
            brushColorArgb = activeColorArgb,
            points = pts,
        )
        val delta = undoRedo.execute(CanvasCommand.AddStroke(raw), strokesByPage)
        handleMutationDelta(delta)
    }

    private fun tryHandleElementTap(pageId: String, pt: Point2D, tool: ToolKind): Boolean {
        val rich = richByPage[pageId] ?: return false
        // 1. Check Dual Links
        for (link in rich.dualLinks.asReversed()) {
            if (pt.x in link.targetX..(link.targetX + link.targetWidth) &&
                pt.y in link.targetY..(link.targetY + link.targetHeight)
            ) {
                callbacks?.onDualLinkTapped(link)
                return true
            }
        }
        // 2. Check Study Tape toggle
        for (shape in rich.shapes.asReversed()) {
            if (shape.kind == ShapeKind.STUDY_TAPE) {
                val left = min(shape.startX, shape.endX)
                val right = max(shape.startX, shape.endX)
                val top = min(shape.startY, shape.endY)
                val bottom = max(shape.startY, shape.endY)
                if (pt.x in left..right && pt.y in top..bottom) {
                    callbacks?.onStudyTapeToggled(shape.copy(tapeRevealed = !shape.tapeRevealed))
                    return true
                }
            }
        }
        // 3. Check TextBox edit
        if (tool == ToolKind.TEXT_BOX || tool == ToolKind.HAND) {
            for (tb in rich.textBoxes.asReversed()) {
                if (pt.x in tb.x..(tb.x + tb.width) && pt.y in tb.y..(tb.y + tb.height)) {
                    callbacks?.onTextBoxTapped(tb)
                    return true
                }
            }
            for (table in rich.tables.asReversed()) {
                if (pt.x in table.x..(table.x + table.width) && pt.y in table.y..(table.y + table.height)) {
                    callbacks?.onTableTapped(table)
                    return true
                }
            }
        }
        return false
    }

    private fun clearDragBox() {
        dragBoxPageId = null
        dragBoxStartPage = null
        dragBoxEndPage = null
        overlayView.invalidate()
    }

    @UiThread
    override fun onStrokesFinished(strokes: Map<InProgressStrokeId, Stroke>) {
        val pageIdsToRefresh = HashSet<String>()
        for ((strokeId, inkStroke) in strokes) {
            val meta = activeStrokeMeta.remove(strokeId) ?: continue
            val raw = InkStrokeAdapter.toRawStrokeData(
                stroke = inkStroke,
                pageId = meta.pageId,
                layerId = meta.layerId,
                brushFamilyId = meta.brushFamilyId,
            ).copy(brushColorArgb = meta.originalColorArgb)
            val delta = undoRedo.execute(CanvasCommand.AddStroke(raw), strokesByPage)
            pageIdsToRefresh.addAll(delta.affectedPageIds)
            callbacks?.onStrokesChanged(delta)
        }
        wetInkView.removeFinishedStrokes(strokes.keys)
        for (pid in pageIdsToRefresh) {
            pageCache.invalidatePage(pid)
        }
        dryView.invalidate()
        callbacks?.onHistoryStateChanged(undoRedo.canUndo, undoRedo.canRedo)
    }

    private fun applyEraserSegment(pageId: String, p0: Point2D, p1: Point2D) {
        val list = strokesByPage[pageId] ?: return
        val visibleLayers = layers.filter { it.visible }.mapTo(HashSet()) { it.id }
        val pageRadius = (eraserRadiusPx / viewport.zoom).coerceAtLeast(4f)
        var changed = false

        if (eraserMode == EraserMode.PIXEL) {
            for (i in list.indices) {
                val s = list[i]
                if (s.layerId !in visibleLayers) continue
                if (eraseHighlighterOnly && !s.isHighlighter()) continue
                val updatedMasks = StrokeMaskEngine.eraseWithCapsule(s, p0, p1, pageRadius) ?: continue
                pendingMaskBefore.putIfAbsent(s.id, s.masks)
                pendingMaskAfter[s.id] = updatedMasks
                list[i] = s.copy(masks = updatedMasks)
                pageCache.invalidateStroke(s.id)
                changed = true
            }
        } else {
            val iter = list.iterator()
            while (iter.hasNext()) {
                val s = iter.next()
                if (s.layerId !in visibleLayers) continue
                if (eraseHighlighterOnly && !s.isHighlighter()) continue
                if (StrokeMaskEngine.hitTestWholeStroke(s, p0, p1, pageRadius)) {
                    pendingDeletedStrokes.add(s)
                    iter.remove()
                    changed = true
                }
            }
        }
        if (changed) {
            pageCache.invalidatePage(pageId)
            dryView.invalidate()
        }
    }

    private fun handleMutationDelta(delta: MutationDelta) {
        for (s in delta.upserted) pageCache.invalidateStroke(s.id)
        for (id in delta.deletedIds) pageCache.invalidateStroke(id)
        for (pid in delta.affectedPageIds) pageCache.invalidatePage(pid)
        dryView.invalidate()
        overlayView.invalidate()
        callbacks?.onStrokesChanged(delta)
        callbacks?.onHistoryStateChanged(undoRedo.canUndo, undoRedo.canRedo)
    }

    private fun computeSelectionScreenBounds(): RectF? {
        val pid = selectedPageId ?: return null
        if (selectedIds.isEmpty()) return null
        val transform = viewport.pageToScreenTransform(pid) ?: return null
        var union: Rect2D? = null
        for (s in strokesByPage[pid].orEmpty()) {
            if (s.id in selectedIds) {
                val b = s.computeWorldBounds()
                union = union?.union(b) ?: b
            }
        }
        val box = union ?: return null
        val screenBox = transform.mapBoundingBox(box).expanded(12f)
        return RectF(screenBox.left, screenBox.top, screenBox.right, screenBox.bottom)
    }

    private fun computeUnboundedWorldBounds(): Rect2D {
        var bounds = Rect2D(-400f, -400f, 2400f, 2400f)
        val pid = pages.firstOrNull()?.id ?: return bounds
        for (s in strokesByPage[pid].orEmpty()) {
            bounds = bounds.union(s.computeWorldBounds().expanded(300f))
        }
        val vis = viewport.visibleWorldRect()
        return bounds.union(vis.expanded(200f))
    }

    private fun notifyViewportChanged() {
        val idx = viewport.currentPageIndex()
        if (idx != lastReportedPageIndex) {
            lastReportedPageIndex = idx
            callbacks?.onCurrentPageChanged(idx)
        }
        callbacks?.onViewportChanged(idx, viewport.zoom, viewport.offsetX, viewport.offsetY)
    }

    private inner class DryCanvasView(context: Context) : View(context) {
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x22000000
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x33000000
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (pages.isEmpty()) return
            val visibleRange = viewport.visiblePageIndices()
            val visibleLayerIds = layers.filter { it.visible }.mapTo(LinkedHashSet()) { it.id }
            val layerOrder = layers.map { it.id }
            var layerMask = 0L
            layers.forEachIndexed { idx, layer ->
                if (layer.visible && idx < 63) layerMask = layerMask or (1L shl idx)
            }

            for (idx in visibleRange) {
                val page = pages.getOrNull(idx) ?: continue
                val frame = viewport.getPageWorldFrame(page.id) ?: continue
                val topLeft = viewport.worldToScreen(frame.left, frame.top)
                val screenW = frame.width * viewport.zoom
                val screenH = frame.height * viewport.zoom

                if (!viewport.isUnbounded) {
                    canvas.drawRect(
                        topLeft.x + 3f,
                        topLeft.y + 4f,
                        topLeft.x + screenW + 3f,
                        topLeft.y + screenH + 4f,
                        shadowPaint,
                    )
                }

                val darkInvert = PaperStylePainter.shouldInvertForDarkMode(
                    page.paperTheme.backgroundColorArgb,
                    darkInversionEnabled,
                )
                val pdfBmp = if (page.pdfPageIndex >= 0) pdfPageBitmapProvider?.invoke(page.pdfPageIndex) else null
                pageCache.drawPage(
                    canvas = canvas,
                    page = page,
                    strokes = strokesByPage[page.id].orEmpty(),
                    richElements = richByPage[page.id] ?: PageRichElements(),
                    pdfPageBitmap = pdfBmp,
                    visibleLayerIds = visibleLayerIds,
                    layerOrder = layerOrder,
                    layerVisibilityMask = layerMask,
                    screenOffsetX = topLeft.x,
                    screenOffsetY = topLeft.y,
                    currentZoom = viewport.zoom,
                    darkInvert = darkInvert,
                )

                if (!viewport.isUnbounded) {
                    canvas.drawRect(topLeft.x, topLeft.y, topLeft.x + screenW, topLeft.y + screenH, borderPaint)
                }
            }
        }
    }

    private inner class SelectionOverlayView(context: Context) : View(context) {
        private val lassoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1976D2.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 3f
            pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
        }
        private val lassoFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x221976D2
            style = Paint.Style.FILL
        }
        private val selectionRectPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1976D2.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
        }
        private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x99333333.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        private val rulerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xDCECF3FC.toInt()
            style = Paint.Style.FILL
        }
        private val rulerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1976D2.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        private val rulerTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF2C3E50.toInt()
            strokeWidth = 1.8f
            textSize = 20f
            textAlign = Paint.Align.CENTER
        }
        private val pathScratch = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            // Lasso path
            if (lassoScreenPath.size >= 2) {
                pathScratch.reset()
                pathScratch.moveTo(lassoScreenPath[0].x, lassoScreenPath[0].y)
                for (i in 1 until lassoScreenPath.size) {
                    pathScratch.lineTo(lassoScreenPath[i].x, lassoScreenPath[i].y)
                }
                pathScratch.close()
                canvas.drawPath(pathScratch, lassoFillPaint)
                canvas.drawPath(pathScratch, lassoPaint)
            }
            computeSelectionScreenBounds()?.let { box ->
                canvas.drawRoundRect(box, 10f, 10f, selectionRectPaint)
            }
            eraserCursorScreen?.let { pt ->
                canvas.drawCircle(pt.x, pt.y, eraserRadiusPx, eraserPaint)
            }

            // Ruler straightedge preview line
            if (rulerLinePageId != null && rulerLineStartPage != null && rulerLineEndPage != null) {
                val tr = viewport.pageToScreenTransform(rulerLinePageId!!)
                if (tr != null) {
                    val p0 = tr.mapPoint(rulerLineStartPage!!.x, rulerLineStartPage!!.y)
                    val p1 = tr.mapPoint(rulerLineEndPage!!.x, rulerLineEndPage!!.y)
                    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = activeColorArgb
                        strokeWidth = activeBrushSize * viewport.zoom
                        strokeCap = Paint.Cap.ROUND
                    }
                    canvas.drawLine(p0.x, p0.y, p1.x, p1.y, linePaint)
                }
            }

            // Shape / Snip / Circle-to-Ask / Annotation drag preview
            if (dragBoxPageId != null && dragBoxStartPage != null && dragBoxEndPage != null) {
                val tr = viewport.pageToScreenTransform(dragBoxPageId!!)
                if (tr != null) {
                    val s = tr.mapPoint(dragBoxStartPage!!.x, dragBoxStartPage!!.y)
                    val e = tr.mapPoint(dragBoxEndPage!!.x, dragBoxEndPage!!.y)
                    val rect = RectF(min(s.x, e.x), min(s.y, e.y), max(s.x, e.x), max(s.y, e.y))
                    when (activeTool) {
                        ToolKind.CIRCLE_ASK -> {
                            val aiFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x267B1FA2 }
                            val aiBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = 0xFF7B1FA2.toInt()
                                style = Paint.Style.STROKE
                                strokeWidth = 3.5f
                                pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
                            }
                            canvas.drawRoundRect(rect, 18f, 18f, aiFill)
                            canvas.drawRoundRect(rect, 18f, 18f, aiBorder)
                        }
                        ToolKind.SNIP_LINK -> {
                            canvas.drawRoundRect(rect, 10f, 10f, lassoFillPaint)
                            canvas.drawRoundRect(rect, 10f, 10f, lassoPaint)
                        }
                        ToolKind.ANNOTATION -> {
                            val hl = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = (activeAnnotationColorArgb and 0x00FFFFFF) or 0x55000000
                            }
                            canvas.drawRoundRect(rect, 6f, 6f, hl)
                        }
                        ToolKind.STUDY_TAPE -> {
                            val tape = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFCA28.toInt() }
                            canvas.drawRoundRect(rect, 8f, 8f, tape)
                        }
                        ToolKind.SHAPE -> {
                            val preview = ShapeItem(
                                id = "preview",
                                pageId = dragBoxPageId!!,
                                layerId = activeLayerId,
                                kind = activeShapeKind,
                                startX = s.x,
                                startY = s.y,
                                endX = e.x,
                                endY = e.y,
                                strokeColorArgb = activeColorArgb,
                                strokeWidth = activeBrushSize * viewport.zoom,
                            )
                            RichElementPainter.drawShape(canvas, preview, false)
                        }
                        else -> Unit
                    }
                }
            }

            // On-screen Ruler & Protractor
            if (ruler.visible) {
                drawRulerAndProtractor(canvas)
            }

            // Infinite Canvas Mini Map
            if (viewport.isUnbounded && showMiniMapEnabled && width > 240 && height > 280) {
                drawMiniMap(canvas)
            }
        }

        private fun drawRulerAndProtractor(canvas: Canvas) {
            canvas.save()
            canvas.translate(ruler.centerX, ruler.centerY)
            canvas.rotate(ruler.angleDeg)
            val halfL = ruler.lengthPx * 0.5f
            val halfT = ruler.thicknessPx * 0.5f
            val rect = RectF(-halfL, -halfT, halfL, halfT)
            canvas.drawRoundRect(rect, 12f, 12f, rulerBgPaint)
            canvas.drawRoundRect(rect, 12f, 12f, rulerBorderPaint)

            // Millimeter/centimeter graduation ticks along top and bottom edge
            var x = -halfL + 20f
            var tickIdx = 0
            while (x <= halfL - 20f) {
                val len = if (tickIdx % 5 == 0) 20f else 10f
                canvas.drawLine(x, -halfT, x, -halfT + len, rulerTickPaint)
                canvas.drawLine(x, halfT, x, halfT - len, rulerTickPaint)
                x += 16f
                tickIdx++
            }

            // Protractor center circle & live angle degree indicator
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1976D2.toInt() }
            canvas.drawCircle(0f, 0f, 30f, badgePaint)
            val degPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 20f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("${ruler.normalizedAngleDeg()}°", 0f, 7f, degPaint)

            // Rotation handle on right end
            val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0D47A1.toInt() }
            canvas.drawCircle(ruler.lengthPx * 0.42f, 0f, 18f, handlePaint)
            canvas.drawText("↻", ruler.lengthPx * 0.42f, 7f, degPaint)
            canvas.restore()
        }

        private fun drawMiniMap(canvas: Canvas) {
            val bounds = computeUnboundedWorldBounds()
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xDDF4F7FB.toInt() }
            val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF607D8B.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }
            canvas.drawRoundRect(miniMapRect, 12f, 12f, bg)
            canvas.drawRoundRect(miniMapRect, 12f, 12f, border)

            val scaleX = miniMapRect.width() / bounds.width.coerceAtLeast(1f)
            val scaleY = miniMapRect.height() / bounds.height.coerceAtLeast(1f)

            // Draw stroke footprints in minimap
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF455A64.toInt()
                strokeWidth = 2f
            }
            val pid = pages.firstOrNull()?.id
            if (pid != null) {
                for (s in strokesByPage[pid].orEmpty()) {
                    val b = s.computeWorldBounds()
                    val mx = miniMapRect.left + (b.centerX - bounds.left) * scaleX
                    val my = miniMapRect.top + (b.centerY - bounds.top) * scaleY
                    canvas.drawCircle(mx, my, 2.5f, dotPaint)
                }
            }

            // Draw active viewport rectangle
            val vis = viewport.visibleWorldRect()
            val vr = RectF(
                miniMapRect.left + (vis.left - bounds.left) * scaleX,
                miniMapRect.top + (vis.top - bounds.top) * scaleY,
                miniMapRect.left + (vis.right - bounds.left) * scaleX,
                miniMapRect.top + (vis.bottom - bounds.top) * scaleY,
            )
            val vpPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF1976D2.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            }
            val vpFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x261976D2 }
            canvas.drawRect(vr, vpFill)
            canvas.drawRect(vr, vpPaint)
        }
    }
}
