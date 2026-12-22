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
import com.fossnotes.core.model.HighlighterTipStyle
import com.fossnotes.core.model.LassoMode
import com.fossnotes.core.model.PageLayer
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.core.model.PencilMode
import com.fossnotes.core.model.Point2D
import com.fossnotes.core.model.QuoteMarkupItem
import com.fossnotes.core.model.QuoteMarkupKind
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.Rect2D
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.StrokeLineStyle
import com.fossnotes.core.model.StrokeMask
import com.fossnotes.core.model.StrokeSamplePoint
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextBoxItem
import com.fossnotes.core.model.ToolKind
import com.fossnotes.engine.ink.BrushRegistry
import com.fossnotes.engine.ink.InkStrokeAdapter
import com.fossnotes.engine.ink.LassoHitTester
import com.fossnotes.engine.ink.ShapeRecognizer
import com.fossnotes.engine.ink.StrokeMaskEngine
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class SelectedRichKind {
    TEXT_BOX,
    TABLE,
    SHAPE,
}

/**
 * Modular FossNotes canvas view host stacking:
 *  1) DryCanvasView — GPU RenderNode cached paper, PDF background, rich elements & committed ink
 *  2) InProgressStrokesView — Jetpack Ink front-buffer wet ink
 *  3) SelectionOverlayView — Lasso, Eraser ring, Shape/Snip/Annotation previews, Rich element resize handles, Ruler+Protractor, Mini Map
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
        fun onTextBoxUpdated(item: TextBoxItem) {}
        fun onTableTapped(item: TableItem) {}
        fun onTableUpdated(item: TableItem) {}
        fun onRichElementSelected(kind: SelectedRichKind?, pageId: String?, elementId: String?, screenBounds: RectF?) {}
        fun onDualLinkTapped(item: DualLinkItem) {}
        fun onAnnotationCreated(quote: QuoteMarkupItem) {}
        fun onDeleteShape(shapeId: String) {}
        fun onDeleteQuote(quoteId: String) {}
        fun onRegionSnipped(pageId: String, pageRect: Rect2D, croppedBitmap: Bitmap?, isCircleToAsk: Boolean) {}
    }

    var callbacks: Callbacks? = null
    var pdfPageBitmapProvider: ((Int) -> Bitmap?)? = null

    val viewport = ViewportController()
    val pageCache = RenderNodePageCache(maxEntries = 32)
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
    private var eraserMode: EraserMode = EraserMode.STROKE
    private var eraseHighlighterOnly: Boolean = false
    private var eraseTapeOnly: Boolean = false
    private var eraserRadiusPx: Float = 28f
    private var holdToEraseEnabled: Boolean = false
    private var holdToEraseSensitivity: Float = 0.5f
    private var scribbleToEraseEnabled: Boolean = false
    private var strokeLineStyle: StrokeLineStyle = StrokeLineStyle.SOLID
    private var strokeStability: Float = 0.5f
    private var pencilMode: PencilMode = PencilMode.PENCIL
    private var highlighterTipStyle: HighlighterTipStyle = HighlighterTipStyle.FLAT
    private var highlighterStraightLine: Boolean = false
    private var autoShapeRecognition: Boolean = false
    private var lassoMode: LassoMode = LassoMode.FREE
    private var lassoIncludeShapes: Boolean = true
    private var lassoIncludeTextBoxes: Boolean = true
    private var lassoIncludeImages: Boolean = true
    private var shapeLineStyle: StrokeLineStyle = StrokeLineStyle.SOLID
    private var shapeFillEnabled: Boolean = false
    private var shapeStrokeWidth: Float = 2.5f
    private var darkInversionEnabled: Boolean = false
    private var readingModeEnabled: Boolean = false
    private var adaptiveStrokeWidthEnabled: Boolean = false
    private var swipeUpToAddPageEnabled: Boolean = true
    private var showMiniMapEnabled: Boolean = true

    // Selected rich element (TextBox / Table) direct manipulation state
    private var selectedRichKind: SelectedRichKind? = null
    private var selectedRichPageId: String? = null
    private var selectedRichId: String? = null
    private var richDragMode: Int = 0 // 0=none, 1=move, 2..9=8 resize handles (TL,T,TR,R,BR,B,BL,L)
    private var richDragStartScreen: Point2D? = null
    private var richDragOrigRect: Rect2D? = null
    private var richDragMoved: Boolean = false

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

    // Hold-to-Erase gesture state (while using ink tool)
    private var holdEraseActive: Boolean = false
    private var holdStartScreen: Point2D? = null
    private var holdEraseRunnable: Runnable? = null

    // Shape / Snip / Circle-to-Ask / Annotation drag state
    private var dragBoxPageId: String? = null
    private var dragBoxStartPage: Point2D? = null
    private var dragBoxEndPage: Point2D? = null

    // Eraser gesture state (supports multi-page erasing & area selection eraser)
    private var lastEraserPageId: String? = null
    private var lastEraserPagePoint: Point2D? = null
    private var eraserCursorScreen: Point2D? = null
    private var eraserSelectionPageId: String? = null
    private var eraserSelectionStartPage: Point2D? = null
    private var eraserSelectionEndPage: Point2D? = null
    private val pendingMaskBeforeByPage = LinkedHashMap<String, LinkedHashMap<String, List<StrokeMask>>>()
    private val pendingMaskAfterByPage = LinkedHashMap<String, LinkedHashMap<String, List<StrokeMask>>>()
    private val pendingDeletedStrokes = ArrayList<RawStrokeData>()
    private val pendingDeletedShapeIds = LinkedHashSet<String>()
    private val pendingDeletedQuoteIds = LinkedHashSet<String>()

    // Lasso gesture state
    private var lassoPageId: String? = null
    private val lassoScreenPath = ArrayList<Point2D>()
    private val lassoPagePath = ArrayList<Point2D>()
    private var lassoRectStartPage: Point2D? = null
    private var lassoRectEndPage: Point2D? = null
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
        val toolKind: ToolKind,
    )

    init {
        BrushRegistry.init(context)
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
        val prevPages = pages
        val prevLayers = layers
        val prevRichByPage = HashMap(richByPage)

        pages = newPages
        layers = newLayers
        activeLayerId = newActiveLayerId
        if (isNewNote || prevPages != newPages || viewport.isUnbounded != unbounded) {
            viewport.setPages(newPages, unbounded)
        }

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
            dryView.invalidate()
            overlayView.invalidate()
        } else {
            val validPageIds = newPages.mapTo(HashSet()) { it.id }
            val validLayerIds = newLayers.mapTo(HashSet()) { it.id }
            val prevPageMap = prevPages.associateBy { it.id }
            val layersChanged = prevLayers != newLayers
            var anyInvalidated = false

            strokesByPage.keys.retainAll(validPageIds)
            for (p in newPages) {
                val existing = strokesByPage[p.id]
                var pageChanged = layersChanged || prevPageMap[p.id] != p || prevRichByPage[p.id] != richByPage[p.id]
                if (existing == null) {
                    strokesByPage[p.id] = newStrokes[p.id]?.toMutableList() ?: mutableListOf()
                    pageChanged = true
                } else if (validLayerIds.isNotEmpty()) {
                    val removed = existing.removeAll { it.layerId.isNotEmpty() && it.layerId !in validLayerIds }
                    if (removed) pageChanged = true
                }
                if (pageChanged) {
                    pageCache.invalidatePage(p.id)
                    anyInvalidated = true
                }
            }
            if (anyInvalidated) {
                dryView.invalidate()
                overlayView.invalidate()
            }
        }
    }

    fun updateRichElements(newRichElements: Map<String, PageRichElements>) {
        val prev = HashMap(richByPage)
        richByPage.clear()
        richByPage.putAll(newRichElements)
        for (p in pages) {
            if (prev[p.id] != richByPage[p.id]) {
                pageCache.invalidatePage(p.id)
            }
        }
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
        newEraseTapeOnly: Boolean = eraseTapeOnly,
        newHoldToErase: Boolean = holdToEraseEnabled,
        newHoldToEraseSensitivity: Float = holdToEraseSensitivity,
        newScribbleToErase: Boolean = scribbleToEraseEnabled,
        newStrokeLineStyle: StrokeLineStyle = strokeLineStyle,
        newStrokeStability: Float = strokeStability,
        newPencilMode: PencilMode = pencilMode,
        newHighlighterTipStyle: HighlighterTipStyle = highlighterTipStyle,
        newHighlighterStraightLine: Boolean = highlighterStraightLine,
        newAutoShapeRecognition: Boolean = autoShapeRecognition,
        newLassoMode: LassoMode = lassoMode,
        newLassoIncludeShapes: Boolean = lassoIncludeShapes,
        newLassoIncludeTextBoxes: Boolean = lassoIncludeTextBoxes,
        newLassoIncludeImages: Boolean = lassoIncludeImages,
        newShapeLineStyle: StrokeLineStyle = shapeLineStyle,
        newShapeFillEnabled: Boolean = shapeFillEnabled,
        newShapeStrokeWidth: Float = shapeStrokeWidth,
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
        eraseTapeOnly = newEraseTapeOnly
        eraserRadiusPx = newEraserRadiusPx
        holdToEraseEnabled = newHoldToErase
        holdToEraseSensitivity = newHoldToEraseSensitivity
        scribbleToEraseEnabled = newScribbleToErase
        strokeLineStyle = newStrokeLineStyle
        strokeStability = newStrokeStability
        pencilMode = newPencilMode
        highlighterTipStyle = newHighlighterTipStyle
        highlighterStraightLine = newHighlighterStraightLine
        autoShapeRecognition = newAutoShapeRecognition
        lassoMode = newLassoMode
        lassoIncludeShapes = newLassoIncludeShapes
        lassoIncludeTextBoxes = newLassoIncludeTextBoxes
        lassoIncludeImages = newLassoIncludeImages
        shapeLineStyle = newShapeLineStyle
        shapeFillEnabled = newShapeFillEnabled
        shapeStrokeWidth = newShapeStrokeWidth
        gestureRouter.activeTool = if (readingModeEnabled) ToolKind.HAND else toolKind
    }

    fun selectRichElement(kind: SelectedRichKind?, pageId: String?, elementId: String?) {
        selectedRichKind = kind
        selectedRichPageId = pageId
        selectedRichId = elementId
        overlayView.invalidate()
        callbacks?.onRichElementSelected(kind, pageId, elementId, getSelectedRichScreenBounds())
    }

    fun getSelectedRichScreenBounds(): RectF? {
        val kind = selectedRichKind ?: return null
        val pid = selectedRichPageId ?: return null
        val id = selectedRichId ?: return null
        val rich = richByPage[pid] ?: return null
        val tr = viewport.pageToScreenTransform(pid) ?: return null
        val pageRect = when (kind) {
            SelectedRichKind.TEXT_BOX -> rich.textBoxes.firstOrNull { it.id == id }
                ?.let { Rect2D(it.x, it.y, it.x + it.width, it.y + it.height) }
            SelectedRichKind.TABLE -> rich.tables.firstOrNull { it.id == id }
                ?.let { Rect2D(it.x, it.y, it.x + it.width, it.y + it.height) }
            SelectedRichKind.SHAPE -> rich.shapes.firstOrNull { it.id == id }
                ?.let { Rect2D(min(it.startX, it.endX), min(it.startY, it.endY), max(it.startX, it.endX), max(it.startY, it.endY)) }
        } ?: return null
        val sb = tr.mapBoundingBox(pageRect)
        return RectF(sb.left, sb.top, sb.right, sb.bottom)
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

    fun invalidateDryView() {
        dryView.invalidate()
    }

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

    fun clearPageStrokes(pageId: String) {
        val existing = strokesByPage[pageId]?.toList().orEmpty()
        if (existing.isNotEmpty()) {
            val delta = undoRedo.execute(CanvasCommand.DeleteStrokes(existing), strokesByPage)
            handleMutationDelta(delta)
        } else {
            pageCache.invalidatePage(pageId)
            dryView.invalidate()
        }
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
        // 3. Direct move / 8-handle resize of a selected Text Box or Table
        if (!readingModeEnabled && selectedRichKind != null && handleSelectedRichTouch(event)) {
            return true
        }
        return gestureRouter.onTouchEvent(event)
    }

    private fun handleSelectedRichTouch(event: MotionEvent): Boolean {
        val kind = selectedRichKind ?: return false
        val pid = selectedRichPageId ?: return false
        val id = selectedRichId ?: return false
        val rich = richByPage[pid] ?: return false
        val box = getSelectedRichScreenBounds() ?: return false
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val handleHitRadius = 22f * density

        val isLocked = when (kind) {
            SelectedRichKind.TEXT_BOX -> rich.textBoxes.firstOrNull { it.id == id }?.isLocked == true
            SelectedRichKind.TABLE -> rich.tables.firstOrNull { it.id == id }?.isLocked == true
            SelectedRichKind.SHAPE -> false
        }

        val x = event.x
        val y = event.y

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (event.pointerCount > 1) return false
                val handles = listOf(
                    Point2D(box.left, box.top), // 2: TL
                    Point2D(box.centerX(), box.top), // 3: T
                    Point2D(box.right, box.top), // 4: TR
                    Point2D(box.right, box.centerY()), // 5: R
                    Point2D(box.right, box.bottom), // 6: BR
                    Point2D(box.centerX(), box.bottom), // 7: B
                    Point2D(box.left, box.bottom), // 8: BL
                    Point2D(box.left, box.centerY()), // 9: L
                )
                var hitMode = 0
                if (!isLocked) {
                    handles.forEachIndexed { idx, h ->
                        if (hypot((x - h.x).toDouble(), (y - h.y).toDouble()) <= handleHitRadius) {
                            hitMode = idx + 2
                        }
                    }
                    // Also check top-left move grip pill slightly outside top-left corner
                    val gripX = box.left - 14f * density
                    val gripY = box.top - 14f * density
                    if (hitMode == 0 && hypot((x - gripX).toDouble(), (y - gripY).toDouble()) <= handleHitRadius) {
                        hitMode = 1
                    }
                }
                if (hitMode == 0 && box.contains(x, y)) {
                    hitMode = 1
                }
                if (hitMode == 0) {
                    // Tapped outside the selected element -> deselect and let gestureRouter handle normal tap/draw
                    selectRichElement(null, null, null)
                    return false
                }
                val origRect = when (kind) {
                    SelectedRichKind.TEXT_BOX -> rich.textBoxes.firstOrNull { it.id == id }
                        ?.let { Rect2D(it.x, it.y, it.x + it.width, it.y + it.height) }
                    SelectedRichKind.TABLE -> rich.tables.firstOrNull { it.id == id }
                        ?.let { Rect2D(it.x, it.y, it.x + it.width, it.y + it.height) }
                    SelectedRichKind.SHAPE -> null
                } ?: return false

                richDragMode = hitMode
                richDragStartScreen = Point2D(x, y)
                richDragOrigRect = origRect
                richDragMoved = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (richDragMode == 0) return false
                val start = richDragStartScreen ?: return false
                val orig = richDragOrigRect ?: return false
                val dist = hypot((x - start.x).toDouble(), (y - start.y).toDouble())
                if (!richDragMoved && dist > 6.0 * density) {
                    richDragMoved = true
                }
                if (!richDragMoved || isLocked) return true

                val dx = (x - start.x) / viewport.zoom.coerceAtLeast(0.15f)
                val dy = (y - start.y) / viewport.zoom.coerceAtLeast(0.15f)
                val minW = if (kind == SelectedRichKind.TABLE) 160f else 90f
                val minH = if (kind == SelectedRichKind.TABLE) 90f else 54f

                var l = orig.left
                var t = orig.top
                var r = orig.right
                var b = orig.bottom
                when (richDragMode) {
                    1 -> { l += dx; r += dx; t += dy; b += dy }
                    2 -> { l = min(orig.right - minW, orig.left + dx); t = min(orig.bottom - minH, orig.top + dy) }
                    3 -> { t = min(orig.bottom - minH, orig.top + dy) }
                    4 -> { r = max(orig.left + minW, orig.right + dx); t = min(orig.bottom - minH, orig.top + dy) }
                    5 -> { r = max(orig.left + minW, orig.right + dx) }
                    6 -> { r = max(orig.left + minW, orig.right + dx); b = max(orig.top + minH, orig.bottom + dy) }
                    7 -> { b = max(orig.top + minH, orig.bottom + dy) }
                    8 -> { l = min(orig.right - minW, orig.left + dx); b = max(orig.top + minH, orig.bottom + dy) }
                    9 -> { l = min(orig.right - minW, orig.left + dx) }
                }

                when (kind) {
                    SelectedRichKind.TEXT_BOX -> {
                        val updatedList = rich.textBoxes.map { tb ->
                            if (tb.id == id) tb.copy(x = l, y = t, width = r - l, height = b - t) else tb
                        }
                        richByPage[pid] = rich.copy(textBoxes = updatedList)
                    }
                    SelectedRichKind.TABLE -> {
                        val updatedList = rich.tables.map { tbl ->
                            if (tbl.id == id) tbl.copy(x = l, y = t, width = r - l, height = b - t) else tbl
                        }
                        richByPage[pid] = rich.copy(tables = updatedList)
                    }
                    SelectedRichKind.SHAPE -> Unit
                }
                pageCache.invalidatePage(pid)
                dryView.invalidate()
                overlayView.invalidate()
                callbacks?.onRichElementSelected(kind, pid, id, getSelectedRichScreenBounds())
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (richDragMode == 0) return false
                val wasMoved = richDragMoved
                richDragMode = 0
                richDragStartScreen = null
                richDragOrigRect = null
                richDragMoved = false

                val curRich = richByPage[pid] ?: return true
                if (wasMoved && !isLocked) {
                    when (kind) {
                        SelectedRichKind.TEXT_BOX -> curRich.textBoxes.firstOrNull { it.id == id }?.let { callbacks?.onTextBoxUpdated(it) }
                        SelectedRichKind.TABLE -> curRich.tables.firstOrNull { it.id == id }?.let { callbacks?.onTableUpdated(it) }
                        SelectedRichKind.SHAPE -> Unit
                    }
                } else if (!wasMoved) {
                    // Single tap on an already-selected Text Box or Table opens its editor
                    when (kind) {
                        SelectedRichKind.TEXT_BOX -> curRich.textBoxes.firstOrNull { it.id == id }?.let { callbacks?.onTextBoxTapped(it) }
                        SelectedRichKind.TABLE -> curRich.tables.firstOrNull { it.id == id }?.let { callbacks?.onTableTapped(it) }
                        SelectedRichKind.SHAPE -> Unit
                    }
                }
                callbacks?.onRichElementSelected(kind, pid, id, getSelectedRichScreenBounds())
                return true
            }
        }
        return false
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
                val brush = BrushRegistry.createBrush(
                    toolKind = tool,
                    colorArgb = wetColor,
                    size = effectiveSize,
                    lineStyle = strokeLineStyle,
                    pencilMode = pencilMode,
                    highlighterTipStyle = highlighterTipStyle,
                )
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
                    brushFamilyId = BrushRegistry.brushFamilyIdFor(
                        toolKind = tool,
                        lineStyle = strokeLineStyle,
                        pencilMode = pencilMode,
                        highlighterTipStyle = highlighterTipStyle,
                    ),
                    originalColorArgb = activeColorArgb,
                    toolKind = tool,
                )

                // Schedule Hold-to-Erase timer if enabled
                cancelHoldToEraseTimer()
                holdEraseActive = false
                if (holdToEraseEnabled) {
                    holdStartScreen = Point2D(sx, sy)
                    val holdDelayMs = (750L - (holdToEraseSensitivity.coerceIn(0f, 1f) * 500L)).toLong().coerceIn(220L, 800L)
                    val runnable = Runnable {
                        val activeId = currentWetStrokeId ?: return@Runnable
                        wetInkView.cancelStroke(activeId)
                        activeStrokeMeta.remove(activeId)
                        currentWetStrokeId = null
                        holdEraseActive = true
                        startEraserGesture(pageId, pagePt, sx, sy, forceStrokeOrPixel = true)
                    }
                    holdEraseRunnable = runnable
                    postDelayed(runnable, holdDelayMs)
                }

                dryView.invalidate()
            }

            tool == ToolKind.ERASER -> {
                startEraserGesture(pageId, pagePt, sx, sy, forceStrokeOrPixel = false)
            }

            tool == ToolKind.LASSO -> {
                val existingBox = computeSelectionScreenBounds()
                if (lassoMode != LassoMode.SNIP && existingBox != null && existingBox.contains(sx, sy)) {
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
                    if (lassoMode == LassoMode.RECT || lassoMode == LassoMode.SNIP) {
                        lassoRectStartPage = pagePt
                        lassoRectEndPage = pagePt
                    } else {
                        lassoScreenPath.add(Point2D(sx, sy))
                        pagePt?.let { lassoPagePath.add(it) }
                    }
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
        val tool = if (forceEraser || holdEraseActive) ToolKind.ERASER else activeTool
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
                holdStartScreen?.let { start ->
                    val thresholdPx = 12f * resources.displayMetrics.density
                    if (hypot((sx - start.x).toDouble(), (sy - start.y).toDouble()) > thresholdPx) {
                        cancelHoldToEraseTimer()
                    }
                }
                val strokeId = currentWetStrokeId ?: return
                wetInkView.addToStroke(event, pointerId, strokeId, predicted)
            }

            tool == ToolKind.ERASER -> {
                if (!holdEraseActive && eraserMode == EraserMode.SELECTION && eraserSelectionPageId != null) {
                    val pid = eraserSelectionPageId!!
                    eraserSelectionEndPage = viewport.screenToPage(pid, sx, sy)
                    overlayView.invalidate()
                    return
                }
                val currPageId = viewport.findPageIdAtScreen(sx, sy) ?: lastEraserPageId ?: return
                val curr = viewport.screenToPage(currPageId, sx, sy) ?: return
                val prev = if (currPageId == lastEraserPageId && lastEraserPagePoint != null) {
                    lastEraserPagePoint!!
                } else {
                    curr
                }
                lastEraserPageId = currPageId
                lastEraserPagePoint = curr
                eraserCursorScreen = Point2D(sx, sy)
                applyEraserSegment(currPageId, prev, curr)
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
                    if (lassoMode == LassoMode.RECT || lassoMode == LassoMode.SNIP) {
                        lassoRectEndPage = viewport.screenToPage(pid, sx, sy)
                    } else {
                        lassoScreenPath.add(Point2D(sx, sy))
                        viewport.screenToPage(pid, sx, sy)?.let { lassoPagePath.add(it) }
                    }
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
        cancelHoldToEraseTimer()
        val wasHoldErase = holdEraseActive
        holdEraseActive = false
        val tool = if (forceEraser || wasHoldErase) ToolKind.ERASER else activeTool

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
                if (!wasHoldErase && eraserMode == EraserMode.SELECTION) {
                    val pid = eraserSelectionPageId
                    val start = eraserSelectionStartPage
                    val end = eraserSelectionEndPage
                    if (pid != null && start != null && end != null) {
                        val rect = Rect2D(
                            min(start.x, end.x),
                            min(start.y, end.y),
                            max(start.x, end.x),
                            max(start.y, end.y),
                        )
                        if (rect.width > 4f || rect.height > 4f) {
                            applyEraserSelectionRect(pid, rect)
                        }
                    }
                    eraserSelectionPageId = null
                    eraserSelectionStartPage = null
                    eraserSelectionEndPage = null
                }

                // Commit any masked strokes per page
                for ((pid, afterMap) in pendingMaskAfterByPage) {
                    if (afterMap.isNotEmpty()) {
                        val beforeMap = pendingMaskBeforeByPage[pid] ?: LinkedHashMap()
                        val delta = undoRedo.execute(
                            CanvasCommand.UpdateStrokeMasks(
                                pageId = pid,
                                before = LinkedHashMap(beforeMap),
                                after = LinkedHashMap(afterMap),
                            ),
                            strokesByPage,
                        )
                        handleMutationDelta(delta)
                    }
                }
                if (pendingDeletedStrokes.isNotEmpty()) {
                    val delta = undoRedo.execute(
                        CanvasCommand.DeleteStrokes(pendingDeletedStrokes.toList()),
                        strokesByPage,
                    )
                    handleMutationDelta(delta)
                }
                for (shapeId in pendingDeletedShapeIds) {
                    callbacks?.onDeleteShape(shapeId)
                }
                for (quoteId in pendingDeletedQuoteIds) {
                    callbacks?.onDeleteQuote(quoteId)
                }
                pendingMaskBeforeByPage.clear()
                pendingMaskAfterByPage.clear()
                pendingDeletedStrokes.clear()
                pendingDeletedShapeIds.clear()
                pendingDeletedQuoteIds.clear()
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
                    if (pid != null) {
                        val visibleLayerIds = layers.filter { it.visible }.mapTo(HashSet()) { it.id }
                        val candidates = strokesByPage[pid].orEmpty().filter {
                            visibleLayerIds.isEmpty() || it.layerId.isEmpty() || it.layerId in visibleLayerIds
                        }
                        when (lassoMode) {
                            LassoMode.SNIP -> {
                                val s = lassoRectStartPage
                                val e = lassoRectEndPage
                                if (s != null && e != null) {
                                    val rect = Rect2D(min(s.x, e.x), min(s.y, e.y), max(s.x, e.x), max(s.y, e.y))
                                    if (rect.width > 16f && rect.height > 16f) {
                                        val crop = capturePageRegionBitmap(pid, rect)
                                        callbacks?.onRegionSnipped(pid, rect, crop, isCircleToAsk = false)
                                    }
                                }
                            }
                            LassoMode.RECT -> {
                                val s = lassoRectStartPage
                                val e = lassoRectEndPage
                                if (s != null && e != null) {
                                    val rect = Rect2D(min(s.x, e.x), min(s.y, e.y), max(s.x, e.x), max(s.y, e.y))
                                    val hit = LassoHitTester.findSelectedStrokeIdsInRect(candidates, rect)
                                    selectedPageId = if (hit.isNotEmpty()) pid else null
                                    selectedIds = hit
                                    callbacks?.onSelectionChanged(hit.size)
                                    if (hit.isEmpty()) {
                                        val rich = richByPage[pid]
                                        if (rich != null && lassoIncludeTextBoxes) {
                                            rich.textBoxes.firstOrNull {
                                                Rect2D(it.x, it.y, it.x + it.width, it.y + it.height).intersects(rect)
                                            }?.let { selectRichElement(SelectedRichKind.TEXT_BOX, pid, it.id) }
                                        }
                                    }
                                }
                            }
                            LassoMode.FREE -> {
                                if (lassoPagePath.size >= 3) {
                                    val hit = LassoHitTester.findSelectedStrokeIds(candidates, lassoPagePath)
                                    selectedPageId = if (hit.isNotEmpty()) pid else null
                                    selectedIds = hit
                                    callbacks?.onSelectionChanged(hit.size)
                                    if (hit.isEmpty()) {
                                        val rect = Rect2D.fromPoints(lassoPagePath)
                                        val rich = richByPage[pid]
                                        if (rich != null && lassoIncludeTextBoxes) {
                                            rich.textBoxes.firstOrNull {
                                                Rect2D(it.x, it.y, it.x + it.width, it.y + it.height).intersects(rect)
                                            }?.let { selectRichElement(SelectedRichKind.TEXT_BOX, pid, it.id) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    lassoPageId = null
                    lassoRectStartPage = null
                    lassoRectEndPage = null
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
                    val fillColor = when {
                        kind == ShapeKind.STUDY_TAPE -> 0xF0FFCA28.toInt()
                        shapeFillEnabled -> (activeColorArgb and 0x00FFFFFF) or 0x33000000
                        else -> 0x00000000
                    }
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
                        fillColorArgb = fillColor,
                        strokeWidth = if (kind == ShapeKind.STUDY_TAPE) activeBrushSize else shapeStrokeWidth.coerceAtLeast(1.5f),
                        isDashed = shapeLineStyle != StrokeLineStyle.SOLID,
                        lineStyle = shapeLineStyle,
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
        cancelHoldToEraseTimer()
        holdEraseActive = false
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
        // Rollback uncommitted eraser mutations across all affected pages
        if (pendingMaskBeforeByPage.isNotEmpty() || pendingDeletedStrokes.isNotEmpty()) {
            val touchedPages = LinkedHashSet<String>()
            for ((pid, beforeMap) in pendingMaskBeforeByPage) {
                val list = strokesByPage[pid] ?: continue
                for (i in list.indices) {
                    val before = beforeMap[list[i].id] ?: continue
                    list[i] = list[i].copy(masks = before)
                    pageCache.invalidateStroke(list[i].id)
                }
                touchedPages.add(pid)
            }
            for (deleted in pendingDeletedStrokes) {
                val list = strokesByPage.getOrPut(deleted.pageId) { mutableListOf() }
                if (list.none { it.id == deleted.id }) list.add(deleted)
                touchedPages.add(deleted.pageId)
            }
            for (pid in touchedPages) {
                pageCache.invalidatePage(pid)
            }
            if (touchedPages.isNotEmpty()) dryView.invalidate()
        }
        pendingMaskBeforeByPage.clear()
        pendingMaskAfterByPage.clear()
        pendingDeletedStrokes.clear()
        pendingDeletedShapeIds.clear()
        pendingDeletedQuoteIds.clear()
        lastEraserPageId = null
        lastEraserPagePoint = null
        eraserSelectionPageId = null
        eraserSelectionStartPage = null
        eraserSelectionEndPage = null
        lassoRectStartPage = null
        lassoRectEndPage = null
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

    private fun cancelHoldToEraseTimer() {
        holdEraseRunnable?.let { removeCallbacks(it) }
        holdEraseRunnable = null
        holdStartScreen = null
    }

    private fun startEraserGesture(
        pageId: String,
        pagePt: Point2D?,
        sx: Float,
        sy: Float,
        forceStrokeOrPixel: Boolean,
    ) {
        pendingMaskBeforeByPage.clear()
        pendingMaskAfterByPage.clear()
        pendingDeletedStrokes.clear()
        pendingDeletedShapeIds.clear()
        pendingDeletedQuoteIds.clear()

        if (!forceStrokeOrPixel && eraserMode == EraserMode.SELECTION && pagePt != null) {
            eraserSelectionPageId = pageId
            eraserSelectionStartPage = pagePt
            eraserSelectionEndPage = pagePt
            eraserCursorScreen = null
        } else {
            lastEraserPageId = pageId
            lastEraserPagePoint = pagePt
            eraserCursorScreen = Point2D(sx, sy)
            pagePt?.let { pt -> applyEraserSegment(pageId, pt, pt) }
        }
        overlayView.invalidate()
    }

    private fun eraserScreenRadiusPx(): Float {
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        return (eraserRadiusPx * density * 0.65f).coerceAtLeast(14f * density)
    }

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
        // 3. Check TextBox & Table selection / edit
        if (tool == ToolKind.TEXT_BOX || tool == ToolKind.HAND) {
            for (tb in rich.textBoxes.asReversed()) {
                if (pt.x in tb.x..(tb.x + tb.width) && pt.y in tb.y..(tb.y + tb.height)) {
                    if (selectedRichKind == SelectedRichKind.TEXT_BOX && selectedRichId == tb.id) {
                        callbacks?.onTextBoxTapped(tb)
                    } else {
                        selectRichElement(SelectedRichKind.TEXT_BOX, pageId, tb.id)
                    }
                    return true
                }
            }
            for (table in rich.tables.asReversed()) {
                if (pt.x in table.x..(table.x + table.width) && pt.y in table.y..(table.y + table.height)) {
                    if (selectedRichKind == SelectedRichKind.TABLE && selectedRichId == table.id) {
                        callbacks?.onTableTapped(table)
                    } else {
                        selectRichElement(SelectedRichKind.TABLE, pageId, table.id)
                    }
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
            var raw = InkStrokeAdapter.toRawStrokeData(
                stroke = inkStroke,
                pageId = meta.pageId,
                layerId = meta.layerId,
                brushFamilyId = meta.brushFamilyId,
            ).copy(brushColorArgb = meta.originalColorArgb)

            // 1. Scribble to Erase: if user scribbled back-and-forth over existing ink, delete those strokes instead!
            if (scribbleToEraseEnabled && tryHandleScribbleErase(raw)) {
                pageIdsToRefresh.add(meta.pageId)
                continue
            }

            // 2. Highlighter Draw Straight Lines snap
            if (meta.toolKind == ToolKind.HIGHLIGHTER && highlighterStraightLine && raw.points.size >= 2) {
                raw = raw.copy(points = ShapeRecognizer.snapToStraightLine(raw.points))
            } else if (autoShapeRecognition && raw.points.size >= 6) {
                // 3. Auto Shape Recognition: snap rough hand-drawn shapes into clean vector geometry
                val worldPts = raw.points.map { Point2D(it.x, it.y) }
                val recognized = ShapeRecognizer.recognize(worldPts)
                if (recognized != null) {
                    val shape = ShapeItem(
                        id = UUID.randomUUID().toString(),
                        pageId = meta.pageId,
                        layerId = meta.layerId,
                        kind = recognized.kind,
                        startX = recognized.startX,
                        startY = recognized.startY,
                        endX = recognized.endX,
                        endY = recognized.endY,
                        strokeColorArgb = meta.originalColorArgb,
                        strokeWidth = raw.brushSize.coerceAtLeast(1.5f),
                        isDashed = strokeLineStyle != StrokeLineStyle.SOLID,
                        lineStyle = strokeLineStyle,
                        createdAt = System.currentTimeMillis(),
                    )
                    callbacks?.onShapeCreated(shape)
                    pageIdsToRefresh.add(meta.pageId)
                    continue
                }
            }

            // 4. Stroke Stability smoothing
            if (strokeStability > 0.05f && raw.points.size >= 4) {
                raw = raw.copy(points = ShapeRecognizer.smoothPoints(raw.points, strokeStability))
            }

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

    private fun tryHandleScribbleErase(scribble: RawStrokeData): Boolean {
        val worldPts = scribble.points.map { scribble.transform.mapPoint(it.x, it.y) }
        if (!StrokeMaskEngine.isScribbleEraseGesture(worldPts)) return false
        val list = strokesByPage[scribble.pageId] ?: return false
        if (list.isEmpty()) return false
        val visibleLayers = layers.filter { it.visible }.mapTo(HashSet()) { it.id }
        val scribbleBounds = scribble.computeWorldBounds().expanded(10f)
        val targets = list.filter { candidate ->
            (visibleLayers.isEmpty() || candidate.layerId.isEmpty() || candidate.layerId in visibleLayers) &&
                StrokeMaskEngine.hitTestRect(candidate, scribbleBounds)
        }
        if (targets.isEmpty()) return false
        val delta = undoRedo.execute(CanvasCommand.DeleteStrokes(targets), strokesByPage)
        handleMutationDelta(delta)
        return true
    }

    private fun applyEraserSegment(pageId: String, p0: Point2D, p1: Point2D) {
        val visibleLayers = layers.filter { it.visible }.mapTo(HashSet()) { it.id }
        val pageRadius = (eraserScreenRadiusPx() / viewport.zoom.coerceAtLeast(0.15f)).coerceAtLeast(8f)
        var changed = false

        // 1. Erase Study Tape / Shapes
        val rich = richByPage[pageId]
        if (rich != null && rich.shapes.isNotEmpty() && !eraseHighlighterOnly) {
            val remaining = ArrayList<ShapeItem>(rich.shapes.size)
            var shapesChanged = false
            for (shape in rich.shapes) {
                val layerVisible = visibleLayers.isEmpty() || shape.layerId.isEmpty() || shape.layerId in visibleLayers
                val isTape = shape.kind == ShapeKind.STUDY_TAPE
                val eligible = layerVisible && if (eraseTapeOnly) isTape else true
                if (eligible && StrokeMaskEngine.hitTestShape(shape, p0, p1, pageRadius)) {
                    pendingDeletedShapeIds.add(shape.id)
                    shapesChanged = true
                } else {
                    remaining.add(shape)
                }
            }
            if (shapesChanged) {
                richByPage[pageId] = rich.copy(shapes = remaining)
                changed = true
            }
        }

        // 2. Erase Quote/Highlight annotations when not restricted to Tape Only
        if (rich != null && rich.quotes.isNotEmpty() && !eraseTapeOnly) {
            val capBounds = Rect2D(
                min(p0.x, p1.x) - pageRadius,
                min(p0.y, p1.y) - pageRadius,
                max(p0.x, p1.x) + pageRadius,
                max(p0.y, p1.y) + pageRadius,
            )
            val currentRich = richByPage[pageId] ?: rich
            val remainingQuotes = ArrayList<QuoteMarkupItem>(currentRich.quotes.size)
            var quotesChanged = false
            for (q in currentRich.quotes) {
                if (q.rects.any { it.intersects(capBounds) }) {
                    pendingDeletedQuoteIds.add(q.id)
                    quotesChanged = true
                } else {
                    remainingQuotes.add(q)
                }
            }
            if (quotesChanged) {
                richByPage[pageId] = currentRich.copy(quotes = remainingQuotes)
                changed = true
            }
        }

        // 3. Erase Ink Strokes (skipped when Erase Tape Only is active)
        val list = strokesByPage[pageId]
        if (list != null && !eraseTapeOnly) {
            val effectiveMode = if (holdEraseActive) EraserMode.STROKE else eraserMode
            if (effectiveMode == EraserMode.PIXEL) {
                val beforeMap = pendingMaskBeforeByPage.getOrPut(pageId) { LinkedHashMap() }
                val afterMap = pendingMaskAfterByPage.getOrPut(pageId) { LinkedHashMap() }
                for (i in list.indices) {
                    val s = list[i]
                    if (visibleLayers.isNotEmpty() && s.layerId.isNotEmpty() && s.layerId !in visibleLayers) continue
                    if (eraseHighlighterOnly && !s.isHighlighter()) continue
                    val updatedMasks = StrokeMaskEngine.eraseWithCapsule(s, p0, p1, pageRadius) ?: continue
                    beforeMap.putIfAbsent(s.id, s.masks)
                    afterMap[s.id] = updatedMasks
                    list[i] = s.copy(masks = updatedMasks)
                    pageCache.invalidateStroke(s.id)
                    changed = true
                }
            } else {
                val iter = list.iterator()
                while (iter.hasNext()) {
                    val s = iter.next()
                    if (visibleLayers.isNotEmpty() && s.layerId.isNotEmpty() && s.layerId !in visibleLayers) continue
                    if (eraseHighlighterOnly && !s.isHighlighter()) continue
                    if (StrokeMaskEngine.hitTestWholeStroke(s, p0, p1, pageRadius)) {
                        pendingDeletedStrokes.add(s)
                        iter.remove()
                        pageCache.invalidateStroke(s.id)
                        changed = true
                    }
                }
            }
        }

        if (changed) {
            pageCache.invalidatePage(pageId)
            dryView.invalidate()
        }
    }

    private fun applyEraserSelectionRect(pageId: String, rect: Rect2D) {
        val visibleLayers = layers.filter { it.visible }.mapTo(HashSet()) { it.id }
        var changed = false

        val rich = richByPage[pageId]
        if (rich != null && rich.shapes.isNotEmpty() && !eraseHighlighterOnly) {
            val remaining = ArrayList<ShapeItem>(rich.shapes.size)
            var shapesChanged = false
            for (shape in rich.shapes) {
                val layerVisible = visibleLayers.isEmpty() || shape.layerId.isEmpty() || shape.layerId in visibleLayers
                val eligible = layerVisible && if (eraseTapeOnly) shape.kind == ShapeKind.STUDY_TAPE else true
                if (eligible && StrokeMaskEngine.isShapeInRect(shape, rect)) {
                    pendingDeletedShapeIds.add(shape.id)
                    shapesChanged = true
                } else {
                    remaining.add(shape)
                }
            }
            if (shapesChanged) {
                richByPage[pageId] = rich.copy(shapes = remaining)
                changed = true
            }
        }

        val list = strokesByPage[pageId]
        if (list != null && !eraseTapeOnly) {
            val iter = list.iterator()
            while (iter.hasNext()) {
                val s = iter.next()
                if (visibleLayers.isNotEmpty() && s.layerId.isNotEmpty() && s.layerId !in visibleLayers) continue
                if (eraseHighlighterOnly && !s.isHighlighter()) continue
                if (StrokeMaskEngine.hitTestRect(s, rect)) {
                    pendingDeletedStrokes.add(s)
                    iter.remove()
                    pageCache.invalidateStroke(s.id)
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
        if (selectedRichKind != null) {
            callbacks?.onRichElementSelected(selectedRichKind, selectedRichPageId, selectedRichId, getSelectedRichScreenBounds())
        }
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
            if (visibleRange.isEmpty()) return
            val visibleCount = (visibleRange.last - visibleRange.first + 1).coerceAtLeast(0)
            // When zoomed far out with many visible pages simultaneously, draw directly to avoid RenderNode churn
            val bypassCache = visibleCount > 16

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
                    bypassRenderNodeCache = bypassCache,
                )

                if (!viewport.isUnbounded) {
                    canvas.drawRect(topLeft.x, topLeft.y, topLeft.x + screenW, topLeft.y + screenH, borderPaint)
                }
            }
        }
    }

    private inner class SelectionOverlayView(context: Context) : View(context) {
        private val lassoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF3E7BFA.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 3f
            pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
        }
        private val lassoFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x223E7BFA
            style = Paint.Style.FILL
        }
        private val selectionRectPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF3E7BFA.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
        }
        private val richBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF3E7BFA.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        private val richHandleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        private val richGripBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF3E7BFA.toInt()
            style = Paint.Style.FILL
        }
        private val richGripTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCCEF5350.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        private val eraserFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x26EF5350
            style = Paint.Style.FILL
        }
        private val eraserSelectionBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFEF5350.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 3f
            pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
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
            // Lasso Free path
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
            // Lasso Rect / Snip marquee box
            if (lassoPageId != null && lassoRectStartPage != null && lassoRectEndPage != null) {
                val tr = viewport.pageToScreenTransform(lassoPageId!!)
                if (tr != null) {
                    val s = tr.mapPoint(lassoRectStartPage!!.x, lassoRectStartPage!!.y)
                    val e = tr.mapPoint(lassoRectEndPage!!.x, lassoRectEndPage!!.y)
                    val rect = RectF(min(s.x, e.x), min(s.y, e.y), max(s.x, e.x), max(s.y, e.y))
                    canvas.drawRoundRect(rect, 8f, 8f, lassoFillPaint)
                    canvas.drawRoundRect(rect, 8f, 8f, lassoPaint)
                }
            }
            computeSelectionScreenBounds()?.let { box ->
                canvas.drawRoundRect(box, 10f, 10f, selectionRectPaint)
            }
            // Selected TextBox / Table direct-manipulation frame + 8 handles + top-left move grip
            getSelectedRichScreenBounds()?.let { box ->
                val density = resources.displayMetrics.density.coerceAtLeast(1f)
                val pid = selectedRichPageId
                val id = selectedRichId
                val rich = if (pid != null) richByPage[pid] else null
                val isLocked = when (selectedRichKind) {
                    SelectedRichKind.TEXT_BOX -> rich?.textBoxes?.firstOrNull { it.id == id }?.isLocked == true
                    SelectedRichKind.TABLE -> rich?.tables?.firstOrNull { it.id == id }?.isLocked == true
                    else -> false
                }
                canvas.drawRect(box, richBorderPaint)
                val hr = 6.5f * density
                if (!isLocked) {
                    val pts = listOf(
                        box.left to box.top,
                        box.centerX() to box.top,
                        box.right to box.top,
                        box.right to box.centerY(),
                        box.right to box.bottom,
                        box.centerX() to box.bottom,
                        box.left to box.bottom,
                        box.left to box.centerY(),
                    )
                    for ((hx, hy) in pts) {
                        canvas.drawCircle(hx, hy, hr, richHandleFillPaint)
                        canvas.drawCircle(hx, hy, hr, richBorderPaint)
                    }
                    // Top-left move & select-all grip badge
                    val gripR = 12f * density
                    val gx = box.left - 12f * density
                    val gy = box.top - 12f * density
                    canvas.drawCircle(gx, gy, gripR, richGripBgPaint)
                    richGripTextPaint.textSize = 13f * density
                    canvas.drawText("✥", gx, gy + 4.5f * density, richGripTextPaint)
                } else {
                    val gripR = 12f * density
                    val gx = box.left - 12f * density
                    val gy = box.top - 12f * density
                    canvas.drawCircle(gx, gy, gripR, richGripBgPaint)
                    richGripTextPaint.textSize = 12f * density
                    canvas.drawText("🔒", gx, gy + 4.5f * density, richGripTextPaint)
                }
            }
            eraserCursorScreen?.let { pt ->
                val r = eraserScreenRadiusPx()
                canvas.drawCircle(pt.x, pt.y, r, eraserFillPaint)
                canvas.drawCircle(pt.x, pt.y, r, eraserPaint)
            }
            // Selection Eraser marquee box
            if (eraserSelectionPageId != null && eraserSelectionStartPage != null && eraserSelectionEndPage != null) {
                val tr = viewport.pageToScreenTransform(eraserSelectionPageId!!)
                if (tr != null) {
                    val s = tr.mapPoint(eraserSelectionStartPage!!.x, eraserSelectionStartPage!!.y)
                    val e = tr.mapPoint(eraserSelectionEndPage!!.x, eraserSelectionEndPage!!.y)
                    val rect = RectF(min(s.x, e.x), min(s.y, e.y), max(s.x, e.x), max(s.y, e.y))
                    canvas.drawRoundRect(rect, 8f, 8f, eraserFillPaint)
                    canvas.drawRoundRect(rect, 8f, 8f, eraserSelectionBorderPaint)
                }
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
                            val previewFill = if (shapeFillEnabled) {
                                (activeColorArgb and 0x00FFFFFF) or 0x33000000
                            } else {
                                0x00000000
                            }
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
                                fillColorArgb = previewFill,
                                strokeWidth = shapeStrokeWidth.coerceAtLeast(1.5f) * viewport.zoom,
                                isDashed = shapeLineStyle != StrokeLineStyle.SOLID,
                                lineStyle = shapeLineStyle,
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
