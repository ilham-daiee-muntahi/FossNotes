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
import com.fossnotes.core.model.CanvasClipboardPayload
import com.fossnotes.core.model.CanvasClipboardStore
import com.fossnotes.core.model.CanvasInversionMode
import com.fossnotes.core.model.DebugTraceLogger
import com.fossnotes.core.model.DisplayTransform
import com.fossnotes.core.model.DualLinkItem
import com.fossnotes.core.model.EraserMode
import com.fossnotes.core.model.HighlighterTipStyle
import com.fossnotes.core.model.ImageItem
import com.fossnotes.core.model.LaserMode
import com.fossnotes.core.model.LassoMode
import com.fossnotes.core.model.MiniMapPosition
import com.fossnotes.core.model.PageLayer
import com.fossnotes.core.model.PageModel
import com.fossnotes.core.model.PageRichElements
import com.fossnotes.core.model.PdfInversionMode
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
import com.fossnotes.core.model.StrokeToolType
import com.fossnotes.core.model.StylusButtonAction
import com.fossnotes.core.model.TableItem
import com.fossnotes.core.model.TextBoxItem
import com.fossnotes.core.model.ToolKind
import com.fossnotes.engine.ink.BrushDynamics
import com.fossnotes.engine.ink.BrushDynamicsParams
import com.fossnotes.engine.ink.BrushRegistry
import com.fossnotes.engine.ink.InkStrokeAdapter
import com.fossnotes.engine.ink.LassoHitTester
import com.fossnotes.engine.ink.RealTimeStrokeStabilizer
import com.fossnotes.engine.ink.ShapeRecognizer
import com.fossnotes.engine.ink.StrokeMaskEngine
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

enum class SelectedRichKind {
    TEXT_BOX,
    TABLE,
    IMAGE,
    SHAPE,
}

/**
 * Modular FossNotes canvas view host stacking:
 *  1) DryCanvasView — GPU RenderNode cached paper, PDF background, rich elements & committed ink
 *  2) InProgressStrokesView — Jetpack Ink front-buffer wet ink
 *  3) SelectionOverlayView — Lasso (with move & 4-corner resize), Eraser ring, Laser pointer,
 *     Shape/Snip/Annotation previews, Rich element resize & rotate handles, Ruler+Protractor, Mini Map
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
        fun onShapeUpdated(shape: ShapeItem) {}
        fun onStudyTapeToggled(shape: ShapeItem) {}
        fun onTapPlaceTextBox(pageId: String, pageX: Float, pageY: Float) {}
        fun onTextBoxTapped(item: TextBoxItem) {}
        fun onTextBoxUpdated(item: TextBoxItem) {}
        fun onTableTapped(item: TableItem) {}
        fun onTableCellTapped(item: TableItem, row: Int, col: Int) {}
        fun onTableUpdated(item: TableItem) {}
        fun onImageTapped(item: ImageItem) {}
        fun onImageUpdated(item: ImageItem) {}
        fun onRichElementSelected(kind: SelectedRichKind?, pageId: String?, elementId: String?, screenBounds: RectF?) {}
        fun onDualLinkTapped(item: DualLinkItem) {}
        fun onAnnotationCreated(quote: QuoteMarkupItem) {}
        fun onDeleteShape(shapeId: String) {}
        fun onDeleteQuote(quoteId: String) {}
        fun onRegionSnipped(pageId: String, pageRect: Rect2D, croppedBitmap: Bitmap?, isCircleToAsk: Boolean) {}
        fun onPageLongPressed(pageId: String, pageX: Float, pageY: Float, screenX: Float, screenY: Float) {}
        fun onSyncedStrokeTapped(offsetMs: Long) {}
        fun onRichElementsBatchUpdated(
            pageId: String,
            shapes: List<ShapeItem>,
            textBoxes: List<TextBoxItem>,
            images: List<ImageItem>,
        ) {}
        fun onRichElementsBatchCreated(
            pageId: String,
            shapes: List<ShapeItem>,
            textBoxes: List<TextBoxItem>,
            images: List<ImageItem>,
        ) {}
        fun onRichElementsBatchDeleted(
            pageId: String,
            shapeIds: Set<String>,
            textBoxIds: Set<String>,
            imageIds: Set<String>,
        ) {}
        fun onPageRichElementsReplaced(pageId: String, rich: PageRichElements) {}
        fun onRichElementCreatedFromPaste(
            pageId: String,
            textBox: TextBoxItem? = null,
            table: TableItem? = null,
            image: ImageItem? = null,
        ) {}
        fun onInfinitePannedAwayChanged(pannedAway: Boolean) {}
        fun onMiniMapPositionChanged(position: MiniMapPosition) {}
        fun onEraserStrokeCompleted() {}
        fun onStylusButtonTrigger(action: StylusButtonAction) {}
        fun onTryFollowPdfLink(pageId: String, pageX: Float, pageY: Float): Boolean = false
        fun onPdfZoomTileNeeded(
            page: PageModel,
            normLeft: Float,
            normTop: Float,
            normRight: Float,
            normBottom: Float,
            tileWidthPx: Int,
            tileHeightPx: Int,
            zoom: Float,
        ) {}
    }

    var callbacks: Callbacks? = null
    var pdfPageBitmapProvider: ((Int) -> Bitmap?)? = null
    var pagePdfBitmapProvider: ((PageModel) -> Bitmap?)? = null
    var pdfZoomTileProvider: ((PageModel) -> PdfZoomTile?)? = null

    val viewport = ViewportController()
    val pageCache = RenderNodePageCache(maxEntries = 12)
    val undoRedo = UndoRedoManager(maxDepth = 100)

    private var zoomTileRunnable: Runnable? = null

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
    private var pressureSensitivity: Float = 1.0f
    private var inkFlow: Float = 0.6f
    private var strokeStability: Float = 0.5f
    private var calligraphyNibAngleDeg: Float = -35f
    private var calligraphyNibWidthRatio: Float = 0.15f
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
    private var studyTapeColorArgb: Int = 0xF0FFCA28.toInt()
    private var highlighterPresetColorArgb: Int = 0x66FFEB3B
    private var highlighterPresetSize: Float = 16f
    private var darkInversionEnabled: Boolean = false
    private var canvasInversionMode: CanvasInversionMode = CanvasInversionMode.OFF
    private var pdfInversionMode: PdfInversionMode = PdfInversionMode.FOLLOW_CANVAS
    private var readingModeEnabled: Boolean = false
    private var adaptiveStrokeWidthEnabled: Boolean = false
    private var swipeUpToAddPageEnabled: Boolean = true
    private var showMiniMapEnabled: Boolean = true
    private var miniMapPosition: MiniMapPosition = MiniMapPosition.BOTTOM_RIGHT

    // Laser Pointer state (continuous document world coordinates so trails glide smoothly across PDF pages)
    private data class LaserSample(val worldX: Float, val worldY: Float, val timeMs: Long)
    private data class LaserSegment(val points: ArrayList<LaserSample> = ArrayList())
    private var laserMode: LaserMode = LaserMode.TRAIL
    private var laserColorArgb: Int = 0xFFFF1744.toInt()
    private var laserFadeSeconds: Float = 1.5f
    private val laserSegments = ArrayList<LaserSegment>()
    private var laserPointerDown: Boolean = false
    private var laserSmoothX: Float = 0f
    private var laserSmoothY: Float = 0f
    private var laserSmoothInitialized: Boolean = false

    // Audio-Synced Ink Replay state
    private var audioSyncOffsets: Map<String, Long>? = null
    private var audioPlayheadMs: Long = -1L

    // Selected rich element (TextBox / Table / Image / Shape) direct manipulation state
    private var selectedRichKind: SelectedRichKind? = null
    private var selectedRichPageId: String? = null
    private var selectedRichId: String? = null
    private var inlineEditingTextBoxId: String? = null
    private var inlineEditingTableCell: Triple<String, Int, Int>? = null
    private var richDragMode: Int = 0 // 0=none, 1=move, 2..9=8 resize handles (TL,T,TR,R,BR,B,BL,L), 10=rotate
    private var richDragStartScreen: Point2D? = null
    private var richDragOrigRect: Rect2D? = null
    private var richDragOrigRotation: Float = 0f
    private var richDragStartAngle: Float = 0f
    private var activeRotationBadgeDeg: Int? = null
    private var richDragMoved: Boolean = false
    private var richDragBeforeSnapshot: PageRichElements? = null

    // Physical Ruler & Protractor state
    private var ruler = RulerState(visible = false)
    private var rulerDimensionsInitialized = false
    private var draggingRulerBody = false
    private var rotatingRulerHandle = false
    private var resizingRulerHandle = false
    private var resizingRulerThickness = false
    private var rulerResizeStartLocalY = 0f
    private var rulerResizeStartThickness = 0f
    private var rulerTwoFingerActive = false
    private var rulerPinchPrevMidX = 0f
    private var rulerPinchPrevMidY = 0f
    private var rulerPinchPrevAngle = 0f
    private var rulerLastTouchX = 0f
    private var rulerLastTouchY = 0f
    private var rulerDragStartAngle = 0f
    private var rulerInitialAngle = 0f
    private var rulerLockedEdgeSign: Int = 0 // -1 = top edge, +1 = bottom edge
    private var rulerLinePageId: String? = null
    private var rulerLineStartPage: Point2D? = null
    private var rulerLineEndPage: Point2D? = null
    private var rulerLineEffectiveSize: Float = 4f
    private var rulerLineTool: ToolKind = ToolKind.FOUNTAIN

    // Live Highlighter Straight Line state (real-time straight line while dragging, no angle snap)
    private var straightHighlightPageId: String? = null
    private var straightHighlightStartPage: Point2D? = null
    private var straightHighlightEndPage: Point2D? = null
    private var straightHighlightEffectiveSize: Float = 16f

    // Dynamic real-time wet stroke pipeline (Fountain, Calligraphy, Ballpoint, Pencil + ruler collision)
    private var dynamicStrokePageId: String? = null
    private var dynamicStrokeTool: ToolKind = ToolKind.FOUNTAIN
    private var dynamicStrokeFamilyId: String = RawStrokeData.BRUSH_FOUNTAIN
    private var dynamicStrokeColorArgb: Int = 0xFF1A1C1E.toInt()
    private var dynamicStrokeWetColorArgb: Int = 0xFF1A1C1E.toInt()
    private var dynamicStrokeSize: Float = 4f
    private var dynamicStrokeToolType: StrokeToolType = StrokeToolType.STYLUS
    private var dynamicStrokeParams: BrushDynamicsParams = BrushDynamicsParams()
    private var dynamicStrokeStartMs: Long = 0L
    private val dynamicStrokePoints = ArrayList<StrokeSamplePoint>()
    private val dynamicRawPagePoints = ArrayList<Point2D>()
    private var dynamicStrokeStabilizer: RealTimeStrokeStabilizer? = null
    private var dynamicLastSafeScreenX: Float = 0f
    private var dynamicLastSafeScreenY: Float = 0f
    private var dynamicLastPressure: Float = 0.5f

    // Minimap pan & header reposition drag
    private var draggingMiniMap = false
    private var movingMiniMap = false
    private var miniMapMoveTouchDx = 0f
    private var miniMapMoveTouchDy = 0f
    private var miniMapRect = RectF()

    // Swipe-up-to-add-page overscroll accumulator
    private var bottomOverscrollAccum = 0f
    private var lastSwipeAddTriggerMs = 0L

    // Pending jumpToPage target when page list hasn't bound yet
    private var pendingJumpPageIndex: Int? = null

    // Active wet stroke tracking (Jetpack Ink fallback for Rainbow Pencil & freehand Highlighter)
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

    // Eraser gesture state (supports multi-page erasing & area selection eraser + cancel rollback)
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
    private val pendingDeletedShapesBackup = ArrayList<ShapeItem>()
    private val pendingDeletedQuotesBackup = ArrayList<QuoteMarkupItem>()

    // Unified Lasso gesture & multi-element selection state (strokes + shapes + text boxes + images)
    private var lassoPageId: String? = null
    private val lassoScreenPath = ArrayList<Point2D>()
    private val lassoPagePath = ArrayList<Point2D>()
    private var lassoRectStartPage: Point2D? = null
    private var lassoRectEndPage: Point2D? = null
    private var selectedPageId: String? = null
    private var selectedIds: Set<String> = emptySet() // selected stroke IDs
    private var selectedShapeIds: Set<String> = emptySet()
    private var selectedTextBoxIds: Set<String> = emptySet()
    private var selectedImageIds: Set<String> = emptySet()
    private var lassoDragMode: Int = 0 // 0=none, 1=move, 2=TL, 3=T, 4=TR, 5=R, 6=BR, 7=B, 8=BL, 9=L
    private var lassoDragActive: Boolean = false
    private var lassoDragPageId: String? = null
    private val lassoDragLiveMatrix = Matrix()
    private var lassoDragCurrentBox: Rect2D? = null
    private var cachedSelectionPageBounds: Rect2D? = null
    private var dragStartScreen: Point2D? = null
    private var lassoTapStartScreen: Point2D? = null
    private var lassoOrigPageBounds: Rect2D? = null
    private val dragBeforeTransforms = LinkedHashMap<String, DisplayTransform>()
    private val dragCurrentTransforms = LinkedHashMap<String, DisplayTransform>()
    private val dragBeforeShapes = LinkedHashMap<String, ShapeItem>()
    private val dragBeforeTextBoxes = LinkedHashMap<String, TextBoxItem>()
    private val dragBeforeImages = LinkedHashMap<String, ImageItem>()
    private var dragAccumDx: Float = 0f
    private var dragAccumDy: Float = 0f
    private var dragLastScaleX: Float = 1f
    private var dragLastScaleY: Float = 1f
    private var dragAnchorX: Float = 0f
    private var dragAnchorY: Float = 0f
    private var activeLassoScaleBadge: String? = null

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
        val drawnOnDark: Boolean = false,
    )

    init {
        BrushRegistry.init(context)
        wetInkView.textureBitmapStore = BrushRegistry.textureBitmapStore()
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
            val density = resources.displayMetrics.density.coerceAtLeast(1f)
            if (!hasFittedInitialViewport && pages.isNotEmpty()) {
                applyInitialCamera()
            }
            if (!ruler.visible) {
                val initLen = min(w * 0.72f, 340f * density).coerceAtLeast(180f * density)
                ruler = ruler.copy(
                    centerX = w * 0.5f,
                    centerY = h * 0.5f,
                    lengthPx = initLen,
                    thicknessPx = 56f * density,
                )
            }
            layoutMiniMapRect(w, h)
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
        val effectiveInfinite = unbounded || newPages.firstOrNull()?.paperSpec?.isInfinite == true
        val layoutChanged = isNewNote || viewport.isInfinite != effectiveInfinite || hasPageLayoutChanged(prevPages, newPages)
        if (layoutChanged) {
            viewport.setPages(newPages, unbounded)
        }

        richByPage.clear()
        for ((pid, rich) in newRichElements) {
            richByPage[pid] = rich
        }

        if (isNewNote) {
            boundNoteId = noteId
            pendingJumpPageIndex = null
            undoRedo.clear()
            pageCache.trimMemory()
            pageCache.clearStrokeCache()
            strokesByPage.clear()
            for ((pid, list) in newStrokes) {
                strokesByPage[pid] = list.toMutableList()
            }
            clearSelection()
            selectRichElement(null, null, null)
            laserSegments.clear()
            laserPointerDown = false
            laserSmoothInitialized = false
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
            var anyInvalidated = layoutChanged

            strokesByPage.keys.retainAll(validPageIds)
            for (p in newPages) {
                val existing = strokesByPage[p.id]
                val prevP = prevPageMap[p.id]
                var pageChanged = layersChanged || hasPageVisualChanged(prevP, p) || prevRichByPage[p.id] != richByPage[p.id]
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
            val pending = pendingJumpPageIndex
            if (pending != null && pending in newPages.indices) {
                pendingJumpPageIndex = null
                viewport.jumpToPage(pending)
                notifyViewportChanged()
                anyInvalidated = true
            }
            if (anyInvalidated) {
                dryView.invalidate()
                overlayView.invalidate()
            }
        }
    }

    private fun hasPageLayoutChanged(oldPages: List<PageModel>, newPages: List<PageModel>): Boolean {
        if (oldPages.size != newPages.size) return true
        for (i in oldPages.indices) {
            val a = oldPages[i]
            val b = newPages[i]
            if (a.id != b.id ||
                a.paperSpec != b.paperSpec ||
                a.orientation != b.orientation ||
                a.rotation != b.rotation ||
                a.unbounded != b.unbounded ||
                a.marginLeftPx != b.marginLeftPx ||
                a.marginTopPx != b.marginTopPx ||
                a.marginRightPx != b.marginRightPx ||
                a.marginBottomPx != b.marginBottomPx
            ) {
                return true
            }
        }
        return false
    }

    private fun hasPageVisualChanged(oldPage: PageModel?, newPage: PageModel): Boolean {
        if (oldPage == null) return true
        return oldPage.paperSpec != newPage.paperSpec ||
            oldPage.orientation != newPage.orientation ||
            oldPage.paperTheme != newPage.paperTheme ||
            oldPage.rotation != newPage.rotation ||
            oldPage.unbounded != newPage.unbounded ||
            oldPage.pdfPageIndex != newPage.pdfPageIndex ||
            oldPage.sourcePdfPath != newPage.sourcePdfPath ||
            oldPage.marginLeftPx != newPage.marginLeftPx ||
            oldPage.marginTopPx != newPage.marginTopPx ||
            oldPage.marginRightPx != newPage.marginRightPx ||
            oldPage.marginBottomPx != newPage.marginBottomPx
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
        newPressureSensitivity: Float = pressureSensitivity,
        newInkFlow: Float = inkFlow,
        newStrokeStability: Float = strokeStability,
        newCalligraphyNibAngleDeg: Float = calligraphyNibAngleDeg,
        newCalligraphyNibWidthRatio: Float = calligraphyNibWidthRatio,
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
        newStudyTapeColorArgb: Int = studyTapeColorArgb,
        newHighlighterPresetColorArgb: Int = highlighterPresetColorArgb,
        newHighlighterPresetSize: Float = highlighterPresetSize,
        newLaserMode: LaserMode = laserMode,
        newLaserColorArgb: Int = laserColorArgb,
        newLaserFadeSeconds: Float = laserFadeSeconds,
    ) {
        if (toolKind != ToolKind.LASSO && activeTool == ToolKind.LASSO) {
            clearSelection()
        }
        if (toolKind != ToolKind.LASER && activeTool == ToolKind.LASER) {
            laserPointerDown = false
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
        pressureSensitivity = newPressureSensitivity.coerceIn(0f, 1f)
        inkFlow = newInkFlow.coerceIn(0f, 1f)
        strokeStability = newStrokeStability.coerceIn(0f, 1f)
        calligraphyNibAngleDeg = newCalligraphyNibAngleDeg.coerceIn(-90f, 90f)
        calligraphyNibWidthRatio = newCalligraphyNibWidthRatio.coerceIn(0.1f, 1f)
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
        studyTapeColorArgb = newStudyTapeColorArgb
        highlighterPresetColorArgb = newHighlighterPresetColorArgb
        highlighterPresetSize = newHighlighterPresetSize
        laserMode = newLaserMode
        laserColorArgb = newLaserColorArgb
        laserFadeSeconds = newLaserFadeSeconds.coerceIn(0.5f, 6f)
        gestureRouter.activeTool = if (readingModeEnabled) ToolKind.HAND else toolKind
        gestureRouter.suppressInkLongPress = newHoldToErase
    }

    private fun currentBrushDynamicsParams(): BrushDynamicsParams = BrushDynamicsParams(
        pressureSensitivity = pressureSensitivity,
        inkFlow = inkFlow,
        stability = strokeStability,
        nibAngleDeg = calligraphyNibAngleDeg,
        nibWidthRatio = calligraphyNibWidthRatio,
        lineStyle = strokeLineStyle,
    )

    fun setAudioReplayState(syncOffsets: Map<String, Long>?, playheadMs: Long) {
        audioSyncOffsets = syncOffsets
        audioPlayheadMs = playheadMs
        dryView.invalidate()
    }

    fun selectRichElement(kind: SelectedRichKind?, pageId: String?, elementId: String?) {
        selectedRichKind = kind
        selectedRichPageId = pageId
        selectedRichId = elementId
        if (kind == null) {
            inlineEditingTextBoxId = null
            inlineEditingTableCell = null
        }
        activeRotationBadgeDeg = null
        overlayView.invalidate()
        dryView.invalidate()
        callbacks?.onRichElementSelected(kind, pageId, elementId, getSelectedRichScreenBounds())
    }

    /**
     * Marks a TextBox or Table cell as currently being edited inline in Compose so the dry canvas
     * suppresses duplicate underlying text drawing while keeping borders, fills, and handles crisp.
     */
    fun setInlineEditingTarget(textBoxId: String?, tableCell: Triple<String, Int, Int>?) {
        if (inlineEditingTextBoxId == textBoxId && inlineEditingTableCell == tableCell) return
        inlineEditingTextBoxId = textBoxId
        inlineEditingTableCell = tableCell
        dryView.invalidate()
        overlayView.invalidate()
    }

    fun getViewportZoom(): Float = viewport.zoom

    /**
     * Returns the `(pageId, pagePoint)` at the center of the user's current viewport so newly
     * inserted images, tables, stickers, and text boxes appear right where the user is looking
     * (including scrolled-down positions on infinite notes and zoomed-in PDF pages).
     */
    fun getViewportCenterPagePoint(): Pair<String, Point2D>? {
        if (pages.isEmpty() || width <= 0 || height <= 0) return null
        val cx = width * 0.5f
        val cy = height * 0.5f
        val pageId = viewport.findPageIdAtScreen(cx, cy)
            ?: pages.getOrNull(viewport.currentPageIndex())?.id
            ?: pages.firstOrNull()?.id
            ?: return null
        val pagePt = viewport.screenToPage(pageId, cx, cy) ?: return null
        return pageId to pagePt
    }

    fun getTableCellScreenRect(pageId: String, tableId: String, row: Int, col: Int): RectF? {
        val table = richByPage[pageId]?.tables?.firstOrNull { it.id == tableId } ?: return null
        val tr = viewport.pageToScreenTransform(pageId) ?: return null
        val rows = table.rows.coerceAtLeast(1)
        val cols = table.cols.coerceAtLeast(1)
        val r = row.coerceIn(0, rows - 1)
        val c = col.coerceIn(0, cols - 1)
        val rowH = table.height / rows
        val colW = table.width / cols
        val cellPageRect = Rect2D(
            table.x + c * colW,
            table.y + r * rowH,
            table.x + (c + 1) * colW,
            table.y + (r + 1) * rowH,
        )
        val sb = tr.mapBoundingBox(cellPageRect)
        return RectF(sb.left, sb.top, sb.right, sb.bottom)
    }

    /**
     * Immediately stages a newly inserted/updated rich element into the canvas before Compose runs
     * AndroidView.update, then selects it so its screen bounds and editing menu open on frame 1.
     */
    fun upsertAndSelectRichElement(
        textBox: TextBoxItem? = null,
        table: TableItem? = null,
        image: ImageItem? = null,
    ) {
        when {
            textBox != null -> {
                val cur = richByPage[textBox.pageId] ?: PageRichElements()
                richByPage[textBox.pageId] = cur.copy(
                    textBoxes = cur.textBoxes.filterNot { it.id == textBox.id } + textBox,
                )
                pageCache.invalidatePage(textBox.pageId)
                dryView.invalidate()
                selectRichElement(SelectedRichKind.TEXT_BOX, textBox.pageId, textBox.id)
            }
            table != null -> {
                val cur = richByPage[table.pageId] ?: PageRichElements()
                richByPage[table.pageId] = cur.copy(
                    tables = cur.tables.filterNot { it.id == table.id } + table,
                )
                pageCache.invalidatePage(table.pageId)
                dryView.invalidate()
                selectRichElement(SelectedRichKind.TABLE, table.pageId, table.id)
            }
            image != null -> {
                val cur = richByPage[image.pageId] ?: PageRichElements()
                richByPage[image.pageId] = cur.copy(
                    images = cur.images.filterNot { it.id == image.id } + image,
                )
                pageCache.invalidatePage(image.pageId)
                dryView.invalidate()
                selectRichElement(SelectedRichKind.IMAGE, image.pageId, image.id)
            }
        }
    }

    /**
     * Shifts all in-memory strokes on [pageId] by (dx, dy) when left/top extended margins change
     * so existing PDF annotations and drawings remain anchored over the original page content.
     * Returns the updated stroke list so the ViewModel can persist them atomically to Room.
     */
    fun shiftPageStrokesInMemory(pageId: String, dx: Float, dy: Float): List<RawStrokeData> {
        if (abs(dx) < 0.01f && abs(dy) < 0.01f) return emptyList()
        val list = strokesByPage[pageId] ?: return emptyList()
        if (list.isEmpty()) return emptyList()
        for (i in list.indices) {
            val s = list[i]
            val shifted = s.copy(transform = s.transform.translated(dx, dy))
            list[i] = shifted
            pageCache.invalidateStroke(shifted.id)
        }
        pageCache.invalidatePage(pageId)
        dryView.invalidate()
        overlayView.invalidate()
        return list.toList()
    }

    /**
     * Re-fits page width smoothly after margins expand so newly added margin space is visible immediately.
     */
    fun refitPageAfterMarginChange(pageIndex: Int) {
        if (pageIndex !in pages.indices || viewport.isInfinite) return
        viewport.fitPageWidth(pageIndex)
        dryView.invalidate()
        overlayView.invalidate()
        notifyViewportChanged()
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
            SelectedRichKind.IMAGE -> rich.images.firstOrNull { it.id == id }?.let { img ->
                val base = Rect2D(img.x, img.y, img.x + img.width, img.y + img.height)
                if (abs(img.rotationDeg) > 0.1f) {
                    DisplayTransform.fromRotationAround(img.rotationDeg, base.centerX, base.centerY)
                        .mapBoundingBox(base)
                } else {
                    base
                }
            }
            SelectedRichKind.SHAPE -> rich.shapes.firstOrNull { it.id == id }
                ?.let { Rect2D(min(it.startX, it.endX), min(it.startY, it.endY), max(it.startX, it.endX), max(it.startY, it.endY)) }
        } ?: return null
        val sb = tr.mapBoundingBox(pageRect)
        return RectF(sb.left, sb.top, sb.right, sb.bottom)
    }

    private fun getSelectedImageUnrotatedScreenRect(): Pair<RectF, Float>? {
        if (selectedRichKind != SelectedRichKind.IMAGE) return null
        val pid = selectedRichPageId ?: return null
        val id = selectedRichId ?: return null
        val img = richByPage[pid]?.images?.firstOrNull { it.id == id } ?: return null
        val tr = viewport.pageToScreenTransform(pid) ?: return null
        val sb = tr.mapBoundingBox(Rect2D(img.x, img.y, img.x + img.width, img.y + img.height))
        return RectF(sb.left, sb.top, sb.right, sb.bottom) to img.rotationDeg
    }

    fun getSelectionScreenBounds(): RectF? = computeSelectionScreenBounds()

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
        canvasInversionMode: CanvasInversionMode = if (darkInversion) CanvasInversionMode.FULL_SMART else CanvasInversionMode.OFF,
        pdfInversionMode: PdfInversionMode = PdfInversionMode.FOLLOW_CANVAS,
        miniMapPosition: MiniMapPosition = this.miniMapPosition,
        stylusButtonAction: StylusButtonAction = gestureRouter.stylusButtonAction,
        stylusSecondaryButtonAction: StylusButtonAction = gestureRouter.stylusSecondaryButtonAction,
    ) {
        val posChanged = this.miniMapPosition != miniMapPosition
        val needsRedraw = darkInversionEnabled != darkInversion ||
            this.canvasInversionMode != canvasInversionMode ||
            this.pdfInversionMode != pdfInversionMode ||
            showMiniMapEnabled != showMiniMap ||
            posChanged
        darkInversionEnabled = darkInversion
        this.canvasInversionMode = canvasInversionMode
        this.pdfInversionMode = pdfInversionMode
        readingModeEnabled = readingMode
        adaptiveStrokeWidthEnabled = adaptiveStrokeWidth
        swipeUpToAddPageEnabled = swipeUpToAddPage
        showMiniMapEnabled = showMiniMap
        if (posChanged && !movingMiniMap) {
            this.miniMapPosition = miniMapPosition
            if (width > 0 && height > 0) {
                layoutMiniMapRect(width, height)
            }
        }
        gestureRouter.stylusOnlyMode = stylusOnly
        gestureRouter.undoGestureEnabled = undoGestureEnabled
        gestureRouter.stylusButtonAction = stylusButtonAction
        gestureRouter.stylusSecondaryButtonAction = stylusSecondaryButtonAction
        gestureRouter.activeTool = if (readingMode) ToolKind.HAND else activeTool
        viewport.freeMovingPage = freeMovingPage
        viewport.dragResistance = dragResistance
        if (needsRedraw) {
            dryView.invalidate()
            overlayView.invalidate()
        }
    }

    fun setDarkInversion(enabled: Boolean) {
        val mode = if (enabled) CanvasInversionMode.FULL_SMART else CanvasInversionMode.OFF
        if (darkInversionEnabled == enabled && canvasInversionMode == mode) return
        darkInversionEnabled = enabled
        canvasInversionMode = mode
        dryView.invalidate()
    }

    fun inversionPolicyForPage(page: PageModel): PageInversionPolicy =
        PaperStylePainter.resolvePageInversion(page, canvasInversionMode, pdfInversionMode)

    /**
     * Smoothly pans the canvas upward when an inline-edited TextBox or Table cell sits beneath
     * the soft keyboard / bottom formatting bar so the user can always see what they are typing.
     */
    fun ensureScreenRectVisibleAbove(screenBottomLimitPx: Float, targetRect: RectF) {
        if (height <= 0 || screenBottomLimitPx <= 0f) return
        val marginPx = 24f * resources.displayMetrics.density.coerceAtLeast(1f)
        val overlap = targetRect.bottom - (screenBottomLimitPx - marginPx)
        if (overlap > 8f) {
            viewport.panBy(0f, -overlap)
            dryView.invalidate()
            overlayView.invalidate()
            notifyViewportChanged()
        }
    }

    fun setStylusOnly(enabled: Boolean) {
        gestureRouter.stylusOnlyMode = enabled
    }

    fun setRulerVisible(visible: Boolean) {
        if (ruler.visible == visible) return
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val initLen = if (width > 0) min(width * 0.72f, 340f * density).coerceAtLeast(RulerState.MIN_LENGTH_DP * density) else 320f * density
        val nextLen = if (!rulerDimensionsInitialized || ruler.lengthPx < 160f * density) initLen else ruler.lengthPx
        val nextThickness = if (!rulerDimensionsInitialized) 62f * density else ruler.clampedThickness(ruler.thicknessPx, density)
        rulerDimensionsInitialized = true
        ruler = ruler.copy(
            visible = visible,
            centerX = if (width > 0) width * 0.5f else ruler.centerX,
            centerY = if (height > 0) height * 0.5f else ruler.centerY,
            lengthPx = nextLen,
            thicknessPx = nextThickness,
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

    /** Records a rich-element mutation performed outside the canvas (e.g., ViewModel inserts/edits/deletes). */
    fun recordExternalRichMutation(
        pageId: String,
        before: PageRichElements,
        after: PageRichElements,
        coalesceKey: String? = null,
    ) {
        if (before == after) return
        undoRedo.recordAlreadyApplied(
            CanvasCommand.ReplaceRichElements(
                beforeByPage = mapOf(pageId to before),
                afterByPage = mapOf(pageId to after),
                coalesceKey = coalesceKey,
            ),
        )
        callbacks?.onHistoryStateChanged(undoRedo.canUndo, undoRedo.canRedo)
    }

    /** Atomically clears all strokes and rich elements on a page as a single undoable command. */
    fun clearPageAllContent(pageId: String) {
        val existingStrokes = strokesByPage[pageId]?.toList().orEmpty()
        val existingRich = richByPage[pageId] ?: PageRichElements()
        val hasRich = existingRich != PageRichElements()
        val cmds = ArrayList<CanvasCommand>(2)
        if (existingStrokes.isNotEmpty()) {
            cmds.add(CanvasCommand.DeleteStrokes(existingStrokes))
        }
        if (hasRich) {
            cmds.add(
                CanvasCommand.ReplaceRichElements(
                    beforeByPage = mapOf(pageId to existingRich),
                    afterByPage = mapOf(pageId to PageRichElements()),
                ),
            )
        }
        if (cmds.isEmpty()) {
            pageCache.invalidatePage(pageId)
            dryView.invalidate()
            return
        }
        val command = if (cmds.size == 1) cmds.first() else CanvasCommand.CompositeCommand(cmds)
        val delta = undoRedo.execute(command, strokesByPage, richByPage)
        handleMutationDelta(delta)
    }

    fun jumpToPage(pageIndex: Int) {
        if (pageIndex !in pages.indices) {
            pendingJumpPageIndex = pageIndex
            return
        }
        pendingJumpPageIndex = null
        viewport.jumpToPage(pageIndex)
        dryView.invalidate()
        overlayView.invalidate()
        notifyViewportChanged()
    }

    private fun cancelActiveWetInk() {
        cancelHoldToEraseTimer()
        holdEraseActive = false
        dynamicStrokePageId = null
        dynamicStrokePoints.clear()
        dynamicStrokeStabilizer = null
        currentWetStrokeId?.let { id ->
            wetInkView.cancelStroke(id)
            activeStrokeMeta.remove(id)
            currentWetStrokeId = null
        }
        straightHighlightPageId = null
        straightHighlightStartPage = null
        straightHighlightEndPage = null
        rulerLinePageId = null
        rulerLineStartPage = null
        rulerLineEndPage = null
        rulerLockedEdgeSign = 0
    }

    fun undo() {
        cancelActiveWetInk()
        val delta = undoRedo.undo(strokesByPage, richByPage) ?: return
        handleMutationDelta(delta)
    }

    fun redo() {
        cancelActiveWetInk()
        val delta = undoRedo.redo(strokesByPage, richByPage) ?: return
        handleMutationDelta(delta)
    }

    private fun totalSelectedCount(): Int =
        selectedIds.size + selectedShapeIds.size + selectedTextBoxIds.size + selectedImageIds.size

    fun deleteSelection() {
        val pageId = selectedPageId ?: return
        if (totalSelectedCount() == 0) return

        val cmds = ArrayList<CanvasCommand>(2)
        if (selectedIds.isNotEmpty()) {
            val targets = strokesByPage[pageId]?.filter { it.id in selectedIds }.orEmpty()
            if (targets.isNotEmpty()) {
                cmds.add(CanvasCommand.DeleteStrokes(targets))
            }
        }
        val rich = richByPage[pageId]
        val sIds = selectedShapeIds.toSet()
        val tbIds = selectedTextBoxIds.toSet()
        val imgIds = selectedImageIds.toSet()
        if (rich != null && (sIds.isNotEmpty() || tbIds.isNotEmpty() || imgIds.isNotEmpty())) {
            val afterRich = rich.copy(
                shapes = rich.shapes.filter { it.id !in sIds },
                textBoxes = rich.textBoxes.filter { it.id !in tbIds },
                images = rich.images.filter { it.id !in imgIds },
            )
            if (afterRich != rich) {
                cmds.add(
                    CanvasCommand.ReplaceRichElements(
                        beforeByPage = mapOf(pageId to rich),
                        afterByPage = mapOf(pageId to afterRich),
                    ),
                )
            }
        }
        if (cmds.isNotEmpty()) {
            val command = if (cmds.size == 1) cmds.first() else CanvasCommand.CompositeCommand(cmds)
            val delta = undoRedo.execute(command, strokesByPage, richByPage)
            handleMutationDelta(delta)
        }
        clearSelection()
    }

    fun computePageZOrderBounds(pageId: String): Pair<Long, Long> {
        var minZ = Long.MAX_VALUE
        var maxZ = Long.MIN_VALUE
        fun track(z: Long) {
            if (z < minZ) minZ = z
            if (z > maxZ) maxZ = z
        }
        for (s in strokesByPage[pageId].orEmpty()) track(s.effectiveZOrder())
        val rich = richByPage[pageId]
        if (rich != null) {
            for (img in rich.images) track(img.effectiveZOrder())
            for (sh in rich.shapes) track(sh.effectiveZOrder())
            for (tb in rich.textBoxes) track(tb.effectiveZOrder())
            for (tbl in rich.tables) track(tbl.effectiveZOrder())
            for (dl in rich.dualLinks) track(dl.effectiveZOrder())
        }
        val now = System.currentTimeMillis()
        if (minZ == Long.MAX_VALUE) minZ = now
        if (maxZ == Long.MIN_VALUE) maxZ = now
        return minZ to maxZ
    }

    fun nextZOrder(pageId: String): Long {
        val (_, maxZ) = computePageZOrderBounds(pageId)
        val candidate = max(System.currentTimeMillis(), maxZ + 1L)
        return if (candidate == 0L) 1L else candidate
    }

    fun bringSelectionToFront() {
        val pageId = selectedPageId ?: return
        if (totalSelectedCount() == 0) return
        reorderSelectionZOrder(pageId, toFront = true)
    }

    fun sendSelectionToBack() {
        val pageId = selectedPageId ?: return
        if (totalSelectedCount() == 0) return
        reorderSelectionZOrder(pageId, toFront = false)
    }

    private fun reorderSelectionZOrder(pageId: String, toFront: Boolean) {
        val (minZ, maxZ) = computePageZOrderBounds(pageId)
        val selStrokes = strokesByPage[pageId].orEmpty().filter { it.id in selectedIds }
        val rich = richByPage[pageId]
        val selShapes = rich?.shapes?.filter { it.id in selectedShapeIds }.orEmpty()
        val selTextBoxes = rich?.textBoxes?.filter { it.id in selectedTextBoxIds }.orEmpty()
        val selImages = rich?.images?.filter { it.id in selectedImageIds }.orEmpty()

        // Preserve relative z-order among all selected items
        data class SelRef(val kind: Int, val id: String, val curZ: Long)
        val ordered = ArrayList<SelRef>(selStrokes.size + selShapes.size + selTextBoxes.size + selImages.size)
        for (s in selStrokes) ordered.add(SelRef(0, s.id, s.effectiveZOrder()))
        for (sh in selShapes) ordered.add(SelRef(1, sh.id, sh.effectiveZOrder()))
        for (tb in selTextBoxes) ordered.add(SelRef(2, tb.id, tb.effectiveZOrder()))
        for (img in selImages) ordered.add(SelRef(3, img.id, img.effectiveZOrder()))
        if (ordered.isEmpty()) return
        ordered.sortBy { it.curZ }

        val baseZ = if (toFront) {
            max(System.currentTimeMillis(), maxZ + 1L)
        } else {
            minZ - ordered.size.toLong() - 1L
        }
        val assigned = HashMap<String, Long>(ordered.size)
        ordered.forEachIndexed { idx, ref ->
            var z = baseZ + idx
            if (z == 0L) z = if (toFront) 1L else -1L
            assigned["${ref.kind}:${ref.id}"] = z
        }

        val cmds = ArrayList<CanvasCommand>(2)
        if (selStrokes.isNotEmpty()) {
            val before = LinkedHashMap<String, Long>(selStrokes.size)
            val after = LinkedHashMap<String, Long>(selStrokes.size)
            for (s in selStrokes) {
                before[s.id] = s.zOrder
                after[s.id] = assigned["0:${s.id}"] ?: s.effectiveZOrder()
            }
            cmds.add(CanvasCommand.ReorderStrokesZOrder(pageId, before, after))
        }

        if (rich != null && (selShapes.isNotEmpty() || selTextBoxes.isNotEmpty() || selImages.isNotEmpty())) {
            val newShapes = rich.shapes.map { sh ->
                val nz = assigned["1:${sh.id}"]
                if (nz != null) sh.copy(zOrder = nz) else sh
            }
            val newTextBoxes = rich.textBoxes.map { tb ->
                val nz = assigned["2:${tb.id}"]
                if (nz != null) tb.copy(zOrder = nz) else tb
            }
            val newImages = rich.images.map { img ->
                val nz = assigned["3:${img.id}"]
                if (nz != null) img.copy(zOrder = nz) else img
            }
            val afterRich = rich.copy(shapes = newShapes, textBoxes = newTextBoxes, images = newImages)
            if (afterRich != rich) {
                cmds.add(
                    CanvasCommand.ReplaceRichElements(
                        beforeByPage = mapOf(pageId to rich),
                        afterByPage = mapOf(pageId to afterRich),
                    ),
                )
            }
        }
        if (cmds.isNotEmpty()) {
            val command = if (cmds.size == 1) cmds.first() else CanvasCommand.CompositeCommand(cmds)
            val delta = undoRedo.execute(command, strokesByPage, richByPage)
            handleMutationDelta(delta)
        }
    }

    fun reorderSingleRichElement(kind: SelectedRichKind, pageId: String, elementId: String, toFront: Boolean) {
        val rich = richByPage[pageId] ?: return
        val (minZ, maxZ) = computePageZOrderBounds(pageId)
        var targetZ = if (toFront) max(System.currentTimeMillis(), maxZ + 1L) else (minZ - 1L)
        if (targetZ == 0L) targetZ = if (toFront) 1L else -1L
        val afterRich = when (kind) {
            SelectedRichKind.IMAGE -> {
                val img = rich.images.firstOrNull { it.id == elementId } ?: return
                val updated = img.copy(zOrder = targetZ)
                rich.copy(images = rich.images.map { if (it.id == elementId) updated else it })
            }
            SelectedRichKind.SHAPE -> {
                val sh = rich.shapes.firstOrNull { it.id == elementId } ?: return
                val updated = sh.copy(zOrder = targetZ)
                rich.copy(shapes = rich.shapes.map { if (it.id == elementId) updated else it })
            }
            SelectedRichKind.TEXT_BOX -> {
                val tb = rich.textBoxes.firstOrNull { it.id == elementId } ?: return
                val updated = tb.copy(zOrder = targetZ)
                rich.copy(textBoxes = rich.textBoxes.map { if (it.id == elementId) updated else it })
            }
            SelectedRichKind.TABLE -> {
                val tbl = rich.tables.firstOrNull { it.id == elementId } ?: return
                val updated = tbl.copy(zOrder = targetZ)
                rich.copy(tables = rich.tables.map { if (it.id == elementId) updated else it })
            }
        }
        if (afterRich != rich) {
            val delta = undoRedo.execute(
                CanvasCommand.ReplaceRichElements(
                    beforeByPage = mapOf(pageId to rich),
                    afterByPage = mapOf(pageId to afterRich),
                ),
                strokesByPage,
                richByPage,
            )
            handleMutationDelta(delta)
        }
    }

    /** Returns (topWorldY, viewportHeightWorld, contentBottomWorldY) for vertical-scroll infinite notes. */
    fun getVerticalScrollMetrics(): Triple<Float, Float, Float> {
        val page = pages.firstOrNull() ?: return Triple(0f, 1200f, 2400f)
        val vis = viewport.visibleWorldRect()
        val topWorldY = vis.top.coerceAtLeast(0f)
        val vhWorld = vis.height.coerceAtLeast(200f)
        val baseH = page.resolvedSizeWithMargins().second.coerceAtLeast(2400f)
        val contentBottom = computePageContentBounds(page.id)?.bottom ?: 0f
        val effectiveBottom = max(baseH, max(contentBottom + vhWorld * 0.55f, topWorldY + vhWorld))
        return Triple(topWorldY, vhWorld, effectiveBottom)
    }

    fun scrollToVerticalWorldY(worldY: Float) {
        if (!viewport.isVerticalScroll) return
        viewport.scrollToVerticalWorldY(worldY)
        dryView.invalidate()
        overlayView.invalidate()
        notifyViewportChanged()
    }

    fun recolorSelection(colorArgb: Int) {
        val pageId = selectedPageId ?: return
        if (totalSelectedCount() == 0) return
        val page = pages.firstOrNull { it.id == pageId }
        val onDark = page != null && inversionPolicyForPage(page).isDarkBackground
        val cmds = ArrayList<CanvasCommand>(2)

        if (selectedIds.isNotEmpty()) {
            val before = LinkedHashMap<String, Int>()
            val after = LinkedHashMap<String, Int>()
            val beforeBehavior = LinkedHashMap<String, Map<String, Float>>()
            val afterBehavior = LinkedHashMap<String, Map<String, Float>>()
            for (s in strokesByPage[pageId].orEmpty()) {
                if (s.id in selectedIds) {
                    before[s.id] = s.brushColorArgb
                    after[s.id] = colorArgb
                    beforeBehavior[s.id] = s.behaviorParams
                    afterBehavior[s.id] = if (onDark) {
                        s.behaviorParams + (RawStrokeData.PARAM_DRAWN_ON_DARK to 1f)
                    } else {
                        s.behaviorParams - RawStrokeData.PARAM_DRAWN_ON_DARK
                    }
                }
            }
            if (before.isNotEmpty()) {
                cmds.add(CanvasCommand.RecolorStrokes(pageId, before, after, beforeBehavior, afterBehavior))
            }
        }

        val rich = richByPage[pageId]
        if (rich != null && (selectedShapeIds.isNotEmpty() || selectedTextBoxIds.isNotEmpty())) {
            val newShapesList = rich.shapes.map { sh ->
                if (sh.id in selectedShapeIds) {
                    val fillAlpha = (sh.fillColorArgb ushr 24) and 0xFF
                    val nextFill = if (fillAlpha > 0) (colorArgb and 0x00FFFFFF) or (fillAlpha shl 24) else 0
                    sh.copy(
                        strokeColorArgb = colorArgb,
                        fillColorArgb = nextFill,
                        drawnOnDark = onDark,
                    )
                } else {
                    sh
                }
            }
            val newTextBoxList = rich.textBoxes.map { tb ->
                if (tb.id in selectedTextBoxIds) {
                    tb.copy(textColorArgb = colorArgb, drawnOnDark = onDark)
                } else {
                    tb
                }
            }
            val afterRich = rich.copy(shapes = newShapesList, textBoxes = newTextBoxList)
            if (afterRich != rich) {
                cmds.add(
                    CanvasCommand.ReplaceRichElements(
                        beforeByPage = mapOf(pageId to rich),
                        afterByPage = mapOf(pageId to afterRich),
                    ),
                )
            }
        }
        if (cmds.isNotEmpty()) {
            val command = if (cmds.size == 1) cmds.first() else CanvasCommand.CompositeCommand(cmds)
            val delta = undoRedo.execute(command, strokesByPage, richByPage)
            handleMutationDelta(delta)
        }
    }

    fun duplicateSelection() {
        val pageId = selectedPageId ?: return
        if (totalSelectedCount() == 0) return
        val offset = 32f
        val now = System.currentTimeMillis()
        var nextZ = nextZOrder(pageId)
        val cmds = ArrayList<CanvasCommand>(2)

        val newStrokeIds = LinkedHashSet<String>()
        if (selectedIds.isNotEmpty()) {
            val clonedStrokes = strokesByPage[pageId].orEmpty()
                .filter { it.id in selectedIds }
                .sortedBy { it.effectiveZOrder() }
                .map { s ->
                    val nid = UUID.randomUUID().toString()
                    newStrokeIds.add(nid)
                    val z = nextZ++
                    s.copy(
                        id = nid,
                        creationTimeMs = now,
                        zOrder = z,
                        transform = s.transform.translated(offset, offset),
                    )
                }
            if (clonedStrokes.isNotEmpty()) {
                cmds.add(CanvasCommand.AddStrokes(clonedStrokes))
            }
        }

        val newShapeIds = LinkedHashSet<String>()
        val newTextBoxIds = LinkedHashSet<String>()
        val newImageIds = LinkedHashSet<String>()
        val rich = richByPage[pageId]
        if (rich != null && (selectedShapeIds.isNotEmpty() || selectedTextBoxIds.isNotEmpty() || selectedImageIds.isNotEmpty())) {
            val addedShapes = rich.shapes.filter { it.id in selectedShapeIds }.sortedBy { it.effectiveZOrder() }.map { sh ->
                val nid = UUID.randomUUID().toString()
                newShapeIds.add(nid)
                sh.copy(
                    id = nid,
                    startX = sh.startX + offset,
                    startY = sh.startY + offset,
                    endX = sh.endX + offset,
                    endY = sh.endY + offset,
                    createdAt = now,
                    zOrder = nextZ++,
                )
            }
            val addedTextBoxes = rich.textBoxes.filter { it.id in selectedTextBoxIds }.sortedBy { it.effectiveZOrder() }.map { tb ->
                val nid = UUID.randomUUID().toString()
                newTextBoxIds.add(nid)
                tb.copy(id = nid, x = tb.x + offset, y = tb.y + offset, createdAt = now, zOrder = nextZ++)
            }
            val addedImages = rich.images.filter { it.id in selectedImageIds }.sortedBy { it.effectiveZOrder() }.map { img ->
                val nid = UUID.randomUUID().toString()
                newImageIds.add(nid)
                img.copy(id = nid, x = img.x + offset, y = img.y + offset, createdAt = now, zOrder = nextZ++)
            }
            if (addedShapes.isNotEmpty() || addedTextBoxes.isNotEmpty() || addedImages.isNotEmpty()) {
                val afterRich = rich.copy(
                    shapes = rich.shapes + addedShapes,
                    textBoxes = rich.textBoxes + addedTextBoxes,
                    images = rich.images + addedImages,
                )
                cmds.add(
                    CanvasCommand.ReplaceRichElements(
                        beforeByPage = mapOf(pageId to rich),
                        afterByPage = mapOf(pageId to afterRich),
                    ),
                )
            }
        }
        if (cmds.isNotEmpty()) {
            val command = if (cmds.size == 1) cmds.first() else CanvasCommand.CompositeCommand(cmds)
            val delta = undoRedo.execute(command, strokesByPage, richByPage)
            handleMutationDelta(delta)
        }

        selectedIds = newStrokeIds
        selectedShapeIds = newShapeIds
        selectedTextBoxIds = newTextBoxIds
        selectedImageIds = newImageIds
        callbacks?.onSelectionChanged(totalSelectedCount())
        overlayView.invalidate()
    }

    fun copySelectionToClipboard(): Boolean {
        val pageId = selectedPageId ?: return false
        val bounds = computeSelectionPageBounds() ?: return false
        val strokes = strokesByPage[pageId].orEmpty().filter { it.id in selectedIds }
        val rich = richByPage[pageId]
        val shapes = rich?.shapes?.filter { it.id in selectedShapeIds }.orEmpty()
        val textBoxes = rich?.textBoxes?.filter { it.id in selectedTextBoxIds }.orEmpty()
        val images = rich?.images?.filter { it.id in selectedImageIds }.orEmpty()
        if (strokes.isEmpty() && shapes.isEmpty() && textBoxes.isEmpty() && images.isEmpty()) return false
        CanvasClipboardStore.set(
            CanvasClipboardPayload.LassoGroupPayload(
                originBounds = bounds,
                strokes = strokes,
                shapes = shapes,
                textBoxes = textBoxes,
                images = images,
            ),
        )
        return true
    }

    fun cutSelectionToClipboard(): Boolean {
        if (!copySelectionToClipboard()) return false
        deleteSelection()
        return true
    }

    fun renderSelectionAsTransparentBitmap(maxSidePx: Int = 1024): Bitmap? {
        val pageId = selectedPageId ?: return null
        val bounds = computeSelectionPageBounds()?.expanded(12f) ?: return null
        if (bounds.width < 2f || bounds.height < 2f) return null
        val scale = (maxSidePx.toFloat() / max(bounds.width, bounds.height)).coerceIn(0.25f, 2f)
        val bmpW = (bounds.width * scale).toInt().coerceAtLeast(1)
        val bmpH = (bounds.height * scale).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.scale(scale, scale)
        canvas.translate(-bounds.left, -bounds.top)

        val rich = richByPage[pageId]
        val selectedRich = if (rich != null) {
            PageRichElements(
                images = rich.images.filter { it.id in selectedImageIds },
                shapes = rich.shapes.filter { it.id in selectedShapeIds },
                textBoxes = rich.textBoxes.filter { it.id in selectedTextBoxIds },
            )
        } else {
            PageRichElements()
        }
        val selStrokes = strokesByPage[pageId].orEmpty().filter { it.id in selectedIds }
        val visibleIds = layers.filter { it.visible }.mapTo(LinkedHashSet()) { it.id }
        pageCache.drawUnifiedCanvasElements(
            canvas = canvas,
            strokes = selStrokes,
            richElements = selectedRich,
            visibleLayerIds = visibleIds,
            layerOrder = layers.map { it.id },
            inversionPolicy = PageInversionPolicy.NONE,
            canvasScale = scale,
        )
        return bmp
    }

    fun pasteClipboardAt(pageId: String, pageX: Float, pageY: Float): Boolean {
        val payload = CanvasClipboardStore.current ?: return false
        val now = System.currentTimeMillis()
        var nextZ = nextZOrder(pageId)
        val targetLayer = activeLayerId.ifEmpty { layers.firstOrNull()?.id.orEmpty() }
        val rich = richByPage[pageId] ?: PageRichElements()

        return when (payload) {
            is CanvasClipboardPayload.TextBoxPayload -> {
                val tb = payload.item.copy(
                    id = UUID.randomUUID().toString(),
                    pageId = pageId,
                    layerId = targetLayer,
                    x = (pageX - payload.item.width * 0.5f).coerceAtLeast(16f),
                    y = (pageY - payload.item.height * 0.5f).coerceAtLeast(16f),
                    isLocked = false,
                    createdAt = now,
                    zOrder = nextZ,
                )
                val afterRich = rich.copy(textBoxes = rich.textBoxes + tb)
                val delta = undoRedo.execute(
                    CanvasCommand.ReplaceRichElements(
                        beforeByPage = mapOf(pageId to rich),
                        afterByPage = mapOf(pageId to afterRich),
                    ),
                    strokesByPage,
                    richByPage,
                )
                handleMutationDelta(delta)
                selectRichElement(SelectedRichKind.TEXT_BOX, pageId, tb.id)
                true
            }
            is CanvasClipboardPayload.TablePayload -> {
                val tbl = payload.item.copy(
                    id = UUID.randomUUID().toString(),
                    pageId = pageId,
                    layerId = targetLayer,
                    x = (pageX - payload.item.width * 0.5f).coerceAtLeast(16f),
                    y = (pageY - payload.item.height * 0.5f).coerceAtLeast(16f),
                    isLocked = false,
                    createdAt = now,
                    zOrder = nextZ,
                )
                val afterRich = rich.copy(tables = rich.tables + tbl)
                val delta = undoRedo.execute(
                    CanvasCommand.ReplaceRichElements(
                        beforeByPage = mapOf(pageId to rich),
                        afterByPage = mapOf(pageId to afterRich),
                    ),
                    strokesByPage,
                    richByPage,
                )
                handleMutationDelta(delta)
                selectRichElement(SelectedRichKind.TABLE, pageId, tbl.id)
                true
            }
            is CanvasClipboardPayload.ImagePayload -> {
                val img = payload.item.copy(
                    id = UUID.randomUUID().toString(),
                    pageId = pageId,
                    layerId = targetLayer,
                    x = (pageX - payload.item.width * 0.5f).coerceAtLeast(16f),
                    y = (pageY - payload.item.height * 0.5f).coerceAtLeast(16f),
                    isLocked = false,
                    createdAt = now,
                    zOrder = nextZ,
                )
                val afterRich = rich.copy(images = rich.images + img)
                val delta = undoRedo.execute(
                    CanvasCommand.ReplaceRichElements(
                        beforeByPage = mapOf(pageId to rich),
                        afterByPage = mapOf(pageId to afterRich),
                    ),
                    strokesByPage,
                    richByPage,
                )
                handleMutationDelta(delta)
                selectRichElement(SelectedRichKind.IMAGE, pageId, img.id)
                true
            }
            is CanvasClipboardPayload.LassoGroupPayload -> {
                val dx = pageX - payload.originBounds.centerX
                val dy = pageY - payload.originBounds.centerY
                val cmds = ArrayList<CanvasCommand>(2)
                val pastedStrokeIds = LinkedHashSet<String>()
                if (payload.strokes.isNotEmpty()) {
                    val cloned = payload.strokes.sortedBy { it.effectiveZOrder() }.map { s ->
                        val nid = UUID.randomUUID().toString()
                        pastedStrokeIds.add(nid)
                        s.copy(
                            id = nid,
                            pageId = pageId,
                            layerId = targetLayer,
                            creationTimeMs = now,
                            zOrder = nextZ++,
                            transform = s.transform.translated(dx, dy),
                        )
                    }
                    cmds.add(CanvasCommand.AddStrokes(cloned))
                }
                val addedShapes = payload.shapes.sortedBy { it.effectiveZOrder() }.map { sh ->
                    sh.copy(
                        id = UUID.randomUUID().toString(),
                        pageId = pageId,
                        layerId = targetLayer,
                        startX = sh.startX + dx,
                        startY = sh.startY + dy,
                        endX = sh.endX + dx,
                        endY = sh.endY + dy,
                        createdAt = now,
                        zOrder = nextZ++,
                    )
                }
                val addedTextBoxes = payload.textBoxes.sortedBy { it.effectiveZOrder() }.map { tb ->
                    tb.copy(
                        id = UUID.randomUUID().toString(),
                        pageId = pageId,
                        layerId = targetLayer,
                        x = tb.x + dx,
                        y = tb.y + dy,
                        createdAt = now,
                        zOrder = nextZ++,
                    )
                }
                val addedImages = payload.images.sortedBy { it.effectiveZOrder() }.map { img ->
                    img.copy(
                        id = UUID.randomUUID().toString(),
                        pageId = pageId,
                        layerId = targetLayer,
                        x = img.x + dx,
                        y = img.y + dy,
                        createdAt = now,
                        zOrder = nextZ++,
                    )
                }
                if (addedShapes.isNotEmpty() || addedTextBoxes.isNotEmpty() || addedImages.isNotEmpty()) {
                    val afterRich = rich.copy(
                        shapes = rich.shapes + addedShapes,
                        textBoxes = rich.textBoxes + addedTextBoxes,
                        images = rich.images + addedImages,
                    )
                    cmds.add(
                        CanvasCommand.ReplaceRichElements(
                            beforeByPage = mapOf(pageId to rich),
                            afterByPage = mapOf(pageId to afterRich),
                        ),
                    )
                }
                if (cmds.isNotEmpty()) {
                    val command = if (cmds.size == 1) cmds.first() else CanvasCommand.CompositeCommand(cmds)
                    val delta = undoRedo.execute(command, strokesByPage, richByPage)
                    handleMutationDelta(delta)
                }
                selectedPageId = pageId
                selectedIds = pastedStrokeIds
                selectedShapeIds = addedShapes.mapTo(LinkedHashSet()) { it.id }
                selectedTextBoxIds = addedTextBoxes.mapTo(LinkedHashSet()) { it.id }
                selectedImageIds = addedImages.mapTo(LinkedHashSet()) { it.id }
                cachedSelectionPageBounds = null
                callbacks?.onSelectionChanged(totalSelectedCount())
                overlayView.invalidate()
                true
            }
        }
    }

    fun clearSelection() {
        val wasDragActive = lassoDragActive
        val prevDragPage = lassoDragPageId
        selectedPageId = null
        selectedIds = emptySet()
        selectedShapeIds = emptySet()
        selectedTextBoxIds = emptySet()
        selectedImageIds = emptySet()
        lassoPageId = null
        lassoTapStartScreen = null
        lassoScreenPath.clear()
        lassoPagePath.clear()
        lassoDragMode = 0
        lassoOrigPageBounds = null
        lassoDragActive = false
        lassoDragPageId = null
        lassoDragCurrentBox = null
        lassoDragLiveMatrix.reset()
        cachedSelectionPageBounds = null
        dragAccumDx = 0f
        dragAccumDy = 0f
        dragLastScaleX = 1f
        dragLastScaleY = 1f
        activeLassoScaleBadge = null
        dragBeforeTransforms.clear()
        dragCurrentTransforms.clear()
        dragBeforeShapes.clear()
        dragBeforeTextBoxes.clear()
        dragBeforeImages.clear()
        if (wasDragActive) {
            prevDragPage?.let { pageCache.invalidatePage(it) }
            dryView.invalidate()
        }
        callbacks?.onSelectionChanged(0)
        overlayView.invalidate()
    }

    private fun resolvePdfBitmap(page: PageModel): Bitmap? =
        pagePdfBitmapProvider?.invoke(page)
            ?: if (page.pdfPageIndex >= 0) pdfPageBitmapProvider?.invoke(page.pdfPageIndex) else null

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
        val visibleIds = layers.filter { it.visible }.mapTo(LinkedHashSet()) { it.id }
        val order = layers.map { it.id }
        val pageStrokes = strokesByPage[page.id].orEmpty()
        val pageRich = richByPage[page.id] ?: PageRichElements()

        if (page.paperSpec.isInfinite) {
            val (fallbackW, fallbackH) = page.resolvedSize()
            val contentBounds = computePageContentBounds(page.id, visibleIds)
            val exportRect = if (contentBounds != null) {
                if (page.paperSpec.isVerticalScroll) {
                    Rect2D(0f, 0f, fallbackW, maxOf(fallbackH * 0.5f, contentBounds.bottom + 80f))
                } else {
                    contentBounds.expanded(80f)
                }
            } else {
                Rect2D(0f, 0f, fallbackW, fallbackH)
            }
            val scale = (maxSidePx.toFloat() / max(exportRect.width, exportRect.height).coerceAtLeast(1f)).coerceAtMost(1.25f)
            val bmpW = (exportRect.width * scale).toInt().coerceAtLeast(1)
            val bmpH = (exportRect.height * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            canvas.translate(-exportRect.left, -exportRect.top)
            if (withBackground) {
                PaperStylePainter.drawTiledPaperBackground(
                    canvas = canvas,
                    worldLeft = exportRect.left,
                    worldTop = exportRect.top,
                    worldRight = exportRect.right,
                    worldBottom = exportRect.bottom,
                    theme = page.paperTheme,
                    darkInvert = false,
                    zoom = scale,
                    isVerticalScroll = page.paperSpec.isVerticalScroll,
                    verticalPageWidth = fallbackW,
                )
            }
            if (withElements) {
                pageCache.drawUnifiedCanvasElements(
                    canvas = canvas,
                    strokes = pageStrokes,
                    richElements = pageRich,
                    visibleLayerIds = visibleIds,
                    layerOrder = order,
                    inversionPolicy = PageInversionPolicy.NONE,
                    canvasScale = scale,
                )
            }
            return bitmap
        }

        val (pageW, pageH) = if (includeMargins) page.resolvedSizeWithMargins() else page.resolvedSize()
        val (fullW, fullH) = page.resolvedSizeWithMargins()
        val scale = (maxSidePx.toFloat() / max(pageW, pageH)).coerceAtMost(1.25f)
        val bmpW = (pageW * scale).toInt().coerceAtLeast(1)
        val bmpH = (pageH * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        if (!includeMargins && page.hasExtendedMargins()) {
            canvas.translate(-page.marginLeftPx, -page.marginTopPx)
        }
        val pdfBmp = resolvePdfBitmap(page)
        pageCache.drawPageDirect(
            canvas = canvas,
            pageW = fullW,
            pageH = fullH,
            page = page,
            strokes = pageStrokes,
            richElements = pageRich,
            pdfPageBitmap = pdfBmp,
            visibleLayerIds = visibleIds,
            layerOrder = order,
            inversionPolicy = PageInversionPolicy.NONE,
            withBackground = withBackground,
            withElements = withElements,
            canvasScale = scale,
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
        cancelHoldToEraseTimer()
        zoomTileRunnable?.let { removeCallbacks(it) }
        zoomTileRunnable = null
        gestureRouter.cancelLongPressTimer()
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
        // 3. Direct move / 8-handle resize / rotation of a selected Text Box, Table, Image, or Shape
        if (!readingModeEnabled && selectedRichKind != null && handleSelectedRichTouch(event)) {
            return true
        }
        return gestureRouter.onTouchEvent(event)
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        if (!readingModeEnabled && gestureRouter.onHoverOrGenericMotion(event)) {
            return true
        }
        return super.onHoverEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (!readingModeEnabled && gestureRouter.onHoverOrGenericMotion(event)) {
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun handleSelectedRichTouch(event: MotionEvent): Boolean {
        val kind = selectedRichKind ?: return false
        val pid = selectedRichPageId ?: return false
        val id = selectedRichId ?: return false
        val rich = richByPage[pid] ?: return false
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val handleHitRadius = 22f * density

        val isLocked = when (kind) {
            SelectedRichKind.TEXT_BOX -> rich.textBoxes.firstOrNull { it.id == id }?.isLocked == true
            SelectedRichKind.TABLE -> rich.tables.firstOrNull { it.id == id }?.isLocked == true
            SelectedRichKind.IMAGE -> rich.images.firstOrNull { it.id == id }?.isLocked == true
            SelectedRichKind.SHAPE -> false
        }

        val imgScreenPair = if (kind == SelectedRichKind.IMAGE) getSelectedImageUnrotatedScreenRect() else null
        val box = imgScreenPair?.first ?: getSelectedRichScreenBounds() ?: return false
        val rotDeg = imgScreenPair?.second ?: 0f

        val x = event.x
        val y = event.y

        // Transform touch into local unrotated screen coords for rotated images
        val localPt = if (abs(rotDeg) > 0.1f) {
            val rad = Math.toRadians(-rotDeg.toDouble())
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val rx = x - box.centerX()
            val ry = y - box.centerY()
            Point2D(box.centerX() + rx * cosA - ry * sinA, box.centerY() + rx * sinA + ry * cosA)
        } else {
            Point2D(x, y)
        }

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
                    // Check bottom rotation handle for IMAGE first
                    if (kind == SelectedRichKind.IMAGE) {
                        val rotX = box.centerX()
                        val rotY = box.bottom + 28f * density
                        if (hypot((localPt.x - rotX).toDouble(), (localPt.y - rotY).toDouble()) <= handleHitRadius * 1.1f) {
                            hitMode = 10
                        }
                    }
                    if (hitMode == 0) {
                        handles.forEachIndexed { idx, h ->
                            if (hypot((localPt.x - h.x).toDouble(), (localPt.y - h.y).toDouble()) <= handleHitRadius) {
                                hitMode = idx + 2
                            }
                        }
                    }
                    val gripX = box.left - 14f * density
                    val gripY = box.top - 14f * density
                    if (hitMode == 0 && hypot((localPt.x - gripX).toDouble(), (localPt.y - gripY).toDouble()) <= handleHitRadius) {
                        hitMode = 1
                    }
                }
                if (hitMode == 0 && box.contains(localPt.x, localPt.y)) {
                    hitMode = 1
                }
                if (hitMode == 0) {
                    selectRichElement(null, null, null)
                    return false
                }
                val origRect = when (kind) {
                    SelectedRichKind.TEXT_BOX -> rich.textBoxes.firstOrNull { it.id == id }
                        ?.let { Rect2D(it.x, it.y, it.x + it.width, it.y + it.height) }
                    SelectedRichKind.TABLE -> rich.tables.firstOrNull { it.id == id }
                        ?.let { Rect2D(it.x, it.y, it.x + it.width, it.y + it.height) }
                    SelectedRichKind.IMAGE -> rich.images.firstOrNull { it.id == id }
                        ?.let { Rect2D(it.x, it.y, it.x + it.width, it.y + it.height) }
                    SelectedRichKind.SHAPE -> rich.shapes.firstOrNull { it.id == id }
                        ?.let { Rect2D(it.startX, it.startY, it.endX, it.endY) }
                } ?: return false

                richDragMode = hitMode
                richDragStartScreen = Point2D(x, y)
                richDragOrigRect = origRect
                richDragOrigRotation = rotDeg
                richDragStartAngle = Math.toDegrees(atan2((y - box.centerY()).toDouble(), (x - box.centerX()).toDouble())).toFloat()
                richDragMoved = false
                richDragBeforeSnapshot = rich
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

                val zoom = viewport.zoom.coerceAtLeast(0.15f)
                val screenDx = x - start.x
                val screenDy = y - start.y

                if (kind == SelectedRichKind.IMAGE && richDragMode == 10) {
                    val curAngle = Math.toDegrees(atan2((y - box.centerY()).toDouble(), (x - box.centerX()).toDouble())).toFloat()
                    var nextAngle = (richDragOrigRotation + (curAngle - richDragStartAngle)) % 360f
                    if (nextAngle < 0f) nextAngle += 360f
                    // Snap to nearest 15° increment within ±4°
                    val nearest15 = (nextAngle / 15f).roundToInt() * 15f
                    if (abs(nextAngle - nearest15) <= 4f) {
                        nextAngle = nearest15 % 360f
                    }
                    activeRotationBadgeDeg = nextAngle.roundToInt() % 360
                    val updatedList = rich.images.map { img ->
                        if (img.id == id) img.copy(rotationDeg = nextAngle) else img
                    }
                    richByPage[pid] = rich.copy(images = updatedList)
                    pageCache.invalidatePage(pid)
                    dryView.invalidate()
                    overlayView.invalidate()
                    callbacks?.onRichElementSelected(kind, pid, id, getSelectedRichScreenBounds())
                    return true
                }

                // For resize on rotated image, project delta onto local image axes
                val (dx, dy) = if (kind == SelectedRichKind.IMAGE && richDragMode in 2..9 && abs(richDragOrigRotation) > 0.1f) {
                    val rad = Math.toRadians(-richDragOrigRotation.toDouble())
                    val cosA = cos(rad).toFloat()
                    val sinA = sin(rad).toFloat()
                    ((screenDx * cosA - screenDy * sinA) / zoom) to ((screenDx * sinA + screenDy * cosA) / zoom)
                } else {
                    (screenDx / zoom) to (screenDy / zoom)
                }

                val minW = when (kind) {
                    SelectedRichKind.TABLE -> 160f
                    SelectedRichKind.IMAGE -> 48f
                    SelectedRichKind.SHAPE -> 16f
                    SelectedRichKind.TEXT_BOX -> 90f
                }
                val minH = when (kind) {
                    SelectedRichKind.TABLE -> 90f
                    SelectedRichKind.IMAGE -> 48f
                    SelectedRichKind.SHAPE -> 16f
                    SelectedRichKind.TEXT_BOX -> 54f
                }

                if (kind == SelectedRichKind.SHAPE) {
                    val normOrig = orig.normalized()
                    var l = normOrig.left
                    var t = normOrig.top
                    var r = normOrig.right
                    var b = normOrig.bottom
                    when (richDragMode) {
                        1 -> { l += dx; r += dx; t += dy; b += dy }
                        2 -> { l = min(normOrig.right - minW, normOrig.left + dx); t = min(normOrig.bottom - minH, normOrig.top + dy) }
                        3 -> { t = min(normOrig.bottom - minH, normOrig.top + dy) }
                        4 -> { r = max(normOrig.left + minW, normOrig.right + dx); t = min(normOrig.bottom - minH, normOrig.top + dy) }
                        5 -> { r = max(normOrig.left + minW, normOrig.right + dx) }
                        6 -> { r = max(normOrig.left + minW, normOrig.right + dx); b = max(normOrig.top + minH, normOrig.bottom + dy) }
                        7 -> { b = max(normOrig.top + minH, normOrig.bottom + dy) }
                        8 -> { l = min(normOrig.right - minW, normOrig.left + dx); b = max(normOrig.top + minH, normOrig.bottom + dy) }
                        9 -> { l = min(normOrig.right - minW, normOrig.left + dx) }
                    }
                    val flipX = orig.left > orig.right
                    val flipY = orig.top > orig.bottom
                    val updatedList = rich.shapes.map { sh ->
                        if (sh.id == id) {
                            sh.copy(
                                startX = if (flipX) r else l,
                                startY = if (flipY) b else t,
                                endX = if (flipX) l else r,
                                endY = if (flipY) t else b,
                            )
                        } else {
                            sh
                        }
                    }
                    richByPage[pid] = rich.copy(shapes = updatedList)
                } else {
                    var l = orig.left
                    var t = orig.top
                    var r = orig.right
                    var b = orig.bottom
                    val preserveAspect = kind == SelectedRichKind.IMAGE &&
                        (rich.images.firstOrNull { it.id == id }?.lockAspectRatio == true) &&
                        richDragMode in setOf(2, 4, 6, 8)
                    val aspect = (orig.width / orig.height.coerceAtLeast(1f)).coerceIn(0.1f, 10f)

                    when (richDragMode) {
                        1 -> { l += dx; r += dx; t += dy; b += dy }
                        2 -> {
                            l = min(orig.right - minW, orig.left + dx)
                            t = if (preserveAspect) orig.bottom - (orig.right - l) / aspect else min(orig.bottom - minH, orig.top + dy)
                        }
                        3 -> { t = min(orig.bottom - minH, orig.top + dy) }
                        4 -> {
                            r = max(orig.left + minW, orig.right + dx)
                            t = if (preserveAspect) orig.bottom - (r - orig.left) / aspect else min(orig.bottom - minH, orig.top + dy)
                        }
                        5 -> { r = max(orig.left + minW, orig.right + dx) }
                        6 -> {
                            r = max(orig.left + minW, orig.right + dx)
                            b = if (preserveAspect) orig.top + (r - orig.left) / aspect else max(orig.top + minH, orig.bottom + dy)
                        }
                        7 -> { b = max(orig.top + minH, orig.bottom + dy) }
                        8 -> {
                            l = min(orig.right - minW, orig.left + dx)
                            b = if (preserveAspect) orig.top + (orig.right - l) / aspect else max(orig.top + minH, orig.bottom + dy)
                        }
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
                        SelectedRichKind.IMAGE -> {
                            val updatedList = rich.images.map { img ->
                                if (img.id == id) img.copy(x = l, y = t, width = (r - l).coerceAtLeast(minW), height = (b - t).coerceAtLeast(minH)) else img
                            }
                            richByPage[pid] = rich.copy(images = updatedList)
                        }
                        SelectedRichKind.SHAPE -> Unit
                    }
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
                val beforeSnap = richDragBeforeSnapshot
                richDragMode = 0
                richDragStartScreen = null
                richDragOrigRect = null
                activeRotationBadgeDeg = null
                richDragMoved = false
                richDragBeforeSnapshot = null

                val curRich = richByPage[pid] ?: return true
                if (wasMoved && !isLocked) {
                    if (beforeSnap != null && beforeSnap != curRich) {
                        undoRedo.recordAlreadyApplied(
                            CanvasCommand.ReplaceRichElements(
                                beforeByPage = mapOf(pid to beforeSnap),
                                afterByPage = mapOf(pid to curRich),
                            ),
                        )
                        callbacks?.onHistoryStateChanged(undoRedo.canUndo, undoRedo.canRedo)
                    }
                    when (kind) {
                        SelectedRichKind.TEXT_BOX -> curRich.textBoxes.firstOrNull { it.id == id }?.let { callbacks?.onTextBoxUpdated(it) }
                        SelectedRichKind.TABLE -> curRich.tables.firstOrNull { it.id == id }?.let { callbacks?.onTableUpdated(it) }
                        SelectedRichKind.IMAGE -> curRich.images.firstOrNull { it.id == id }?.let { callbacks?.onImageUpdated(it) }
                        SelectedRichKind.SHAPE -> curRich.shapes.firstOrNull { it.id == id }?.let { callbacks?.onShapeUpdated(it) }
                    }
                } else if (!wasMoved) {
                    when (kind) {
                        SelectedRichKind.TEXT_BOX -> curRich.textBoxes.firstOrNull { it.id == id }?.let { callbacks?.onTextBoxTapped(it) }
                        SelectedRichKind.TABLE -> curRich.tables.firstOrNull { it.id == id }?.let { tbl ->
                            val rows = tbl.rows.coerceAtLeast(1)
                            val cols = tbl.cols.coerceAtLeast(1)
                            val relX = ((localPt.x - box.left) / box.width().coerceAtLeast(1f)).coerceIn(0f, 0.9999f)
                            val relY = ((localPt.y - box.top) / box.height().coerceAtLeast(1f)).coerceIn(0f, 0.9999f)
                            val tappedCol = (relX * cols).toInt().coerceIn(0, cols - 1)
                            val tappedRow = (relY * rows).toInt().coerceIn(0, rows - 1)
                            callbacks?.onTableCellTapped(tbl, tappedRow, tappedCol)
                            callbacks?.onTableTapped(tbl)
                        }
                        SelectedRichKind.IMAGE -> curRich.images.firstOrNull { it.id == id }?.let { callbacks?.onImageTapped(it) }
                        SelectedRichKind.SHAPE -> Unit
                    }
                }
                overlayView.invalidate()
                callbacks?.onRichElementSelected(kind, pid, id, getSelectedRichScreenBounds())
                return true
            }
        }
        return false
    }

    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean = true

    private fun miniMapHeaderHeightPx(density: Float = resources.displayMetrics.density.coerceAtLeast(1f)): Float =
        20f * density

    private fun layoutMiniMapRect(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val mapW = 134f * density
        val mapH = 148f * density
        val marginSide = 14f * density
        val marginTop = 18f * density
        val marginBottom = 22f * density
        val left: Float
        val top: Float
        when (miniMapPosition) {
            MiniMapPosition.TOP_LEFT -> {
                left = marginSide
                top = marginTop
            }
            MiniMapPosition.TOP -> {
                left = (w - mapW) * 0.5f
                top = marginTop
            }
            MiniMapPosition.TOP_RIGHT -> {
                left = w - mapW - marginSide
                top = marginTop
            }
            MiniMapPosition.LEFT -> {
                left = marginSide
                top = (h - mapH) * 0.5f
            }
            MiniMapPosition.RIGHT -> {
                left = w - mapW - marginSide
                top = (h - mapH) * 0.5f
            }
            MiniMapPosition.BOTTOM_LEFT -> {
                left = marginSide
                top = h - mapH - marginBottom
            }
            MiniMapPosition.BOTTOM -> {
                left = (w - mapW) * 0.5f
                top = h - mapH - marginBottom
            }
            MiniMapPosition.BOTTOM_RIGHT -> {
                left = w - mapW - marginSide
                top = h - mapH - marginBottom
            }
        }
        val clampedL = left.coerceIn(marginSide * 0.5f, (w - mapW - marginSide * 0.5f).coerceAtLeast(0f))
        val clampedT = top.coerceIn(marginTop * 0.5f, (h - mapH - marginBottom * 0.5f).coerceAtLeast(0f))
        miniMapRect.set(clampedL, clampedT, clampedL + mapW, clampedT + mapH)
    }

    private fun snapMiniMapToNearestPosition(): MiniMapPosition {
        if (width <= 0 || height <= 0) return miniMapPosition
        val cx = miniMapRect.centerX() / width.toFloat()
        val cy = miniMapRect.centerY() / height.toFloat()
        val horiz = when {
            cx < 0.33f -> 0
            cx > 0.67f -> 2
            else -> 1
        }
        val vert = when {
            cy < 0.33f -> 0
            cy > 0.67f -> 2
            else -> 1
        }
        return when (vert) {
            0 -> when (horiz) {
                0 -> MiniMapPosition.TOP_LEFT
                2 -> MiniMapPosition.TOP_RIGHT
                else -> MiniMapPosition.TOP
            }
            2 -> when (horiz) {
                0 -> MiniMapPosition.BOTTOM_LEFT
                2 -> MiniMapPosition.BOTTOM_RIGHT
                else -> MiniMapPosition.BOTTOM
            }
            else -> when (horiz) {
                0 -> MiniMapPosition.LEFT
                2 -> MiniMapPosition.RIGHT
                else -> if (cy < 0.5f) MiniMapPosition.TOP else MiniMapPosition.BOTTOM
            }
        }
    }

    private fun handleMiniMapTouch(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val headerHitH = (miniMapHeaderHeightPx(density) + 6f * density)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (miniMapRect.contains(x, y)) {
                    if (y <= miniMapRect.top + headerHitH) {
                        movingMiniMap = true
                        miniMapMoveTouchDx = x - miniMapRect.left
                        miniMapMoveTouchDy = y - miniMapRect.top
                        overlayView.invalidate()
                        return true
                    }
                    draggingMiniMap = true
                    panCameraFromMiniMap(x, y)
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (movingMiniMap) {
                    val mapW = miniMapRect.width()
                    val mapH = miniMapRect.height()
                    val newLeft = (x - miniMapMoveTouchDx).coerceIn(4f * density, (width - mapW - 4f * density).coerceAtLeast(0f))
                    val newTop = (y - miniMapMoveTouchDy).coerceIn(4f * density, (height - mapH - 4f * density).coerceAtLeast(0f))
                    miniMapRect.set(newLeft, newTop, newLeft + mapW, newTop + mapH)
                    overlayView.invalidate()
                    return true
                }
                if (draggingMiniMap) {
                    panCameraFromMiniMap(x, y)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (movingMiniMap) {
                    movingMiniMap = false
                    val snapped = snapMiniMapToNearestPosition()
                    miniMapPosition = snapped
                    layoutMiniMapRect(width, height)
                    overlayView.invalidate()
                    DebugTraceLogger.log("Canvas", "miniMapMoved", "position=${snapped.name}")
                    callbacks?.onMiniMapPositionChanged(snapped)
                    return true
                }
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
        val headerH = miniMapHeaderHeightPx()
        val bodyTop = miniMapRect.top + headerH
        val bodyH = (miniMapRect.bottom - bodyTop).coerceAtLeast(1f)
        val fx = ((sx - miniMapRect.left) / miniMapRect.width().coerceAtLeast(1f)).coerceIn(0f, 1f)
        val fy = ((sy - bodyTop) / bodyH).coerceIn(0f, 1f)
        val worldX = bounds.left + fx * bounds.width
        val worldY = bounds.top + fy * bounds.height
        viewport.centerOnWorldPoint(worldX, worldY)
        dryView.invalidate()
        overlayView.invalidate()
        notifyViewportChanged()
    }

    private fun handleRulerTouch(event: MotionEvent): Boolean {
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val action = event.actionMasked

        // Two-finger move & rotate gesture directly on or near the ruler
        if (event.pointerCount >= 2 && (action == MotionEvent.ACTION_POINTER_DOWN || rulerTwoFingerActive)) {
            val x0 = event.getX(0)
            val y0 = event.getY(0)
            val x1 = event.getX(1)
            val y1 = event.getY(1)
            val midX = (x0 + x1) * 0.5f
            val midY = (y0 + y1) * 0.5f
            val angle = Math.toDegrees(atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())).toFloat()
            if (action == MotionEvent.ACTION_POINTER_DOWN) {
                val hitMargin = 28f * density
                if (ruler.isPointInsideBody(x0, y0, hitMargin) ||
                    ruler.isPointInsideBody(x1, y1, hitMargin) ||
                    draggingRulerBody
                ) {
                    rulerTwoFingerActive = true
                    draggingRulerBody = false
                    rotatingRulerHandle = false
                    resizingRulerHandle = false
                    resizingRulerThickness = false
                    rulerPinchPrevMidX = midX
                    rulerPinchPrevMidY = midY
                    rulerPinchPrevAngle = angle
                    return true
                }
            } else if (rulerTwoFingerActive) {
                if (action == MotionEvent.ACTION_MOVE) {
                    val dMidX = midX - rulerPinchPrevMidX
                    val dMidY = midY - rulerPinchPrevMidY
                    var dAngle = angle - rulerPinchPrevAngle
                    while (dAngle > 180f) dAngle -= 360f
                    while (dAngle < -180f) dAngle += 360f
                    ruler = ruler.copy(
                        centerX = ruler.centerX + dMidX,
                        centerY = ruler.centerY + dMidY,
                        angleDeg = ruler.snappedAngle(ruler.angleDeg + dAngle, snapToleranceDeg = 2.0f),
                    )
                    rulerPinchPrevMidX = midX
                    rulerPinchPrevMidY = midY
                    rulerPinchPrevAngle = angle
                    overlayView.invalidate()
                    return true
                } else if (action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    rulerTwoFingerActive = false
                    return true
                }
            }
        }
        if (rulerTwoFingerActive && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
            rulerTwoFingerActive = false
            return true
        }

        val x = event.x
        val y = event.y
        val rotHandle = ruler.rotateHandleScreen(density)
        val resizeHandle = ruler.resizeHandleScreen(density)
        val thicknessHandle = ruler.thicknessHandleScreen(density)
        val handleHitRadius = 26f * density

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                // 1. Length / 2D Resize handle (right end of ruler)
                val distResize = hypot((x - resizeHandle.x).toDouble(), (y - resizeHandle.y).toDouble()).toFloat()
                if (distResize <= handleHitRadius) {
                    val local = ruler.toLocal(x, y)
                    resizingRulerHandle = true
                    rulerResizeStartLocalY = local.y
                    rulerResizeStartThickness = ruler.thicknessPx
                    overlayView.invalidate()
                    return true
                }
                // 2. Thickness Resize handle (left end of ruler: swipe vertically to make thicker/thinner)
                val distThick = hypot((x - thicknessHandle.x).toDouble(), (y - thicknessHandle.y).toDouble()).toFloat()
                if (distThick <= handleHitRadius) {
                    val local = ruler.toLocal(x, y)
                    resizingRulerThickness = true
                    rulerResizeStartLocalY = local.y
                    rulerResizeStartThickness = ruler.thicknessPx
                    overlayView.invalidate()
                    return true
                }
                // 3. Rotate handle
                val distRot = hypot((x - rotHandle.x).toDouble(), (y - rotHandle.y).toDouble()).toFloat()
                if (distRot <= handleHitRadius) {
                    rotatingRulerHandle = true
                    rulerDragStartAngle = Math.toDegrees(atan2((y - ruler.centerY).toDouble(), (x - ruler.centerX).toDouble())).toFloat()
                    rulerInitialAngle = ruler.angleDeg
                    overlayView.invalidate()
                    return true
                }
                // 4. Middle body drag moves the ruler (never draws ink underneath).
                // Leave a thin 6dp inner lip for ink tools so touching right along the ruler edge snaps cleanly.
                val local = ruler.toLocal(x, y)
                val halfL = ruler.lengthPx * 0.5f
                val halfT = ruler.thicknessPx * 0.5f
                val innerYThreshold = if (activeTool.isInkTool && !readingModeEnabled) {
                    (halfT - 6f * density).coerceAtLeast(halfT * 0.55f)
                } else {
                    halfT
                }
                if (abs(local.x) <= halfL && abs(local.y) <= innerYThreshold) {
                    draggingRulerBody = true
                    rulerLastTouchX = x
                    rulerLastTouchY = y
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (resizingRulerHandle) {
                    val local = ruler.toLocal(x, y)
                    val minLen = RulerState.MIN_LENGTH_DP * density
                    val maxLen = max(width.toFloat(), height.toFloat()).coerceAtLeast(400f * density) * 0.92f
                    val newLen = ((abs(local.x) + 24f * density) * 2f).coerceIn(minLen, maxLen)
                    // Also allow diagonal/vertical swipe on the resize handle (beyond 14dp deadzone) to adjust thickness smoothly
                    val dy = local.y - rulerResizeStartLocalY
                    val deadzone = 14f * density
                    val nextThick = if (abs(dy) > deadzone) {
                        val effDy = if (dy > 0f) dy - deadzone else dy + deadzone
                        ruler.clampedThickness(rulerResizeStartThickness + effDy * 2f, density)
                    } else {
                        ruler.thicknessPx
                    }
                    ruler = ruler.copy(lengthPx = newLen, thicknessPx = nextThick)
                    overlayView.invalidate()
                    return true
                }
                if (resizingRulerThickness) {
                    val local = ruler.toLocal(x, y)
                    val dy = local.y - rulerResizeStartLocalY
                    val nextThick = ruler.clampedThickness(rulerResizeStartThickness + dy * 2f, density)
                    ruler = ruler.copy(thicknessPx = nextThick)
                    overlayView.invalidate()
                    return true
                }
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
                if (rotatingRulerHandle || draggingRulerBody || resizingRulerHandle || resizingRulerThickness) {
                    rotatingRulerHandle = false
                    draggingRulerBody = false
                    resizingRulerHandle = false
                    resizingRulerThickness = false
                    overlayView.invalidate()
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
        if (swipeUpToAddPageEnabled && !viewport.isInfinite && atBottomBefore && dy < -4f) {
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

    fun pageToScreen(pageId: String, pageX: Float, pageY: Float): Point2D? {
        val transform = viewport.pageToScreenTransform(pageId) ?: return null
        return transform.mapPoint(pageX, pageY)
    }

    fun screenToPage(pageId: String, screenX: Float, screenY: Float): Point2D? =
        viewport.screenToPage(pageId, screenX, screenY)

    override fun onSingleTap(screenX: Float, screenY: Float): Boolean {
        val pageId = viewport.findPageIdAtScreen(screenX, screenY) ?: return false
        val pagePt = viewport.screenToPage(pageId, screenX, screenY) ?: return false
        val effectiveTool = if (readingModeEnabled) ToolKind.STUDY_TAPE else ToolKind.HAND
        if (tryHandleElementTap(pageId, pagePt, effectiveTool)) return true
        return callbacks?.onTryFollowPdfLink(pageId, pagePt.x, pagePt.y) == true
    }

    override fun onDoubleTap(screenX: Float, screenY: Float) {
        viewport.toggleDoubleTapFitWidth(screenX, screenY)
        dryView.invalidate()
        overlayView.invalidate()
        notifyViewportChanged()
    }

    override fun onLongPress(screenX: Float, screenY: Float) {
        val pageId = viewport.findPageIdAtScreen(screenX, screenY) ?: return
        val pagePt = viewport.screenToPage(pageId, screenX, screenY) ?: return
        if (!readingModeEnabled && activeTool == ToolKind.SHAPE) {
            val rich = richByPage[pageId]
            if (rich != null) {
                val hitShape = rich.shapes.asReversed().firstOrNull { sh ->
                    StrokeMaskEngine.hitTestShape(sh, pagePt, pagePt, 18f) ||
                        Rect2D(
                            min(sh.startX, sh.endX),
                            min(sh.startY, sh.endY),
                            max(sh.startX, sh.endX),
                            max(sh.startY, sh.endY),
                        ).expanded(10f).contains(pagePt.x, pagePt.y)
                }
                if (hitShape != null) {
                    selectRichElement(SelectedRichKind.SHAPE, pageId, hitShape.id)
                    return
                }
            }
        }
        callbacks?.onPageLongPressed(pageId, pagePt.x, pagePt.y, screenX, screenY)
    }

    override fun shouldSuppressLongPress(): Boolean =
        activeTool == ToolKind.LASSO && lassoDragMode != 0

    override fun onStylusButtonTrigger(action: StylusButtonAction) {
        if (!readingModeEnabled) {
            callbacks?.onStylusButtonTrigger(action)
        }
    }

    override fun onToolDown(event: MotionEvent, pointerId: Int, predicted: MotionEvent?, toolOverride: ToolKind?) {
        if (readingModeEnabled) return
        val tool = toolOverride ?: activeTool
        val idx = event.findPointerIndex(pointerId).takeIf { it >= 0 } ?: 0
        val sx = event.getX(idx)
        val sy = event.getY(idx)
        val pageId = viewport.findPageIdAtScreen(sx, sy) ?: pages.getOrNull(viewport.currentPageIndex())?.id ?: return
        val pagePt = viewport.screenToPage(pageId, sx, sy)

        // Check tap on interactive rich elements (Study Tape reveal/hide, Dual Link jump, TextBox/Table/Image select)
        if (pagePt != null && (tool == ToolKind.HAND || tool == ToolKind.TEXT_BOX || tool == ToolKind.STUDY_TAPE)) {
            if (tryHandleElementTap(pageId, pagePt, tool)) return
        }

        // Ruler straightedge snapping & body-blocking when drawing with an ink tool!
        if (tool.isInkTool && ruler.visible) {
            val density = resources.displayMetrics.density.coerceAtLeast(1f)
            val snapped = ruler.snapToEdgeWithSide(sx, sy, snapMarginPx = 22f * density)
            if (snapped != null) {
                val (edgeSign, snappedScreen) = snapped
                val snappedPage = viewport.screenToPage(pageId, snappedScreen.x, snappedScreen.y)
                if (snappedPage != null) {
                    val baseRulerSize = if (tool == ToolKind.HIGHLIGHTER && activeTool != ToolKind.HIGHLIGHTER) {
                        highlighterPresetSize
                    } else {
                        activeBrushSize
                    }
                    rulerLockedEdgeSign = edgeSign
                    rulerLinePageId = pageId
                    rulerLineStartPage = snappedPage
                    rulerLineEndPage = snappedPage
                    rulerLineTool = tool
                    rulerLineEffectiveSize = if (adaptiveStrokeWidthEnabled) {
                        (baseRulerSize / viewport.zoom.coerceIn(0.4f, 4f)).coerceIn(1.2f, 48f)
                    } else {
                        baseRulerSize
                    }
                    overlayView.invalidate()
                    return
                }
            } else if (ruler.isPointInsideBody(sx, sy)) {
                // Strokes starting on the ruler body are blocked and never draw underneath
                return
            }
        }

        when {
            tool == ToolKind.LASER -> {
                val worldPt = viewport.screenToWorld(sx, sy)
                laserPointerDown = true
                laserSmoothX = worldPt.x
                laserSmoothY = worldPt.y
                laserSmoothInitialized = true
                val now = System.currentTimeMillis()
                if (laserMode == LaserMode.SPOTLIGHT) {
                    laserSegments.clear()
                }
                val seg = LaserSegment()
                seg.points.add(LaserSample(worldPt.x, worldPt.y, now))
                laserSegments.add(seg)
                if (laserSegments.size > 16) laserSegments.removeAt(0)
                overlayView.invalidate()
            }

            tool.isInkTool -> {
                val transform = viewport.pageToScreenTransform(pageId) ?: return
                val page = pages.firstOrNull { it.id == pageId } ?: return
                val drawnOnDark = inversionPolicyForPage(page).isDarkBackground
                val isHighlighterOverride = tool == ToolKind.HIGHLIGHTER && activeTool != ToolKind.HIGHLIGHTER
                val strokeColor = if (isHighlighterOverride) highlighterPresetColorArgb else activeColorArgb
                val baseBrushSize = if (isHighlighterOverride) highlighterPresetSize else activeBrushSize
                // Active wet ink ALWAYS renders in the exact color selected in the toolbar (never inverted!)
                val wetColor = strokeColor
                val effectiveSize = if (adaptiveStrokeWidthEnabled) {
                    (baseBrushSize / viewport.zoom.coerceIn(0.4f, 4f)).coerceIn(1.2f, 48f)
                } else {
                    baseBrushSize
                }

                // Live straight-line highlighter (stays straight while dragging at any angle!)
                if (tool == ToolKind.HIGHLIGHTER && highlighterStraightLine && pagePt != null) {
                    straightHighlightPageId = pageId
                    straightHighlightStartPage = pagePt
                    straightHighlightEndPage = pagePt
                    straightHighlightEffectiveSize = effectiveSize.coerceAtLeast(6f)
                    overlayView.invalidate()
                    return
                }

                val familyId = BrushRegistry.brushFamilyIdFor(
                    toolKind = tool,
                    lineStyle = strokeLineStyle,
                    pencilMode = pencilMode,
                    highlighterTipStyle = highlighterTipStyle,
                )

                // Use real-time dynamic stroke pipeline for Fountain, Calligraphy, Ballpoint, Pencil (single color)
                // so pressure sensitivity, ink flow, real-time stability, calligraphy nib angle, and ruler sliding work identically wet & dry!
                val useDynamicPipeline = pagePt != null && BrushDynamics.supportsDynamicRendering(familyId)
                if (useDynamicPipeline && pagePt != null) {
                    val rawToolType = when (event.getToolType(idx)) {
                        MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER -> StrokeToolType.STYLUS
                        MotionEvent.TOOL_TYPE_FINGER -> StrokeToolType.TOUCH
                        MotionEvent.TOOL_TYPE_MOUSE -> StrokeToolType.MOUSE
                        else -> StrokeToolType.UNKNOWN
                    }
                    val params = currentBrushDynamicsParams()
                    val remappedP = BrushDynamics.remapStylusPressure(
                        rawPressure = event.getPressure(idx),
                        sensitivity = params.pressureSensitivity,
                        toolType = rawToolType,
                        isFirstSample = true,
                    )
                    val unitsPerDp = (resources.displayMetrics.density.coerceAtLeast(1f) / viewport.zoom.coerceAtLeast(0.15f))
                    val stabilizer = RealTimeStrokeStabilizer(params.stability, unitsPerDp = unitsPerDp)
                    val (fx, fy, fp) = stabilizer.filter(pagePt.x, pagePt.y, remappedP, timestampMs = event.eventTime)

                    dynamicStrokePageId = pageId
                    dynamicStrokeTool = tool
                    dynamicStrokeFamilyId = familyId
                    dynamicStrokeColorArgb = activeColorArgb
                    dynamicStrokeWetColorArgb = wetColor
                    dynamicStrokeSize = effectiveSize
                    dynamicStrokeToolType = rawToolType
                    dynamicStrokeParams = params
                    dynamicStrokeStartMs = System.currentTimeMillis()
                    dynamicStrokeStabilizer = stabilizer
                    dynamicLastSafeScreenX = sx
                    dynamicLastSafeScreenY = sy
                    dynamicLastPressure = fp
                    dynamicStrokePoints.clear()
                    dynamicRawPagePoints.clear()
                    dynamicRawPagePoints.add(pagePt)
                    dynamicStrokePoints.add(
                        StrokeSamplePoint(
                            x = fx,
                            y = fy,
                            elapsedTimeMs = 0L,
                            pressure = fp,
                            tiltRadians = event.getAxisValue(MotionEvent.AXIS_TILT, idx),
                            orientationRadians = event.getOrientation(idx),
                        ),
                    )

                    // Schedule Hold-to-Erase timer if enabled
                    cancelHoldToEraseTimer()
                    holdEraseActive = false
                    if (holdToEraseEnabled) {
                        holdStartScreen = Point2D(sx, sy)
                        val holdDelayMs = (750L - (holdToEraseSensitivity.coerceIn(0f, 1f) * 500L)).toLong().coerceIn(220L, 800L)
                        val runnable = Runnable {
                            dynamicStrokePageId = null
                            dynamicStrokePoints.clear()
                            dynamicRawPagePoints.clear()
                            dynamicStrokeStabilizer = null
                            holdEraseActive = true
                            startEraserGesture(pageId, pagePt, sx, sy, forceStrokeOrPixel = true)
                        }
                        holdEraseRunnable = runnable
                        postDelayed(runnable, holdDelayMs)
                    }
                    overlayView.invalidate()
                    return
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
                    brushFamilyId = familyId,
                    originalColorArgb = strokeColor,
                    toolKind = tool,
                    drawnOnDark = drawnOnDark,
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
                val density = resources.displayMetrics.density.coerceAtLeast(1f)
                val handleHitR = 22f * density
                var hitMode = 0
                if (lassoMode != LassoMode.SNIP && existingBox != null) {
                    // Top-left move grip badge (always easy to grab even for compact selections)
                    val gripX = existingBox.left - 14f * density
                    val gripY = existingBox.top - 14f * density
                    if (hypot((sx - gripX).toDouble(), (sy - gripY).toDouble()) <= handleHitR) {
                        hitMode = 1
                    }
                    if (hitMode == 0) {
                        val handles = listOf(
                            Point2D(existingBox.left, existingBox.top), // 2: TL (uniform)
                            Point2D(existingBox.centerX(), existingBox.top), // 3: T (vertical)
                            Point2D(existingBox.right, existingBox.top), // 4: TR (uniform)
                            Point2D(existingBox.right, existingBox.centerY()), // 5: R (horizontal)
                            Point2D(existingBox.right, existingBox.bottom), // 6: BR (uniform)
                            Point2D(existingBox.centerX(), existingBox.bottom), // 7: B (vertical)
                            Point2D(existingBox.left, existingBox.bottom), // 8: BL (uniform)
                            Point2D(existingBox.left, existingBox.centerY()), // 9: L (horizontal)
                        )
                        var bestDist = handleHitR.toDouble()
                        handles.forEachIndexed { hIdx, h ->
                            val d = hypot((sx - h.x).toDouble(), (sy - h.y).toDouble())
                            if (d <= bestDist) {
                                bestDist = d
                                hitMode = hIdx + 2
                            }
                        }
                    }
                    if (hitMode == 0) {
                        val moveForgiveness = 8f * density
                        if (sx in (existingBox.left - moveForgiveness)..(existingBox.right + moveForgiveness) &&
                            sy in (existingBox.top - moveForgiveness)..(existingBox.bottom + moveForgiveness)
                        ) {
                            hitMode = 1
                        }
                    }
                }
                if (hitMode != 0) {
                    gestureRouter.cancelLongPressTimer()
                    lassoDragMode = hitMode
                    dragStartScreen = Point2D(sx, sy)
                    val origBounds = computeSelectionPageBounds()
                    lassoOrigPageBounds = origBounds
                    lassoDragCurrentBox = origBounds
                    dragAccumDx = 0f
                    dragAccumDy = 0f
                    dragLastScaleX = 1f
                    dragLastScaleY = 1f
                    dragAnchorX = origBounds?.centerX ?: 0f
                    dragAnchorY = origBounds?.centerY ?: 0f
                    activeLassoScaleBadge = null
                    dragBeforeTransforms.clear()
                    dragCurrentTransforms.clear()
                    dragBeforeShapes.clear()
                    dragBeforeTextBoxes.clear()
                    dragBeforeImages.clear()
                    val pid = selectedPageId
                    if (pid != null) {
                        for (s in strokesByPage[pid].orEmpty()) {
                            if (s.id in selectedIds) {
                                dragBeforeTransforms[s.id] = s.transform
                                dragCurrentTransforms[s.id] = s.transform
                            }
                        }
                        val rich = richByPage[pid]
                        if (rich != null) {
                            for (sh in rich.shapes) if (sh.id in selectedShapeIds) dragBeforeShapes[sh.id] = sh
                            for (tb in rich.textBoxes) if (tb.id in selectedTextBoxIds) dragBeforeTextBoxes[tb.id] = tb
                            for (img in rich.images) if (img.id in selectedImageIds) dragBeforeImages[img.id] = img
                        }
                        // Activate zero-lag GPU overlay drag: record static background RenderNode ONCE excluding selected items
                        lassoDragActive = true
                        lassoDragPageId = pid
                        lassoDragLiveMatrix.reset()
                        dryView.invalidate()
                        overlayView.invalidate()
                    }
                } else {
                    clearSelection()
                    lassoPageId = pageId
                    lassoTapStartScreen = Point2D(sx, sy)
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

    override fun onToolMove(event: MotionEvent, pointerId: Int, predicted: MotionEvent?, toolOverride: ToolKind?) {
        if (readingModeEnabled) return
        val tool = if (holdEraseActive) ToolKind.ERASER else (toolOverride ?: activeTool)
        val idx = event.findPointerIndex(pointerId).takeIf { it >= 0 } ?: 0
        val sx = event.getX(idx)
        val sy = event.getY(idx)

        if (rulerLinePageId != null && rulerLineStartPage != null) {
            val pid = rulerLinePageId!!
            val projected = ruler.projectOntoLockedEdge(sx, sy, rulerLockedEdgeSign)
            rulerLineEndPage = viewport.screenToPage(pid, projected.x, projected.y)
            overlayView.invalidate()
            return
        }

        if (straightHighlightPageId != null && straightHighlightStartPage != null) {
            val pid = straightHighlightPageId!!
            val safeScreen = if (ruler.visible) {
                val startScreen = viewport.pageToScreenTransform(pid)?.mapPoint(straightHighlightStartPage!!.x, straightHighlightStartPage!!.y)
                if (startScreen != null) {
                    ruler.resolveBodyCollision(startScreen.x, startScreen.y, sx, sy)
                } else {
                    Point2D(sx, sy)
                }
            } else {
                Point2D(sx, sy)
            }
            straightHighlightEndPage = viewport.screenToPage(pid, safeScreen.x, safeScreen.y)
            overlayView.invalidate()
            return
        }

        when {
            tool == ToolKind.LASER -> {
                val now = System.currentTimeMillis()
                if (laserMode == LaserMode.SPOTLIGHT) {
                    val worldPt = viewport.screenToWorld(sx, sy)
                    laserSegments.clear()
                    laserSegments.add(LaserSegment(arrayListOf(LaserSample(worldPt.x, worldPt.y, now))))
                } else {
                    val activeSeg = laserSegments.lastOrNull() ?: LaserSegment().also {
                        laserSegments.add(it)
                        if (laserSegments.size > 16) laserSegments.removeAt(0)
                    }
                    val minWorldStep = 2.0 / viewport.zoom.coerceAtLeast(0.25f)
                    val histCount = event.historySize
                    for (h in 0..histCount) {
                        val hx = if (h < histCount) event.getHistoricalX(idx, h) else sx
                        val hy = if (h < histCount) event.getHistoricalY(idx, h) else sy
                        val hTime = if (h < histCount) {
                            now - (event.eventTime - event.getHistoricalEventTime(h)).coerceIn(0L, 40L)
                        } else {
                            now
                        }
                        val pt = viewport.screenToWorld(hx, hy)
                        if (!laserSmoothInitialized) {
                            laserSmoothX = pt.x
                            laserSmoothY = pt.y
                            laserSmoothInitialized = true
                        } else {
                            laserSmoothX += (pt.x - laserSmoothX) * 0.45f
                            laserSmoothY += (pt.y - laserSmoothY) * 0.45f
                        }
                        val last = activeSeg.points.lastOrNull()
                        if (last == null || hypot((laserSmoothX - last.worldX).toDouble(), (laserSmoothY - last.worldY).toDouble()) >= minWorldStep) {
                            activeSeg.points.add(LaserSample(laserSmoothX, laserSmoothY, hTime))
                            if (activeSeg.points.size > 260) activeSeg.points.removeAt(0)
                        }
                    }
                }
                overlayView.invalidate()
            }

            tool.isInkTool -> {
                holdStartScreen?.let { start ->
                    val thresholdPx = 12f * resources.displayMetrics.density
                    if (hypot((sx - start.x).toDouble(), (sy - start.y).toDouble()) > thresholdPx) {
                        cancelHoldToEraseTimer()
                    }
                }

                val dynPageId = dynamicStrokePageId
                if (dynPageId != null) {
                    val density = resources.displayMetrics.density.coerceAtLeast(1f)
                    val unitsPerDp = density / viewport.zoom.coerceAtLeast(0.15f)
                    val stabilizer = dynamicStrokeStabilizer ?: RealTimeStrokeStabilizer(
                        dynamicStrokeParams.stability,
                        unitsPerDp = unitsPerDp,
                    ).also {
                        dynamicStrokeStabilizer = it
                    }
                    val now = System.currentTimeMillis()
                    val histCount = event.historySize
                    val minSampleStep = minOf(0.45, 0.25 * unitsPerDp)
                    for (h in 0..histCount) {
                        val rawSx = if (h < histCount) event.getHistoricalX(idx, h) else sx
                        val rawSy = if (h < histCount) event.getHistoricalY(idx, h) else sy
                        val rawP = if (h < histCount) event.getHistoricalPressure(idx, h) else event.getPressure(idx)
                        val rawTilt = if (h < histCount) event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, idx, h) else event.getAxisValue(MotionEvent.AXIS_TILT, idx)
                        val rawOrient = if (h < histCount) event.getHistoricalOrientation(idx, h) else event.getOrientation(idx)
                        val rawEventTime = if (h < histCount) event.getHistoricalEventTime(h) else event.eventTime

                        // Physical ruler collision: freehand strokes hitting the ruler slide cleanly along its edge
                        val safeScreen = if (ruler.visible) {
                            ruler.resolveBodyCollision(
                                prevScreenX = dynamicLastSafeScreenX,
                                prevScreenY = dynamicLastSafeScreenY,
                                currScreenX = rawSx,
                                currScreenY = rawSy,
                                clearancePx = 1.5f * density,
                            )
                        } else {
                            Point2D(rawSx, rawSy)
                        }
                        dynamicLastSafeScreenX = safeScreen.x
                        dynamicLastSafeScreenY = safeScreen.y

                        val pt = viewport.screenToPage(dynPageId, safeScreen.x, safeScreen.y) ?: continue
                        val lastRaw = dynamicRawPagePoints.lastOrNull()
                        if (lastRaw == null || hypot((pt.x - lastRaw.x).toDouble(), (pt.y - lastRaw.y).toDouble()) >= 1.5) {
                            dynamicRawPagePoints.add(pt)
                        }
                        val remappedP = BrushDynamics.remapStylusPressure(
                            rawPressure = rawP,
                            sensitivity = dynamicStrokeParams.pressureSensitivity,
                            toolType = dynamicStrokeToolType,
                            isFirstSample = false,
                        )
                        val (fx, fy, fp) = stabilizer.filter(pt.x, pt.y, remappedP, timestampMs = rawEventTime)
                        dynamicLastPressure = fp
                        val lastPt = dynamicStrokePoints.lastOrNull()
                        if (lastPt == null || hypot((fx - lastPt.x).toDouble(), (fy - lastPt.y).toDouble()) >= minSampleStep) {
                            val relMs = (now - dynamicStrokeStartMs).coerceAtLeast(0L)
                            dynamicStrokePoints.add(
                                StrokeSamplePoint(
                                    x = fx,
                                    y = fy,
                                    elapsedTimeMs = relMs,
                                    pressure = fp,
                                    tiltRadians = rawTilt,
                                    orientationRadians = rawOrient,
                                ),
                            )
                        }
                    }
                    overlayView.invalidate()
                    return
                }

                val strokeId = currentWetStrokeId ?: return
                // Block wetInkView (e.g. freehand Highlighter) from crossing under the ruler body
                if (ruler.visible && ruler.isPointInsideBody(sx, sy)) {
                    return
                }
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
                if (lassoDragMode != 0) {
                    val start = dragStartScreen ?: return
                    val pid = selectedPageId ?: return
                    val origBox = lassoOrigPageBounds ?: return
                    val zoom = viewport.zoom.coerceAtLeast(0.15f)

                    if (lassoDragMode == 1) {
                        // Zero-lag GPU translation: only update live overlay matrix (NEVER invalidate page RenderNode per frame!)
                        val totalDx = (sx - start.x) / zoom
                        val totalDy = (sy - start.y) / zoom
                        dragAccumDx = totalDx
                        dragAccumDy = totalDy
                        activeLassoScaleBadge = null
                        lassoDragLiveMatrix.setTranslate(totalDx, totalDy)
                        lassoDragCurrentBox = Rect2D(
                            origBox.left + totalDx,
                            origBox.top + totalDy,
                            origBox.right + totalDx,
                            origBox.bottom + totalDy,
                        )
                    } else {
                        // Zero-lag 8-handle resize: update live overlay scale matrix only
                        val curPagePt = viewport.screenToPage(pid, sx, sy) ?: return
                        val safeW = origBox.width.coerceAtLeast(16f)
                        val safeH = origBox.height.coerceAtLeast(16f)
                        val anchorX: Float
                        val anchorY: Float
                        val scaleX: Float
                        val scaleY: Float
                        val uniform: Boolean

                        when (lassoDragMode) {
                            2, 4, 6, 8 -> {
                                uniform = true
                                val (ax, ay, cx, cy) = when (lassoDragMode) {
                                    2 -> floatArrayOf(origBox.right, origBox.bottom, origBox.left, origBox.top)
                                    4 -> floatArrayOf(origBox.left, origBox.bottom, origBox.right, origBox.top)
                                    6 -> floatArrayOf(origBox.left, origBox.top, origBox.right, origBox.bottom)
                                    else -> floatArrayOf(origBox.right, origBox.top, origBox.left, origBox.bottom)
                                }
                                anchorX = ax
                                anchorY = ay
                                val origDx = cx - ax
                                val origDy = cy - ay
                                val origLenSq = (origDx * origDx + origDy * origDy).coerceAtLeast(256f)
                                val curDx = curPagePt.x - ax
                                val curDy = curPagePt.y - ay
                                val projScale = ((curDx * origDx + curDy * origDy) / origLenSq).coerceIn(0.15f, 8.0f)
                                scaleX = projScale
                                scaleY = projScale
                            }
                            3 -> { // Top edge
                                uniform = false
                                anchorX = origBox.centerX
                                anchorY = origBox.bottom
                                scaleX = 1f
                                scaleY = ((origBox.bottom - curPagePt.y) / safeH).coerceIn(0.15f, 8.0f)
                            }
                            7 -> { // Bottom edge
                                uniform = false
                                anchorX = origBox.centerX
                                anchorY = origBox.top
                                scaleX = 1f
                                scaleY = ((curPagePt.y - origBox.top) / safeH).coerceIn(0.15f, 8.0f)
                            }
                            5 -> { // Right edge
                                uniform = false
                                anchorX = origBox.left
                                anchorY = origBox.centerY
                                scaleX = ((curPagePt.x - origBox.left) / safeW).coerceIn(0.15f, 8.0f)
                                scaleY = 1f
                            }
                            else -> { // 9: Left edge
                                uniform = false
                                anchorX = origBox.right
                                anchorY = origBox.centerY
                                scaleX = ((origBox.right - curPagePt.x) / safeW).coerceIn(0.15f, 8.0f)
                                scaleY = 1f
                            }
                        }

                        dragLastScaleX = scaleX
                        dragLastScaleY = scaleY
                        dragAnchorX = anchorX
                        dragAnchorY = anchorY
                        activeLassoScaleBadge = if (uniform) {
                            "${(scaleX * 100f).roundToInt()}%"
                        } else {
                            "${(scaleX * 100f).roundToInt()}% × ${(scaleY * 100f).roundToInt()}%"
                        }
                        lassoDragLiveMatrix.setScale(scaleX, scaleY, anchorX, anchorY)
                        lassoDragCurrentBox = Rect2D(
                            anchorX + (origBox.left - anchorX) * scaleX,
                            anchorY + (origBox.top - anchorY) * scaleY,
                            anchorX + (origBox.right - anchorX) * scaleX,
                            anchorY + (origBox.bottom - anchorY) * scaleY,
                        )
                    }
                    overlayView.invalidate()
                } else {
                    val pid = lassoPageId ?: return
                    if (lassoMode == LassoMode.RECT || lassoMode == LassoMode.SNIP) {
                        lassoRectEndPage = viewport.screenToPage(pid, sx, sy)
                    } else {
                        // Throttle freehand lasso points to >= 4dp apart so polygon stays lean and responsive
                        val minStepPx = 4f * resources.displayMetrics.density.coerceAtLeast(1f)
                        val lastScreen = lassoScreenPath.lastOrNull()
                        if (lastScreen == null || hypot((sx - lastScreen.x).toDouble(), (sy - lastScreen.y).toDouble()) >= minStepPx) {
                            lassoScreenPath.add(Point2D(sx, sy))
                            viewport.screenToPage(pid, sx, sy)?.let { lassoPagePath.add(it) }
                        }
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

    override fun onToolUp(event: MotionEvent, pointerId: Int, toolOverride: ToolKind?) {
        if (readingModeEnabled) return
        cancelHoldToEraseTimer()
        val wasHoldErase = holdEraseActive
        holdEraseActive = false
        val tool = if (wasHoldErase) ToolKind.ERASER else (toolOverride ?: activeTool)

        if (rulerLinePageId != null && rulerLineStartPage != null && rulerLineEndPage != null) {
            commitRulerStroke(rulerLinePageId!!, rulerLineStartPage!!, rulerLineEndPage!!, rulerLineTool, rulerLineEffectiveSize)
            rulerLinePageId = null
            rulerLineStartPage = null
            rulerLineEndPage = null
            rulerLockedEdgeSign = 0
            overlayView.invalidate()
            return
        }

        if (straightHighlightPageId != null && straightHighlightStartPage != null && straightHighlightEndPage != null) {
            commitStraightHighlightStroke(
                straightHighlightPageId!!,
                straightHighlightStartPage!!,
                straightHighlightEndPage!!,
                straightHighlightEffectiveSize,
            )
            straightHighlightPageId = null
            straightHighlightStartPage = null
            straightHighlightEndPage = null
            overlayView.invalidate()
            return
        }

        when {
            tool == ToolKind.LASER -> {
                laserPointerDown = false
                laserSmoothInitialized = false
                overlayView.invalidate()
            }

            tool.isInkTool -> {
                if (dynamicStrokePageId != null) {
                    val idx = event.findPointerIndex(pointerId).takeIf { it >= 0 } ?: 0
                    val sx = event.getX(idx)
                    val sy = event.getY(idx)
                    commitDynamicStroke(sx, sy)
                    return
                }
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

                // Commit any masked strokes, deleted strokes, and erased shapes/quotes atomically
                val eraserCmds = ArrayList<CanvasCommand>()
                for ((pid, afterMap) in pendingMaskAfterByPage) {
                    if (afterMap.isNotEmpty()) {
                        val beforeMap = pendingMaskBeforeByPage[pid] ?: LinkedHashMap()
                        eraserCmds.add(
                            CanvasCommand.UpdateStrokeMasks(
                                pageId = pid,
                                before = LinkedHashMap(beforeMap),
                                after = LinkedHashMap(afterMap),
                            ),
                        )
                    }
                }
                if (pendingDeletedStrokes.isNotEmpty()) {
                    eraserCmds.add(CanvasCommand.DeleteStrokes(pendingDeletedStrokes.toList()))
                }
                if (pendingDeletedShapesBackup.isNotEmpty() || pendingDeletedQuotesBackup.isNotEmpty()) {
                    val shapesByPage = pendingDeletedShapesBackup.groupBy { it.pageId }
                    val quotesByPage = pendingDeletedQuotesBackup.groupBy { it.pageId }
                    val touchedPages = LinkedHashSet<String>().apply {
                        addAll(shapesByPage.keys)
                        addAll(quotesByPage.keys)
                    }
                    val beforeByPage = LinkedHashMap<String, PageRichElements>()
                    val afterByPage = LinkedHashMap<String, PageRichElements>()
                    for (pid in touchedPages) {
                        val afterRich = richByPage[pid] ?: PageRichElements()
                        val restoredShapes = shapesByPage[pid].orEmpty().filter { sh -> afterRich.shapes.none { it.id == sh.id } }
                        val restoredQuotes = quotesByPage[pid].orEmpty().filter { q -> afterRich.quotes.none { it.id == q.id } }
                        val beforeRich = afterRich.copy(
                            shapes = afterRich.shapes + restoredShapes,
                            quotes = afterRich.quotes + restoredQuotes,
                        )
                        if (beforeRich != afterRich) {
                            beforeByPage[pid] = beforeRich
                            afterByPage[pid] = afterRich
                        }
                    }
                    if (beforeByPage.isNotEmpty()) {
                        eraserCmds.add(
                            CanvasCommand.ReplaceRichElements(
                                beforeByPage = beforeByPage,
                                afterByPage = afterByPage,
                            ),
                        )
                    }
                }
                if (eraserCmds.isNotEmpty()) {
                    val command = if (eraserCmds.size == 1) eraserCmds.first() else CanvasCommand.CompositeCommand(eraserCmds)
                    val delta = undoRedo.execute(command, strokesByPage, richByPage)
                    handleMutationDelta(delta)
                }
                pendingMaskBeforeByPage.clear()
                pendingMaskAfterByPage.clear()
                pendingDeletedStrokes.clear()
                pendingDeletedShapeIds.clear()
                pendingDeletedQuoteIds.clear()
                pendingDeletedShapesBackup.clear()
                pendingDeletedQuotesBackup.clear()
                lastEraserPageId = null
                lastEraserPagePoint = null
                eraserCursorScreen = null
                overlayView.invalidate()

                // Auto-return to previously active pen when using the Eraser tool normally
                if (toolOverride == null && !wasHoldErase) {
                    DebugTraceLogger.log("Canvas", "onEraserStrokeCompleted", "mode=${eraserMode.name}")
                    callbacks?.onEraserStrokeCompleted()
                }
            }

            tool == ToolKind.LASSO -> {
                if (lassoDragMode != 0) {
                    val pid = selectedPageId
                    val mode = lassoDragMode
                    val changed = abs(dragAccumDx) > 0.5f ||
                        abs(dragAccumDy) > 0.5f ||
                        abs(dragLastScaleX - 1f) > 0.005f ||
                        abs(dragLastScaleY - 1f) > 0.005f
                    if (pid != null && changed) {
                        // Apply final transform ONCE to backing strokes & rich elements
                        if (mode == 1) {
                            val totalDx = dragAccumDx
                            val totalDy = dragAccumDy
                            val list = strokesByPage[pid]
                            if (list != null) {
                                for (i in list.indices) {
                                    val s = list[i]
                                    val orig = dragBeforeTransforms[s.id] ?: continue
                                    val updated = orig.translated(totalDx, totalDy)
                                    dragCurrentTransforms[s.id] = updated
                                    list[i] = s.copy(transform = updated)
                                }
                            }
                            val rich = richByPage[pid]
                            if (rich != null && (dragBeforeShapes.isNotEmpty() || dragBeforeTextBoxes.isNotEmpty() || dragBeforeImages.isNotEmpty())) {
                                richByPage[pid] = rich.copy(
                                    shapes = rich.shapes.map { sh ->
                                        val orig = dragBeforeShapes[sh.id] ?: return@map sh
                                        orig.copy(
                                            startX = orig.startX + totalDx,
                                            startY = orig.startY + totalDy,
                                            endX = orig.endX + totalDx,
                                            endY = orig.endY + totalDy,
                                        )
                                    },
                                    textBoxes = rich.textBoxes.map { tb ->
                                        val orig = dragBeforeTextBoxes[tb.id] ?: return@map tb
                                        orig.copy(x = orig.x + totalDx, y = orig.y + totalDy)
                                    },
                                    images = rich.images.map { img ->
                                        val orig = dragBeforeImages[img.id] ?: return@map img
                                        orig.copy(x = orig.x + totalDx, y = orig.y + totalDy)
                                    },
                                )
                            }
                        } else {
                            val scaleX = dragLastScaleX
                            val scaleY = dragLastScaleY
                            val anchorX = dragAnchorX
                            val anchorY = dragAnchorY
                            val avgScale = (scaleX + scaleY) * 0.5f
                            val list = strokesByPage[pid]
                            if (list != null) {
                                for (i in list.indices) {
                                    val s = list[i]
                                    val orig = dragBeforeTransforms[s.id] ?: continue
                                    val updated = orig.scaledXY(scaleX, scaleY, anchorX, anchorY)
                                    dragCurrentTransforms[s.id] = updated
                                    list[i] = s.copy(transform = updated)
                                }
                            }
                            val rich = richByPage[pid]
                            if (rich != null && (dragBeforeShapes.isNotEmpty() || dragBeforeTextBoxes.isNotEmpty() || dragBeforeImages.isNotEmpty())) {
                                richByPage[pid] = rich.copy(
                                    shapes = rich.shapes.map { sh ->
                                        val orig = dragBeforeShapes[sh.id] ?: return@map sh
                                        orig.copy(
                                            startX = anchorX + (orig.startX - anchorX) * scaleX,
                                            startY = anchorY + (orig.startY - anchorY) * scaleY,
                                            endX = anchorX + (orig.endX - anchorX) * scaleX,
                                            endY = anchorY + (orig.endY - anchorY) * scaleY,
                                            strokeWidth = (orig.strokeWidth * avgScale).coerceIn(1f, 36f),
                                        )
                                    },
                                    textBoxes = rich.textBoxes.map { tb ->
                                        val orig = dragBeforeTextBoxes[tb.id] ?: return@map tb
                                        orig.copy(
                                            x = anchorX + (orig.x - anchorX) * scaleX,
                                            y = anchorY + (orig.y - anchorY) * scaleY,
                                            width = (orig.width * scaleX).coerceAtLeast(64f),
                                            height = (orig.height * scaleY).coerceAtLeast(40f),
                                            fontSizeSp = (orig.fontSizeSp * avgScale).coerceIn(8f, 96f),
                                        )
                                    },
                                    images = rich.images.map { img ->
                                        val orig = dragBeforeImages[img.id] ?: return@map img
                                        orig.copy(
                                            x = anchorX + (orig.x - anchorX) * scaleX,
                                            y = anchorY + (orig.y - anchorY) * scaleY,
                                            width = (orig.width * scaleX).coerceAtLeast(36f),
                                            height = (orig.height * scaleY).coerceAtLeast(36f),
                                        )
                                    },
                                )
                            }
                        }

                        val lassoCmds = ArrayList<CanvasCommand>(2)
                        if (dragBeforeTransforms.isNotEmpty()) {
                            lassoCmds.add(
                                CanvasCommand.TransformStrokes(
                                    pageId = pid,
                                    before = LinkedHashMap(dragBeforeTransforms),
                                    after = LinkedHashMap(dragCurrentTransforms),
                                ),
                            )
                        }
                        val rich = richByPage[pid]
                        if (rich != null && (dragBeforeShapes.isNotEmpty() || dragBeforeTextBoxes.isNotEmpty() || dragBeforeImages.isNotEmpty())) {
                            val beforeRich = rich.copy(
                                shapes = rich.shapes.map { dragBeforeShapes[it.id] ?: it },
                                textBoxes = rich.textBoxes.map { dragBeforeTextBoxes[it.id] ?: it },
                                images = rich.images.map { dragBeforeImages[it.id] ?: it },
                            )
                            if (beforeRich != rich) {
                                lassoCmds.add(
                                    CanvasCommand.ReplaceRichElements(
                                        beforeByPage = mapOf(pid to beforeRich),
                                        afterByPage = mapOf(pid to rich),
                                    ),
                                )
                            }
                        }
                        if (lassoCmds.isNotEmpty()) {
                            val command = if (lassoCmds.size == 1) lassoCmds.first() else CanvasCommand.CompositeCommand(lassoCmds)
                            val delta = undoRedo.execute(command, strokesByPage, richByPage)
                            handleMutationDelta(delta)
                        }
                    }
                    lassoDragActive = false
                    lassoDragPageId = null
                    lassoDragCurrentBox = null
                    lassoDragLiveMatrix.reset()
                    cachedSelectionPageBounds = null
                    lassoDragMode = 0
                    dragStartScreen = null
                    lassoOrigPageBounds = null
                    dragAccumDx = 0f
                    dragAccumDy = 0f
                    dragLastScaleX = 1f
                    dragLastScaleY = 1f
                    activeLassoScaleBadge = null
                    dragBeforeTransforms.clear()
                    dragCurrentTransforms.clear()
                    dragBeforeShapes.clear()
                    dragBeforeTextBoxes.clear()
                    dragBeforeImages.clear()
                    if (pid != null) pageCache.invalidatePage(pid)
                    dryView.invalidate()
                    overlayView.invalidate()
                } else {
                    val pid = lassoPageId
                    if (pid != null) {
                        val visibleLayerIds = layers.filter { it.visible }.mapTo(HashSet()) { it.id }
                        fun layerAllowed(lid: String): Boolean =
                            visibleLayerIds.isEmpty() || lid.isEmpty() || lid in visibleLayerIds

                        val candidates = strokesByPage[pid].orEmpty().filter { layerAllowed(it.layerId) }
                        val rich = richByPage[pid]
                        val shapeCandidates = if (lassoIncludeShapes && rich != null) {
                            rich.shapes.filter { layerAllowed(it.layerId) }
                        } else emptyList()
                        val textBoxCandidates = if (lassoIncludeTextBoxes && rich != null) {
                            rich.textBoxes.filter { layerAllowed(it.layerId) && !it.isLocked }
                        } else emptyList()
                        val imageCandidates = if (lassoIncludeImages && rich != null) {
                            rich.images.filter { layerAllowed(it.layerId) && !it.isLocked }
                        } else emptyList()

                        val density = resources.displayMetrics.density.coerceAtLeast(1f)
                        val idx = event.findPointerIndex(pointerId).takeIf { it >= 0 } ?: 0
                        val endScreenX = event.getX(idx)
                        val endScreenY = event.getY(idx)
                        val tapStart = lassoTapStartScreen
                        val isSingleTap = tapStart != null &&
                            hypot((endScreenX - tapStart.x).toDouble(), (endScreenY - tapStart.y).toDouble()) < 10.0 * density

                        when {
                            lassoMode == LassoMode.SNIP -> {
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
                            isSingleTap -> {
                                // Single tap in Lasso mode selects the stroke directly under the finger/stylus
                                val tapPagePt = viewport.screenToPage(pid, endScreenX, endScreenY)
                                val hitRadius = (18f * density / viewport.zoom.coerceAtLeast(0.2f)).coerceIn(10f, 48f)
                                val tappedStrokeId = tapPagePt?.let {
                                    LassoHitTester.findTopmostStrokeAtPoint(candidates, it, hitRadius)
                                }
                                if (tappedStrokeId != null) {
                                    selectedPageId = pid
                                    selectedIds = setOf(tappedStrokeId)
                                    selectedShapeIds = emptySet()
                                    selectedTextBoxIds = emptySet()
                                    selectedImageIds = emptySet()
                                    cachedSelectionPageBounds = null
                                    callbacks?.onSelectionChanged(1)
                                } else {
                                    clearSelection()
                                }
                            }
                            lassoMode == LassoMode.RECT -> {
                                val s = lassoRectStartPage
                                val e = lassoRectEndPage
                                if (s != null && e != null) {
                                    val rect = Rect2D(min(s.x, e.x), min(s.y, e.y), max(s.x, e.x), max(s.y, e.y))
                                    val hitStrokes = LassoHitTester.findSelectedStrokeIdsInRect(candidates, rect)
                                    val hitShapes = LassoHitTester.findSelectedShapeIds(shapeCandidates, rect)
                                    val hitTextBoxes = LassoHitTester.findSelectedTextBoxIds(textBoxCandidates, rect)
                                    val hitImages = LassoHitTester.findSelectedImageIds(imageCandidates, rect)
                                    val count = hitStrokes.size + hitShapes.size + hitTextBoxes.size + hitImages.size
                                    selectedPageId = if (count > 0) pid else null
                                    selectedIds = hitStrokes
                                    selectedShapeIds = hitShapes
                                    selectedTextBoxIds = hitTextBoxes
                                    selectedImageIds = hitImages
                                    cachedSelectionPageBounds = null
                                    callbacks?.onSelectionChanged(count)
                                }
                            }
                            lassoMode == LassoMode.FREE -> {
                                if (lassoPagePath.size >= 3) {
                                    val hitStrokes = LassoHitTester.findSelectedStrokeIds(candidates, lassoPagePath)
                                    val hitShapes = LassoHitTester.findSelectedShapeIds(shapeCandidates, lassoPagePath)
                                    val hitTextBoxes = LassoHitTester.findSelectedTextBoxIds(textBoxCandidates, lassoPagePath)
                                    val hitImages = LassoHitTester.findSelectedImageIds(imageCandidates, lassoPagePath)
                                    val count = hitStrokes.size + hitShapes.size + hitTextBoxes.size + hitImages.size
                                    selectedPageId = if (count > 0) pid else null
                                    selectedIds = hitStrokes
                                    selectedShapeIds = hitShapes
                                    selectedTextBoxIds = hitTextBoxes
                                    selectedImageIds = hitImages
                                    cachedSelectionPageBounds = null
                                    callbacks?.onSelectionChanged(count)
                                }
                            }
                        }
                    }
                    lassoPageId = null
                    lassoTapStartScreen = null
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
                        kind == ShapeKind.STUDY_TAPE -> studyTapeColorArgb
                        shapeFillEnabled -> (activeColorArgb and 0x00FFFFFF) or 0x33000000
                        else -> 0x00000000
                    }
                    val targetPage = pages.firstOrNull { it.id == pid }
                    val onDark = targetPage != null && inversionPolicyForPage(targetPage).isDarkBackground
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
                        zOrder = nextZOrder(pid),
                        drawnOnDark = onDark,
                    )
                    val delta = undoRedo.execute(CanvasCommand.AddShape(shape), strokesByPage, richByPage)
                    handleMutationDelta(delta)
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
        laserPointerDown = false
        val strokeId = currentWetStrokeId
        if (strokeId != null) {
            wetInkView.cancelStroke(strokeId)
            activeStrokeMeta.remove(strokeId)
            currentWetStrokeId = null
        }
        // Rollback uncommitted lasso drag/scale mutations (strokes + rich elements)
        if (lassoDragMode != 0) {
            val pid = selectedPageId
            if (pid != null) {
                if (dragBeforeTransforms.isNotEmpty()) {
                    val list = strokesByPage[pid]
                    if (list != null) {
                        for (i in list.indices) {
                            val orig = dragBeforeTransforms[list[i].id] ?: continue
                            list[i] = list[i].copy(transform = orig)
                        }
                    }
                }
                val rich = richByPage[pid]
                if (rich != null && (dragBeforeShapes.isNotEmpty() || dragBeforeTextBoxes.isNotEmpty() || dragBeforeImages.isNotEmpty())) {
                    richByPage[pid] = rich.copy(
                        shapes = rich.shapes.map { dragBeforeShapes[it.id] ?: it },
                        textBoxes = rich.textBoxes.map { dragBeforeTextBoxes[it.id] ?: it },
                        images = rich.images.map { dragBeforeImages[it.id] ?: it },
                    )
                }
                pageCache.invalidatePage(pid)
                dryView.invalidate()
            }
            dragBeforeTransforms.clear()
            dragCurrentTransforms.clear()
            dragBeforeShapes.clear()
            dragBeforeTextBoxes.clear()
            dragBeforeImages.clear()
            lassoDragMode = 0
            dragStartScreen = null
            lassoOrigPageBounds = null
            dragAccumDx = 0f
            dragAccumDy = 0f
            dragLastScaleX = 1f
            dragLastScaleY = 1f
            activeLassoScaleBadge = null
        }
        lassoTapStartScreen = null
        // Rollback uncommitted eraser mutations across all affected pages (strokes + masks + shapes + quotes)
        if (pendingMaskBeforeByPage.isNotEmpty() || pendingDeletedStrokes.isNotEmpty() ||
            pendingDeletedShapesBackup.isNotEmpty() || pendingDeletedQuotesBackup.isNotEmpty()
        ) {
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
            for (sh in pendingDeletedShapesBackup) {
                val rich = richByPage[sh.pageId] ?: PageRichElements()
                if (rich.shapes.none { it.id == sh.id }) {
                    richByPage[sh.pageId] = rich.copy(shapes = rich.shapes + sh)
                    touchedPages.add(sh.pageId)
                }
            }
            for (q in pendingDeletedQuotesBackup) {
                val rich = richByPage[q.pageId] ?: PageRichElements()
                if (rich.quotes.none { it.id == q.id }) {
                    richByPage[q.pageId] = rich.copy(quotes = rich.quotes + q)
                    touchedPages.add(q.pageId)
                }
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
        pendingDeletedShapesBackup.clear()
        pendingDeletedQuotesBackup.clear()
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
        rulerLockedEdgeSign = 0
        straightHighlightPageId = null
        straightHighlightStartPage = null
        straightHighlightEndPage = null
        dynamicStrokePageId = null
        dynamicStrokePoints.clear()
        dynamicRawPagePoints.clear()
        dynamicStrokeStabilizer = null
        if (lassoDragActive) {
            lassoDragActive = false
            lassoDragPageId = null
            lassoDragCurrentBox = null
            lassoDragLiveMatrix.reset()
            dryView.invalidate()
        }
        laserSmoothInitialized = false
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
        pendingDeletedShapesBackup.clear()
        pendingDeletedQuotesBackup.clear()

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

    private fun commitDynamicStroke(upScreenX: Float, upScreenY: Float) {
        val pageId = dynamicStrokePageId ?: return
        val familyId = dynamicStrokeFamilyId
        val origColor = dynamicStrokeColorArgb
        val size = dynamicStrokeSize
        val toolType = dynamicStrokeToolType
        val params = dynamicStrokeParams
        val startMs = dynamicStrokeStartMs
        val stabilizer = dynamicStrokeStabilizer

        // Flush stabilizer gently toward final lift point (respecting ruler collision)
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val safeUp = if (ruler.visible) {
            ruler.resolveBodyCollision(dynamicLastSafeScreenX, dynamicLastSafeScreenY, upScreenX, upScreenY, 1.5f * density)
        } else {
            Point2D(upScreenX, upScreenY)
        }
        val upPagePt = viewport.screenToPage(pageId, safeUp.x, safeUp.y)
        if (upPagePt != null) {
            dynamicRawPagePoints.add(upPagePt)
            if (stabilizer != null) {
                val nowRel = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
                val lastTilt = dynamicStrokePoints.lastOrNull()?.tiltRadians ?: 0f
                val lastOrient = dynamicStrokePoints.lastOrNull()?.orientationRadians ?: 0f
                for ((fx, fy, fp) in stabilizer.finishToward(upPagePt.x, upPagePt.y, dynamicLastPressure)) {
                    dynamicStrokePoints.add(
                        StrokeSamplePoint(
                            x = fx,
                            y = fy,
                            elapsedTimeMs = nowRel,
                            pressure = fp,
                            tiltRadians = lastTilt,
                            orientationRadians = lastOrient,
                        ),
                    )
                }
            }
        }

        val unsmoothedRawPts = dynamicRawPagePoints.toList()
        val unitsPerDp = density / viewport.zoom.coerceAtLeast(0.15f)
        val rawPoints = if (params.stability > 0.05f && dynamicStrokePoints.size >= 4) {
            BrushDynamics.smoothCommittedPoints(dynamicStrokePoints.toList(), params.stability, unitsPerDp = unitsPerDp)
        } else {
            dynamicStrokePoints.toList()
        }

        dynamicStrokePageId = null
        dynamicStrokePoints.clear()
        dynamicRawPagePoints.clear()
        dynamicStrokeStabilizer = null
        overlayView.invalidate()

        if (rawPoints.isEmpty()) return

        val page = pages.firstOrNull { it.id == pageId }
        val drawnOnDark = page != null && inversionPolicyForPage(page).isDarkBackground
        val behaviorMap = if (drawnOnDark) {
            params.toBehaviorParamsMap() + (RawStrokeData.PARAM_DRAWN_ON_DARK to 1f)
        } else {
            params.toBehaviorParamsMap()
        }

        val raw = RawStrokeData(
            id = UUID.randomUUID().toString(),
            pageId = pageId,
            layerId = activeLayerId.ifEmpty { layers.firstOrNull()?.id.orEmpty() },
            creationTimeMs = System.currentTimeMillis(),
            brushFamilyId = familyId,
            brushSize = size,
            brushColorArgb = origColor,
            toolType = toolType,
            points = rawPoints,
            behaviorParams = behaviorMap,
            zOrder = nextZOrder(pageId),
        )

        // 1. Scribble to Erase (evaluate on UNSMOOTHED raw stylus points so stroke stability never dampens zigzags!)
        if (scribbleToEraseEnabled && tryHandleScribbleErase(raw, unsmoothedRawPts)) {
            pageCache.invalidatePage(pageId)
            dryView.invalidate()
            return
        }

        // 2. Auto Shape Recognition
        if (autoShapeRecognition && raw.points.size >= 8) {
            val worldPts = raw.points.map { Point2D(it.x, it.y) }
            val recognized = ShapeRecognizer.recognize(worldPts)
            if (recognized != null) {
                val shape = ShapeItem(
                    id = UUID.randomUUID().toString(),
                    pageId = pageId,
                    layerId = raw.layerId,
                    kind = recognized.kind,
                    startX = recognized.startX,
                    startY = recognized.startY,
                    endX = recognized.endX,
                    endY = recognized.endY,
                    strokeColorArgb = origColor,
                    fillColorArgb = 0x00000000,
                    strokeWidth = size.coerceIn(1.5f, 16f),
                    isDashed = params.lineStyle != StrokeLineStyle.SOLID,
                    lineStyle = params.lineStyle,
                    createdAt = System.currentTimeMillis(),
                    zOrder = nextZOrder(pageId),
                    drawnOnDark = drawnOnDark,
                )
                val delta = undoRedo.execute(CanvasCommand.AddShape(shape), strokesByPage, richByPage)
                handleMutationDelta(delta)
                return
            }
        }

        val delta = undoRedo.execute(CanvasCommand.AddStroke(raw), strokesByPage)
        handleMutationDelta(delta)
    }

    private fun commitStraightHighlightStroke(pageId: String, start: Point2D, end: Point2D, effectiveSize: Float) {
        val dist = hypot((end.x - start.x).toDouble(), (end.y - start.y).toDouble()).toFloat()
        if (dist < 3f) return
        val steps = (dist / 14f).toInt().coerceIn(4, 80)
        val pts = ArrayList<StrokeSamplePoint>(steps + 1)
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            pts.add(
                StrokeSamplePoint(
                    x = start.x + (end.x - start.x) * t,
                    y = start.y + (end.y - start.y) * t,
                    elapsedTimeMs = (i * 4L),
                    pressure = 0.5f,
                ),
            )
        }
        val page = pages.firstOrNull { it.id == pageId }
        val drawnOnDark = page != null && inversionPolicyForPage(page).isDarkBackground
        val raw = RawStrokeData(
            id = UUID.randomUUID().toString(),
            pageId = pageId,
            layerId = activeLayerId.ifEmpty { layers.firstOrNull()?.id.orEmpty() },
            creationTimeMs = System.currentTimeMillis(),
            brushFamilyId = BrushRegistry.brushFamilyIdFor(
                toolKind = ToolKind.HIGHLIGHTER,
                lineStyle = StrokeLineStyle.SOLID,
                pencilMode = pencilMode,
                highlighterTipStyle = highlighterTipStyle,
            ),
            brushSize = effectiveSize.coerceAtLeast(6f),
            brushColorArgb = activeColorArgb,
            points = pts,
            behaviorParams = if (drawnOnDark) mapOf(RawStrokeData.PARAM_DRAWN_ON_DARK to 1f) else emptyMap(),
            zOrder = nextZOrder(pageId),
        )
        val delta = undoRedo.execute(CanvasCommand.AddStroke(raw), strokesByPage)
        handleMutationDelta(delta)
    }

    private fun commitRulerStroke(
        pageId: String,
        start: Point2D,
        end: Point2D,
        tool: ToolKind,
        effectiveSize: Float = activeBrushSize,
    ) {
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
                    pressure = 0.5f,
                ),
            )
        }
        val familyId = BrushRegistry.brushFamilyIdFor(
            toolKind = tool,
            lineStyle = strokeLineStyle,
            pencilMode = pencilMode,
            highlighterTipStyle = highlighterTipStyle,
        )
        val params = currentBrushDynamicsParams()
        val page = pages.firstOrNull { it.id == pageId }
        val drawnOnDark = page != null && inversionPolicyForPage(page).isDarkBackground
        val baseBehavior = if (BrushDynamics.supportsDynamicRendering(familyId)) params.toBehaviorParamsMap() else emptyMap()
        val finalBehavior = if (drawnOnDark) baseBehavior + (RawStrokeData.PARAM_DRAWN_ON_DARK to 1f) else baseBehavior
        val raw = RawStrokeData(
            id = UUID.randomUUID().toString(),
            pageId = pageId,
            layerId = activeLayerId.ifEmpty { layers.firstOrNull()?.id.orEmpty() },
            creationTimeMs = System.currentTimeMillis(),
            brushFamilyId = familyId,
            brushSize = if (tool == ToolKind.HIGHLIGHTER) effectiveSize.coerceAtLeast(6f) else effectiveSize,
            brushColorArgb = activeColorArgb,
            points = pts,
            behaviorParams = finalBehavior,
            zOrder = nextZOrder(pageId),
        )
        val delta = undoRedo.execute(CanvasCommand.AddStroke(raw), strokesByPage)
        handleMutationDelta(delta)
    }

    private fun tryHandleElementTap(pageId: String, pt: Point2D, tool: ToolKind): Boolean {
        // 0. Tap on Audio-Synced stroke to seek playback
        val syncs = audioSyncOffsets
        if (syncs != null && syncs.isNotEmpty() && (tool == ToolKind.HAND || readingModeEnabled)) {
            val hitRadius = (24f / viewport.zoom.coerceAtLeast(0.25f)).coerceIn(14f, 44f)
            val syncedStroke = strokesByPage[pageId].orEmpty().asReversed().firstOrNull { s ->
                s.id in syncs && StrokeMaskEngine.hitTestWholeStroke(s, pt, pt, hitRadius)
            }
            if (syncedStroke != null) {
                syncs[syncedStroke.id]?.let { offsetMs ->
                    callbacks?.onSyncedStrokeTapped(offsetMs)
                    return true
                }
            }
        }

        val rich = richByPage[pageId] ?: return false
        val visibleIds = layers.filter { it.visible }.mapTo(LinkedHashSet()) { it.id }
        val layerRankMap = HashMap<String, Int>(layers.size)
        layers.forEachIndexed { idx, l -> layerRankMap[l.id] = idx }
        fun isVisible(layerId: String) = visibleIds.isEmpty() || layerId.isEmpty() || layerId in visibleIds
        fun rank(layerId: String) = layerRankMap[layerId] ?: Int.MAX_VALUE

        // 1. Check Dual Links (topmost first)
        for (link in rich.dualLinks.sortedByDescending { it.effectiveZOrder() }) {
            if (pt.x in link.targetX..(link.targetX + link.targetWidth) &&
                pt.y in link.targetY..(link.targetY + link.targetHeight)
            ) {
                callbacks?.onDualLinkTapped(link)
                return true
            }
        }
        // 2. Check Study Tape toggle (topmost first)
        for (shape in rich.shapes.filter { it.kind == ShapeKind.STUDY_TAPE && isVisible(it.layerId) }
            .sortedWith(compareByDescending<ShapeItem> { rank(it.layerId) }.thenByDescending { it.effectiveZOrder() })
        ) {
            val left = min(shape.startX, shape.endX)
            val right = max(shape.startX, shape.endX)
            val top = min(shape.startY, shape.endY)
            val bottom = max(shape.startY, shape.endY)
            if (pt.x in left..right && pt.y in top..bottom) {
                callbacks?.onStudyTapeToggled(shape.copy(tapeRevealed = !shape.tapeRevealed))
                return true
            }
        }
        // 3. Check TextBox, Table & Image selection / edit in reverse (layerRank, effectiveZOrder) order
        if (tool == ToolKind.TEXT_BOX || tool == ToolKind.HAND) {
            data class HitCandidate(val layerRank: Int, val zOrder: Long, val onHit: () -> Unit)
            val hits = ArrayList<HitCandidate>()

            for (tb in rich.textBoxes) {
                if (!isVisible(tb.layerId)) continue
                if (pt.x in tb.x..(tb.x + tb.width) && pt.y in tb.y..(tb.y + tb.height)) {
                    hits.add(
                        HitCandidate(rank(tb.layerId), tb.effectiveZOrder()) {
                            if (selectedRichKind == SelectedRichKind.TEXT_BOX && selectedRichId == tb.id) {
                                callbacks?.onTextBoxTapped(tb)
                            } else {
                                selectRichElement(SelectedRichKind.TEXT_BOX, pageId, tb.id)
                            }
                        },
                    )
                }
            }
            for (table in rich.tables) {
                if (!isVisible(table.layerId)) continue
                if (pt.x in table.x..(table.x + table.width) && pt.y in table.y..(table.y + table.height)) {
                    hits.add(
                        HitCandidate(rank(table.layerId), table.effectiveZOrder()) {
                            if (selectedRichKind == SelectedRichKind.TABLE && selectedRichId == table.id) {
                                val rows = table.rows.coerceAtLeast(1)
                                val cols = table.cols.coerceAtLeast(1)
                                val relX = ((pt.x - table.x) / table.width.coerceAtLeast(1f)).coerceIn(0f, 0.9999f)
                                val relY = ((pt.y - table.y) / table.height.coerceAtLeast(1f)).coerceIn(0f, 0.9999f)
                                val tappedCol = (relX * cols).toInt().coerceIn(0, cols - 1)
                                val tappedRow = (relY * rows).toInt().coerceIn(0, rows - 1)
                                callbacks?.onTableCellTapped(table, tappedRow, tappedCol)
                                callbacks?.onTableTapped(table)
                            } else {
                                selectRichElement(SelectedRichKind.TABLE, pageId, table.id)
                            }
                        },
                    )
                }
            }
            for (img in rich.images) {
                if (!isVisible(img.layerId)) continue
                val cx = img.x + img.width * 0.5f
                val cy = img.y + img.height * 0.5f
                val localPt = if (abs(img.rotationDeg) > 0.1f) {
                    val rad = Math.toRadians(-img.rotationDeg.toDouble())
                    val cosA = cos(rad).toFloat()
                    val sinA = sin(rad).toFloat()
                    val rx = pt.x - cx
                    val ry = pt.y - cy
                    Point2D(cx + rx * cosA - ry * sinA, cy + rx * sinA + ry * cosA)
                } else {
                    pt
                }
                if (localPt.x in img.x..(img.x + img.width) && localPt.y in img.y..(img.y + img.height)) {
                    hits.add(
                        HitCandidate(rank(img.layerId), img.effectiveZOrder()) {
                            if (selectedRichKind == SelectedRichKind.IMAGE && selectedRichId == img.id) {
                                callbacks?.onImageTapped(img)
                            } else {
                                selectRichElement(SelectedRichKind.IMAGE, pageId, img.id)
                            }
                        },
                    )
                }
            }
            val topHit = hits.maxWithOrNull(compareBy<HitCandidate> { it.layerRank }.thenBy { it.zOrder })
            if (topHit != null) {
                topHit.onHit()
                return true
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
            ).copy(
                brushColorArgb = meta.originalColorArgb,
                zOrder = nextZOrder(meta.pageId),
            )
            if (meta.drawnOnDark) {
                raw = raw.copy(behaviorParams = raw.behaviorParams + (RawStrokeData.PARAM_DRAWN_ON_DARK to 1f))
            }

            // 1. Scribble to Erase: if user scribbled back-and-forth over existing ink, delete those strokes instead!
            if (scribbleToEraseEnabled && tryHandleScribbleErase(raw)) {
                pageIdsToRefresh.add(meta.pageId)
                continue
            }

            // 2. Highlighter Draw Straight Lines snap
            if (meta.toolKind == ToolKind.HIGHLIGHTER && highlighterStraightLine && raw.points.size >= 2) {
                raw = raw.copy(points = ShapeRecognizer.snapToStraightLine(raw.points))
            } else if (autoShapeRecognition && raw.points.size >= 8) {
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
                        zOrder = nextZOrder(meta.pageId),
                        drawnOnDark = meta.drawnOnDark,
                    )
                    val delta = undoRedo.execute(CanvasCommand.AddShape(shape), strokesByPage, richByPage)
                    pageIdsToRefresh.addAll(delta.affectedPageIds)
                    callbacks?.onShapeCreated(shape)
                    continue
                }
            }

            // 4. Stroke Stability smoothing (arc-length Gaussian + corner-preserving bilateral)
            if (strokeStability > 0.05f && raw.points.size >= 4) {
                val unitsPerDp = resources.displayMetrics.density.coerceAtLeast(1f) / viewport.zoom.coerceAtLeast(0.15f)
                raw = raw.copy(points = ShapeRecognizer.smoothPoints(raw.points, strokeStability, unitsPerDp = unitsPerDp))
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

    private fun tryHandleScribbleErase(
        scribble: RawStrokeData,
        rawOverrideWorldPts: List<Point2D>? = null,
    ): Boolean {
        val worldPts = if (rawOverrideWorldPts != null && rawOverrideWorldPts.size >= 8) {
            rawOverrideWorldPts
        } else {
            scribble.points.map { scribble.transform.mapPoint(it.x, it.y) }
        }
        if (!StrokeMaskEngine.isScribbleEraseGesture(worldPts)) return false
        val hitTol = max(16f, scribble.brushSize * 2.5f)
        val visibleLayers = layers.filter { it.visible }.mapTo(HashSet()) { it.id }

        val list = strokesByPage[scribble.pageId].orEmpty()
        val targets = list.filter { candidate ->
            (visibleLayers.isEmpty() || candidate.layerId.isEmpty() || candidate.layerId in visibleLayers) &&
                StrokeMaskEngine.scribbleHitsStroke(worldPts, candidate, tolerance = hitTol)
        }
        val rich = richByPage[scribble.pageId]
        val hitShapes = rich?.shapes.orEmpty().filter { sh ->
            (visibleLayers.isEmpty() || sh.layerId.isEmpty() || sh.layerId in visibleLayers) &&
                StrokeMaskEngine.scribbleHitsShape(worldPts, sh, tolerance = hitTol)
        }

        if (targets.isEmpty() && hitShapes.isEmpty()) {
            DebugTraceLogger.log("Canvas", "tryHandleScribbleErase", "gestureDetected=true hitTargets=0")
            return false
        }
        val scribbleCmds = ArrayList<CanvasCommand>(2)
        if (targets.isNotEmpty()) {
            scribbleCmds.add(CanvasCommand.DeleteStrokes(targets))
        }
        if (hitShapes.isNotEmpty() && rich != null) {
            val delIds = hitShapes.mapTo(HashSet()) { it.id }
            val afterRich = rich.copy(shapes = rich.shapes.filterNot { it.id in delIds })
            if (afterRich != rich) {
                scribbleCmds.add(
                    CanvasCommand.ReplaceRichElements(
                        beforeByPage = mapOf(scribble.pageId to rich),
                        afterByPage = mapOf(scribble.pageId to afterRich),
                    ),
                )
            }
        }
        if (scribbleCmds.isNotEmpty()) {
            val command = if (scribbleCmds.size == 1) scribbleCmds.first() else CanvasCommand.CompositeCommand(scribbleCmds)
            val delta = undoRedo.execute(command, strokesByPage, richByPage)
            handleMutationDelta(delta)
        }
        DebugTraceLogger.log(
            "Canvas",
            "tryHandleScribbleErase",
            "erasedStrokes=${targets.size} erasedShapes=${hitShapes.size}",
        )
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
                    if (pendingDeletedShapeIds.add(shape.id)) {
                        pendingDeletedShapesBackup.add(shape)
                    }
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
                    if (pendingDeletedQuoteIds.add(q.id)) {
                        pendingDeletedQuotesBackup.add(q)
                    }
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
                val iter = list.listIterator()
                while (iter.hasNext()) {
                    val s = iter.next()
                    if (visibleLayers.isNotEmpty() && s.layerId.isNotEmpty() && s.layerId !in visibleLayers) continue
                    if (eraseHighlighterOnly && !s.isHighlighter()) continue
                    val updatedMasks = StrokeMaskEngine.eraseWithCapsule(s, p0, p1, pageRadius) ?: continue
                    if (StrokeMaskEngine.isFullyErased(updatedMasks)) {
                        val originalMasks = beforeMap.remove(s.id) ?: s.masks
                        afterMap.remove(s.id)
                        pendingDeletedStrokes.add(s.copy(masks = originalMasks))
                        iter.remove()
                    } else {
                        beforeMap.putIfAbsent(s.id, s.masks)
                        afterMap[s.id] = updatedMasks
                        iter.set(s.copy(masks = updatedMasks))
                    }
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
                    if (pendingDeletedShapeIds.add(shape.id)) {
                        pendingDeletedShapesBackup.add(shape)
                    }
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

        // Also erase Quote/Highlight markups inside selection rect
        val curRich = richByPage[pageId]
        if (curRich != null && curRich.quotes.isNotEmpty() && !eraseTapeOnly) {
            val remainingQuotes = ArrayList<QuoteMarkupItem>(curRich.quotes.size)
            var quotesChanged = false
            for (q in curRich.quotes) {
                if (q.rects.any { it.intersects(rect) }) {
                    if (pendingDeletedQuoteIds.add(q.id)) {
                        pendingDeletedQuotesBackup.add(q)
                    }
                    quotesChanged = true
                } else {
                    remainingQuotes.add(q)
                }
            }
            if (quotesChanged) {
                richByPage[pageId] = curRich.copy(quotes = remainingQuotes)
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
        cachedSelectionPageBounds = null
        for (s in delta.upserted) pageCache.invalidateStroke(s.id)
        for (id in delta.deletedIds) pageCache.invalidateStroke(id)
        if (delta.deletedIds.isNotEmpty() && selectedIds.isNotEmpty()) {
            val deletedSet = delta.deletedIds.toHashSet()
            val remaining = selectedIds.filterTo(LinkedHashSet()) { it !in deletedSet }
            if (remaining.size != selectedIds.size) {
                selectedIds = remaining
                if (totalSelectedCount() == 0) {
                    clearSelection()
                } else {
                    callbacks?.onSelectionChanged(totalSelectedCount())
                }
            }
        }
        if (delta.deletedShapeIds.isNotEmpty() && selectedShapeIds.isNotEmpty()) {
            val deletedShapeSet = delta.deletedShapeIds.toHashSet()
            val remaining = selectedShapeIds.filterTo(LinkedHashSet()) { it !in deletedShapeSet }
            if (remaining.size != selectedShapeIds.size) {
                selectedShapeIds = remaining
                if (totalSelectedCount() == 0) {
                    clearSelection()
                } else {
                    callbacks?.onSelectionChanged(totalSelectedCount())
                }
            }
        }
        if (delta.deletedShapeIds.isNotEmpty() && selectedRichKind == SelectedRichKind.SHAPE && selectedRichId in delta.deletedShapeIds) {
            selectRichElement(null, null, null)
        }
        if (delta.richUpdatedByPage.isNotEmpty()) {
            val selPid = selectedPageId
            val selPageRich = if (selPid != null) delta.richUpdatedByPage[selPid] else null
            if (selPageRich != null) {
                val shapeIdSet = selPageRich.shapes.mapTo(HashSet()) { it.id }
                val tbIdSet = selPageRich.textBoxes.mapTo(HashSet()) { it.id }
                val imgIdSet = selPageRich.images.mapTo(HashSet()) { it.id }
                val nextShapes = selectedShapeIds.filterTo(LinkedHashSet()) { it in shapeIdSet }
                val nextTbs = selectedTextBoxIds.filterTo(LinkedHashSet()) { it in tbIdSet }
                val nextImgs = selectedImageIds.filterTo(LinkedHashSet()) { it in imgIdSet }
                if (nextShapes.size != selectedShapeIds.size ||
                    nextTbs.size != selectedTextBoxIds.size ||
                    nextImgs.size != selectedImageIds.size
                ) {
                    selectedShapeIds = nextShapes
                    selectedTextBoxIds = nextTbs
                    selectedImageIds = nextImgs
                    if (totalSelectedCount() == 0) {
                        clearSelection()
                    } else {
                        callbacks?.onSelectionChanged(totalSelectedCount())
                    }
                }
            }
            val srPid = selectedRichPageId
            val srKind = selectedRichKind
            val srId = selectedRichId
            val srPageRich = if (srPid != null) delta.richUpdatedByPage[srPid] else null
            if (srPageRich != null && srKind != null && srId != null) {
                val stillExists = when (srKind) {
                    SelectedRichKind.TEXT_BOX -> srPageRich.textBoxes.any { it.id == srId }
                    SelectedRichKind.TABLE -> srPageRich.tables.any { it.id == srId }
                    SelectedRichKind.IMAGE -> srPageRich.images.any { it.id == srId }
                    SelectedRichKind.SHAPE -> srPageRich.shapes.any { it.id == srId }
                }
                if (!stillExists) {
                    selectRichElement(null, null, null)
                }
            }
        }
        for (pid in delta.affectedPageIds) pageCache.invalidatePage(pid)
        dryView.invalidate()
        overlayView.invalidate()
        if (delta.upserted.isNotEmpty() || delta.deletedIds.isNotEmpty()) {
            callbacks?.onStrokesChanged(delta)
        }
        for ((pid, rich) in delta.richUpdatedByPage) {
            callbacks?.onPageRichElementsReplaced(pid, rich)
        }
        val replacedPages = delta.richUpdatedByPage.keys
        for (sh in delta.upsertedShapes) {
            if (sh.pageId !in replacedPages) {
                callbacks?.onShapeCreated(sh)
            }
        }
        for (shId in delta.deletedShapeIds) {
            // Room deleteShape is idempotent; skip only when richUpdatedByPage already synced the page.
            if (delta.richUpdatedByPage.isEmpty()) {
                callbacks?.onDeleteShape(shId)
            }
        }
        callbacks?.onHistoryStateChanged(undoRedo.canUndo, undoRedo.canRedo)
    }

    private fun computeSelectionPageBounds(): Rect2D? {
        if (lassoDragActive && lassoDragCurrentBox != null) return lassoDragCurrentBox
        val pid = selectedPageId ?: return null
        if (totalSelectedCount() == 0) return null
        cachedSelectionPageBounds?.let { return it }
        var union: Rect2D? = null
        if (selectedIds.isNotEmpty()) {
            for (s in strokesByPage[pid].orEmpty()) {
                if (s.id in selectedIds) {
                    val b = s.computeWorldBounds()
                    union = union?.union(b) ?: b
                }
            }
        }
        val rich = richByPage[pid]
        if (rich != null) {
            if (selectedShapeIds.isNotEmpty()) {
                for (sh in rich.shapes) {
                    if (sh.id in selectedShapeIds) {
                        val b = Rect2D(
                            min(sh.startX, sh.endX),
                            min(sh.startY, sh.endY),
                            max(sh.startX, sh.endX),
                            max(sh.startY, sh.endY),
                        )
                        union = union?.union(b) ?: b
                    }
                }
            }
            if (selectedTextBoxIds.isNotEmpty()) {
                for (tb in rich.textBoxes) {
                    if (tb.id in selectedTextBoxIds) {
                        val b = Rect2D(tb.x, tb.y, tb.x + tb.width, tb.y + tb.height)
                        union = union?.union(b) ?: b
                    }
                }
            }
            if (selectedImageIds.isNotEmpty()) {
                for (img in rich.images) {
                    if (img.id in selectedImageIds) {
                        val b = Rect2D(img.x, img.y, img.x + img.width, img.y + img.height)
                        union = union?.union(b) ?: b
                    }
                }
            }
        }
        cachedSelectionPageBounds = union
        return union
    }

    private fun computeSelectionScreenBounds(): RectF? {
        val pid = selectedPageId ?: return null
        val box = computeSelectionPageBounds() ?: return null
        val transform = viewport.pageToScreenTransform(pid) ?: return null
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val pad = 12f * density
        val screenBox = transform.mapBoundingBox(box).expanded(pad)
        var left = screenBox.left
        var top = screenBox.top
        var right = screenBox.right
        var bottom = screenBox.bottom
        val minSide = 56f * density
        if (right - left < minSide) {
            val mid = (left + right) * 0.5f
            left = mid - minSide * 0.5f
            right = mid + minSide * 0.5f
        }
        if (bottom - top < minSide) {
            val mid = (top + bottom) * 0.5f
            top = mid - minSide * 0.5f
            bottom = mid + minSide * 0.5f
        }
        return RectF(left, top, right, bottom)
    }

    private var lastReportedPannedAway: Boolean = false

    fun computePageContentBounds(pageId: String, visibleLayerIds: Set<String> = emptySet()): Rect2D? {
        fun isVis(layerId: String) = visibleLayerIds.isEmpty() || layerId.isEmpty() || layerId in visibleLayerIds
        var bounds: Rect2D? = null
        fun expand(r: Rect2D) {
            bounds = bounds?.union(r) ?: r
        }
        for (s in strokesByPage[pageId].orEmpty()) {
            if (!isVis(s.layerId) || s.points.isEmpty()) continue
            expand(s.computeWorldBounds())
        }
        val rich = richByPage[pageId]
        if (rich != null) {
            for (tb in rich.textBoxes) if (isVis(tb.layerId)) expand(Rect2D(tb.x, tb.y, tb.x + tb.width, tb.y + tb.height))
            for (img in rich.images) if (isVis(img.layerId)) expand(Rect2D(img.x, img.y, img.x + img.width, img.y + img.height))
            for (sh in rich.shapes) if (isVis(sh.layerId)) expand(Rect2D(min(sh.startX, sh.endX), min(sh.startY, sh.endY), max(sh.startX, sh.endX), max(sh.startY, sh.endY)))
            for (tbl in rich.tables) if (isVis(tbl.layerId)) expand(Rect2D(tbl.x, tbl.y, tbl.x + tbl.width, tbl.y + tbl.height))
            for (q in rich.quotes) for (r in q.rects) expand(r)
        }
        return bounds
    }

    fun recenterInfiniteCanvas() {
        val page = pages.firstOrNull() ?: return
        val visibleIds = layers.filter { it.visible }.mapTo(LinkedHashSet()) { it.id }
        val contentBounds = computePageContentBounds(page.id, visibleIds)
        if (viewport.isVerticalScroll) {
            viewport.fitPageWidth(0)
        } else if (contentBounds != null) {
            viewport.fitWorldBounds(contentBounds.expanded(120f))
        } else {
            viewport.fitPageWidth(0)
        }
        dryView.invalidate()
        overlayView.invalidate()
        notifyViewportChanged()
    }

    private fun computeUnboundedWorldBounds(): Rect2D {
        var bounds = Rect2D(-400f, -400f, 2400f, 2400f)
        val pid = pages.firstOrNull()?.id ?: return bounds
        computePageContentBounds(pid)?.let { cb ->
            bounds = bounds.union(cb.expanded(300f))
        }
        val vis = viewport.visibleWorldRect()
        return bounds.union(vis.expanded(200f))
    }

    private fun checkInfinitePannedAway(): Boolean {
        if (!viewport.isInfinite) return false
        val page = pages.firstOrNull() ?: return false
        val vis = viewport.visibleWorldRect()
        if (viewport.isVerticalScroll) {
            return vis.top > 900f
        }
        val contentBounds = computePageContentBounds(page.id)
        return if (contentBounds != null) {
            !vis.intersects(contentBounds.expanded(120f))
        } else {
            val origin = Rect2D(460f, 460f, 1460f, 1460f)
            !vis.intersects(origin)
        }
    }

    private fun notifyViewportChanged() {
        val idx = viewport.currentPageIndex()
        if (idx != lastReportedPageIndex) {
            lastReportedPageIndex = idx
            callbacks?.onCurrentPageChanged(idx)
        }
        val pannedAway = checkInfinitePannedAway()
        if (pannedAway != lastReportedPannedAway) {
            lastReportedPannedAway = pannedAway
            callbacks?.onInfinitePannedAwayChanged(pannedAway)
        }
        callbacks?.onViewportChanged(idx, viewport.zoom, viewport.offsetX, viewport.offsetY)
        if (selectedRichKind != null) {
            callbacks?.onRichElementSelected(selectedRichKind, selectedRichPageId, selectedRichId, getSelectedRichScreenBounds())
        }
        scheduleZoomTileUpdate()
    }

    private fun scheduleZoomTileUpdate() {
        zoomTileRunnable?.let { removeCallbacks(it) }
        if (viewport.isInfinite || viewport.zoom <= 1.35f || pages.isEmpty()) {
            zoomTileRunnable = null
            return
        }
        val r = Runnable {
            requestCrispPdfZoomTilesForVisibleViewport()
        }
        zoomTileRunnable = r
        postDelayed(r, 110L)
    }

    private fun requestCrispPdfZoomTilesForVisibleViewport() {
        val cb = callbacks ?: return
        val zoom = viewport.zoom
        if (viewport.isInfinite || zoom <= 1.35f || width <= 0 || height <= 0) return
        val visWorld = viewport.visibleWorldRect()
        val visRange = viewport.visiblePageIndices()
        if (visRange.isEmpty()) return

        // Prioritize the current page and at most 1 adjacent visible PDF page
        val candidateIndices = ArrayList<Int>(2)
        val curIdx = viewport.currentPageIndex()
        if (curIdx in visRange) candidateIndices.add(curIdx)
        for (idx in visRange) {
            if (idx != curIdx && candidateIndices.size < 2) candidateIndices.add(idx)
        }

        for (idx in candidateIndices) {
            val page = pages.getOrNull(idx) ?: continue
            if (page.pdfPageIndex < 0) continue
            val frame = viewport.getPageWorldFrame(page.id) ?: continue
            val (baseW, baseH) = page.resolvedSize()
            if (baseW <= 1f || baseH <= 1f) continue

            val visLeft = max(0f, visWorld.left - frame.left)
            val visTop = max(0f, visWorld.top - frame.top)
            val visRight = min(frame.width, visWorld.right - frame.left)
            val visBottom = min(frame.height, visWorld.bottom - frame.top)
            if (visRight <= visLeft || visBottom <= visTop) continue

            val (unrotW, unrotH) = page.paperSpec.resolvedSize(page.orientation, com.fossnotes.core.model.PageRotation.DEG_0)
            var nl: Float
            var nt: Float
            var nr: Float
            var nb: Float
            if (page.rotation == com.fossnotes.core.model.PageRotation.DEG_0) {
                nl = ((visLeft - page.marginLeftPx) / baseW).coerceIn(0f, 1f)
                nt = ((visTop - page.marginTopPx) / baseH).coerceIn(0f, 1f)
                nr = ((visRight - page.marginLeftPx) / baseW).coerceIn(0f, 1f)
                nb = ((visBottom - page.marginTopPx) / baseH).coerceIn(0f, 1f)
            } else {
                val cx = page.marginLeftPx + baseW * 0.5f
                val cy = page.marginTopPx + baseH * 0.5f
                val rad = Math.toRadians(-page.rotation.degrees.toDouble())
                val cosA = cos(rad).toFloat()
                val sinA = sin(rad).toFloat()
                val corners = listOf(
                    visLeft to visTop,
                    visRight to visTop,
                    visRight to visBottom,
                    visLeft to visBottom,
                )
                var minUx = Float.MAX_VALUE
                var minUy = Float.MAX_VALUE
                var maxUx = -Float.MAX_VALUE
                var maxUy = -Float.MAX_VALUE
                for ((px, py) in corners) {
                    val dx = px - cx
                    val dy = py - cy
                    val ux = dx * cosA - dy * sinA + unrotW * 0.5f
                    val uy = dx * sinA + dy * cosA + unrotH * 0.5f
                    if (ux < minUx) minUx = ux
                    if (uy < minUy) minUy = uy
                    if (ux > maxUx) maxUx = ux
                    if (uy > maxUy) maxUy = uy
                }
                nl = (minUx / unrotW).coerceIn(0f, 1f)
                nt = (minUy / unrotH).coerceIn(0f, 1f)
                nr = (maxUx / unrotW).coerceIn(0f, 1f)
                nb = (maxUy / unrotH).coerceIn(0f, 1f)
            }
            if (nr - nl < 0.01f || nb - nt < 0.01f) continue

            // Add 12% overscan padding around visible slice so small pans keep using the crisp tile
            val padX = (nr - nl) * 0.12f
            val padY = (nb - nt) * 0.12f
            val reqL = (nl - padX).coerceIn(0f, 0.99f)
            val reqT = (nt - padY).coerceIn(0f, 0.99f)
            val reqR = (nr + padX).coerceIn(reqL + 0.01f, 1f)
            val reqB = (nb + padY).coerceIn(reqT + 0.01f, 1f)

            val existingTile = pdfZoomTileProvider?.invoke(page)
            if (existingTile != null &&
                !existingTile.bitmap.isRecycled &&
                existingTile.pdfPageIndex == page.pdfPageIndex &&
                existingTile.normLeft <= nl + 0.005f &&
                existingTile.normTop <= nt + 0.005f &&
                existingTile.normRight >= nr - 0.005f &&
                existingTile.normBottom >= nb - 0.005f &&
                abs(existingTile.zoomLevel - zoom) / zoom.coerceAtLeast(1f) < 0.18f
            ) {
                continue
            }

            // Target native display pixels for the visible region (capped at 2048px for RAM safety)
            val densityBoost = 1.15f
            val tileW = ((reqR - reqL) * unrotW * zoom * densityBoost).roundToInt().coerceIn(256, 2048)
            val tileH = ((reqB - reqT) * unrotH * zoom * densityBoost).roundToInt().coerceIn(256, 2048)
            cb.onPdfZoomTileNeeded(page, reqL, reqT, reqR, reqB, tileW, tileH, zoom)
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

            if (viewport.isInfinite) {
                val page = pages.firstOrNull() ?: return
                val frame = viewport.getPageWorldFrame(page.id) ?: return
                val topLeft = viewport.worldToScreen(frame.left, frame.top)
                val policy = inversionPolicyForPage(page)
                val excluding = lassoDragActive && lassoDragPageId == page.id
                pageCache.drawInfinitePage(
                    canvas = canvas,
                    page = page,
                    strokes = strokesByPage[page.id].orEmpty(),
                    richElements = richByPage[page.id] ?: PageRichElements(),
                    visibleLayerIds = visibleLayerIds,
                    layerOrder = layerOrder,
                    screenOffsetX = topLeft.x,
                    screenOffsetY = topLeft.y,
                    currentZoom = viewport.zoom,
                    visibleWorldRect = viewport.visibleWorldRect(),
                    isVerticalScroll = viewport.isVerticalScroll,
                    inversionPolicy = policy,
                    audioSyncOffsets = audioSyncOffsets,
                    audioPlayheadMs = audioPlayheadMs,
                    hiddenTextBoxTextId = inlineEditingTextBoxId,
                    hiddenTableCell = inlineEditingTableCell,
                    excludedStrokeIds = if (excluding) selectedIds else emptySet(),
                    excludedShapeIds = if (excluding) selectedShapeIds else emptySet(),
                    excludedTextBoxIds = if (excluding) selectedTextBoxIds else emptySet(),
                    excludedImageIds = if (excluding) selectedImageIds else emptySet(),
                )
                return
            }

            for (idx in visibleRange) {
                val page = pages.getOrNull(idx) ?: continue
                val frame = viewport.getPageWorldFrame(page.id) ?: continue
                val topLeft = viewport.worldToScreen(frame.left, frame.top)
                val screenW = frame.width * viewport.zoom
                val screenH = frame.height * viewport.zoom

                canvas.drawRect(
                    topLeft.x + 3f,
                    topLeft.y + 4f,
                    topLeft.x + screenW + 3f,
                    topLeft.y + screenH + 4f,
                    shadowPaint,
                )

                val policy = inversionPolicyForPage(page)
                val pdfBmp = resolvePdfBitmap(page)
                val zoomTile = if (viewport.zoom > 1.35f && page.pdfPageIndex >= 0) {
                    pdfZoomTileProvider?.invoke(page)
                } else {
                    null
                }
                val excluding = lassoDragActive && lassoDragPageId == page.id
                pageCache.drawPage(
                    canvas = canvas,
                    page = page,
                    strokes = strokesByPage[page.id].orEmpty(),
                    richElements = richByPage[page.id] ?: PageRichElements(),
                    pdfPageBitmap = pdfBmp,
                    pdfZoomTile = zoomTile,
                    visibleLayerIds = visibleLayerIds,
                    layerOrder = layerOrder,
                    layerVisibilityMask = layerMask,
                    screenOffsetX = topLeft.x,
                    screenOffsetY = topLeft.y,
                    currentZoom = viewport.zoom,
                    inversionPolicy = policy,
                    bypassRenderNodeCache = bypassCache,
                    audioSyncOffsets = audioSyncOffsets,
                    audioPlayheadMs = audioPlayheadMs,
                    hiddenTextBoxTextId = inlineEditingTextBoxId,
                    hiddenTableCell = inlineEditingTableCell,
                    excludedStrokeIds = if (excluding) selectedIds else emptySet(),
                    excludedShapeIds = if (excluding) selectedShapeIds else emptySet(),
                    excludedTextBoxIds = if (excluding) selectedTextBoxIds else emptySet(),
                    excludedImageIds = if (excluding) selectedImageIds else emptySet(),
                )

                canvas.drawRect(topLeft.x, topLeft.y, topLeft.x + screenW, topLeft.y + screenH, borderPaint)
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
        private val selectionFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x143E7BFA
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
        private val laserGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val laserCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val laserDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xDD1A1C20.toInt()
            style = Paint.Style.FILL
        }
        private val stabilizerTetherPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x773E7BFA
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val stabilizerTipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x993E7BFA.toInt()
            style = Paint.Style.STROKE
        }
        private val pathScratch = Path()
        private val pageMatrixScratch = Matrix()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val density = resources.displayMetrics.density.coerceAtLeast(1f)

            // Zero-lag live Lasso drag layer: render ONLY selected strokes & rich items with live GPU matrix
            if (lassoDragActive && lassoDragPageId != null) {
                val dragPid = lassoDragPageId!!
                val tr = viewport.pageToScreenTransform(dragPid)
                val page = pages.firstOrNull { it.id == dragPid }
                if (tr != null && page != null) {
                    val policy = inversionPolicyForPage(page)
                    val visibleLayerIds = layers.filter { it.visible }.mapTo(LinkedHashSet()) { it.id }
                    val layerOrder = layers.map { it.id }
                    pageMatrixScratch.setValues(tr.toMatrix9())
                    canvas.save()
                    canvas.concat(pageMatrixScratch)
                    canvas.concat(lassoDragLiveMatrix)
                    val dragRich = PageRichElements(
                        images = dragBeforeImages.values.toList(),
                        shapes = dragBeforeShapes.values.toList(),
                        textBoxes = dragBeforeTextBoxes.values.toList(),
                    )
                    val selStrokes = if (selectedIds.isNotEmpty()) {
                        strokesByPage[dragPid].orEmpty().filter { it.id in selectedIds }
                    } else {
                        emptyList()
                    }
                    pageCache.drawUnifiedCanvasElements(
                        canvas = canvas,
                        strokes = selStrokes,
                        richElements = dragRich,
                        visibleLayerIds = visibleLayerIds,
                        layerOrder = layerOrder,
                        inversionPolicy = policy,
                        canvasScale = viewport.zoom * max(dragLastScaleX, dragLastScaleY),
                    )
                    canvas.restore()
                }
            }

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
            // Active Lasso selection box with 8 resize handles (4 corners + 4 edges), move grip, and live scale badge
            computeSelectionScreenBounds()?.let { box ->
                canvas.drawRoundRect(box, 10f, 10f, selectionFillPaint)
                canvas.drawRoundRect(box, 10f, 10f, selectionRectPaint)
                val cornerHr = 7.5f * density
                val edgeHr = 5.5f * density
                val corners = listOf(
                    box.left to box.top,
                    box.right to box.top,
                    box.right to box.bottom,
                    box.left to box.bottom,
                )
                for ((cx, cy) in corners) {
                    canvas.drawCircle(cx, cy, cornerHr, richHandleFillPaint)
                    canvas.drawCircle(cx, cy, cornerHr, richBorderPaint)
                }
                val edges = listOf(
                    box.centerX() to box.top,
                    box.right to box.centerY(),
                    box.centerX() to box.bottom,
                    box.left to box.centerY(),
                )
                for ((ex, ey) in edges) {
                    canvas.drawCircle(ex, ey, edgeHr, richHandleFillPaint)
                    canvas.drawCircle(ex, ey, edgeHr, richBorderPaint)
                }
                // Move grip badge at top-left outside corner
                val gripR = 12f * density
                val gx = box.left - 14f * density
                val gy = box.top - 14f * density
                canvas.drawCircle(gx, gy, gripR, richGripBgPaint)
                richGripTextPaint.textSize = 13f * density
                canvas.drawText("✥", gx, gy + 4.5f * density, richGripTextPaint)

                // Live resize scale percentage pill while resizing strokes
                activeLassoScaleBadge?.let { label ->
                    richGripTextPaint.textSize = 12.5f * density
                    val tw = richGripTextPaint.measureText(label) + 20f * density
                    val th = 26f * density
                    val bx = box.centerX()
                    val by = box.top - 26f * density
                    val pill = RectF(bx - tw * 0.5f, by - th * 0.5f, bx + tw * 0.5f, by + th * 0.5f)
                    canvas.drawRoundRect(pill, th * 0.5f, th * 0.5f, badgeBgPaint)
                    canvas.drawText(label, bx, by + 4.5f * density, richGripTextPaint)
                }
            }

            // Selected TextBox / Table / Image / Shape direct-manipulation frame + 8 handles + rotate handle
            if (selectedRichKind != null) {
                val pid = selectedRichPageId
                val id = selectedRichId
                val rich = if (pid != null) richByPage[pid] else null
                val isLocked = when (selectedRichKind) {
                    SelectedRichKind.TEXT_BOX -> rich?.textBoxes?.firstOrNull { it.id == id }?.isLocked == true
                    SelectedRichKind.TABLE -> rich?.tables?.firstOrNull { it.id == id }?.isLocked == true
                    SelectedRichKind.IMAGE -> rich?.images?.firstOrNull { it.id == id }?.isLocked == true
                    else -> false
                }
                val imgPair = if (selectedRichKind == SelectedRichKind.IMAGE) getSelectedImageUnrotatedScreenRect() else null
                val box = imgPair?.first ?: getSelectedRichScreenBounds()
                val rotDeg = imgPair?.second ?: 0f

                if (box != null) {
                    canvas.save()
                    if (abs(rotDeg) > 0.1f) {
                        canvas.rotate(rotDeg, box.centerX(), box.centerY())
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
                        val gripR = 12f * density
                        val gx = box.left - 12f * density
                        val gy = box.top - 12f * density
                        canvas.drawCircle(gx, gy, gripR, richGripBgPaint)
                        richGripTextPaint.textSize = 13f * density
                        canvas.drawText("✥", gx, gy + 4.5f * density, richGripTextPaint)

                        // Bottom rotation handle for Images
                        if (selectedRichKind == SelectedRichKind.IMAGE) {
                            val rotStemY = box.bottom + 28f * density
                            canvas.drawLine(box.centerX(), box.bottom, box.centerX(), rotStemY - 12f * density, richBorderPaint)
                            canvas.drawCircle(box.centerX(), rotStemY, 13f * density, richGripBgPaint)
                            richGripTextPaint.textSize = 13f * density
                            canvas.drawText("↻", box.centerX(), rotStemY + 4.5f * density, richGripTextPaint)
                        }
                    } else {
                        val gripR = 12f * density
                        val gx = box.left - 12f * density
                        val gy = box.top - 12f * density
                        canvas.drawCircle(gx, gy, gripR, richGripBgPaint)
                        richGripTextPaint.textSize = 12f * density
                        canvas.drawText("🔒", gx, gy + 4.5f * density, richGripTextPaint)
                    }
                    canvas.restore()

                    // Highlight currently inline-edited table cell
                    if (selectedRichKind == SelectedRichKind.TABLE && pid != null) {
                        val activeCell = inlineEditingTableCell
                        if (activeCell != null && activeCell.first == id) {
                            getTableCellScreenRect(pid, id, activeCell.second, activeCell.third)?.let { cellRect ->
                                canvas.drawRect(cellRect, selectionFillPaint)
                                canvas.drawRect(cellRect, richBorderPaint)
                            }
                        }
                    }

                    // Live rotation angle pill above image while dragging rotation handle
                    activeRotationBadgeDeg?.let { deg ->
                        val label = "${deg}°"
                        richGripTextPaint.textSize = 13f * density
                        val tw = richGripTextPaint.measureText(label) + 20f * density
                        val th = 26f * density
                        val bx = box.centerX()
                        val by = box.top - 28f * density
                        val pill = RectF(bx - tw * 0.5f, by - th * 0.5f, bx + tw * 0.5f, by + th * 0.5f)
                        canvas.drawRoundRect(pill, th * 0.5f, th * 0.5f, badgeBgPaint)
                        canvas.drawText(label, bx, by + 4.5f * density, richGripTextPaint)
                    }
                }
            }

            // Active real-time dynamic wet stroke (Fountain, Calligraphy, Ballpoint, Pencil)
            val dynPid = dynamicStrokePageId
            if (dynPid != null && dynamicStrokePoints.isNotEmpty()) {
                val tr = viewport.pageToScreenTransform(dynPid)
                if (tr != null) {
                    val m = Matrix().apply { setValues(tr.toMatrix9()) }
                    canvas.save()
                    canvas.concat(m)
                    DynamicStrokeRenderer.drawPolyline(
                        canvas = canvas,
                        points = dynamicStrokePoints,
                        brushFamilyId = dynamicStrokeFamilyId,
                        baseSize = dynamicStrokeSize,
                        colorArgb = dynamicStrokeWetColorArgb,
                        params = dynamicStrokeParams,
                    )
                    canvas.restore()
                    // Subtle Lazy Brush pulled-string tether connecting stabilized nib to live stylus tip
                    val stab = dynamicStrokeStabilizer
                    if (stab != null && stab.isLazyActive) {
                        val bScreen = tr.mapPoint(stab.currentBrushX, stab.currentBrushY)
                        val pScreen = tr.mapPoint(stab.currentPointerX, stab.currentPointerY)
                        if (hypot((pScreen.x - bScreen.x).toDouble(), (pScreen.y - bScreen.y).toDouble()) > 2.0 * density) {
                            stabilizerTetherPaint.strokeWidth = 1.25f * density
                            canvas.drawLine(bScreen.x, bScreen.y, pScreen.x, pScreen.y, stabilizerTetherPaint)
                            stabilizerTipPaint.strokeWidth = 1.25f * density
                            canvas.drawCircle(pScreen.x, pScreen.y, 4.0f * density, stabilizerTipPaint)
                        }
                    }
                }
            }

            // Live Straight-Line Highlighter preview (renders in exact selected toolbar color)
            if (straightHighlightPageId != null && straightHighlightStartPage != null && straightHighlightEndPage != null) {
                val pid = straightHighlightPageId!!
                val tr = viewport.pageToScreenTransform(pid)
                if (tr != null) {
                    val baseColor = activeColorArgb
                    val inAlpha = Color.alpha(baseColor)
                    val hlAlpha = if (inAlpha >= 245) 110 else inAlpha.coerceIn(25, 220)
                    val p0 = tr.mapPoint(straightHighlightStartPage!!.x, straightHighlightStartPage!!.y)
                    val p1 = tr.mapPoint(straightHighlightEndPage!!.x, straightHighlightEndPage!!.y)
                    val hlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = (baseColor and 0x00FFFFFF) or (hlAlpha shl 24)
                        style = Paint.Style.STROKE
                        strokeWidth = straightHighlightEffectiveSize.coerceAtLeast(6f) * viewport.zoom
                        strokeCap = if (highlighterTipStyle == HighlighterTipStyle.ROUND) Paint.Cap.ROUND else Paint.Cap.BUTT
                    }
                    canvas.drawLine(p0.x, p0.y, p1.x, p1.y, hlPaint)
                }
            }

            // Laser Pointer Trail / Spotlight Dot
            if (laserSegments.isNotEmpty()) {
                drawLaserOverlay(canvas, density)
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

            // Ruler straightedge preview line (renders in exact selected toolbar color)
            if (rulerLinePageId != null && rulerLineStartPage != null && rulerLineEndPage != null) {
                val pid = rulerLinePageId!!
                val tr = viewport.pageToScreenTransform(pid)
                if (tr != null) {
                    val baseColor = activeColorArgb
                    val p0 = tr.mapPoint(rulerLineStartPage!!.x, rulerLineStartPage!!.y)
                    val p1 = tr.mapPoint(rulerLineEndPage!!.x, rulerLineEndPage!!.y)
                    val isHl = rulerLineTool == ToolKind.HIGHLIGHTER
                    val sw = (if (isHl) rulerLineEffectiveSize.coerceAtLeast(6f) else rulerLineEffectiveSize) * viewport.zoom
                    val finalColor = if (isHl) {
                        val a = Color.alpha(baseColor).let { if (it >= 245) 110 else it.coerceIn(25, 220) }
                        (baseColor and 0x00FFFFFF) or (a shl 24)
                    } else {
                        BrushDynamics.computeInkFlowColor(
                            baseColor,
                            inkFlow,
                            appliesInkFlow = rulerLineTool == ToolKind.FOUNTAIN || rulerLineTool == ToolKind.CALLIGRAPHY,
                            isPencil = rulerLineTool == ToolKind.PENCIL,
                        )
                    }
                    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = finalColor
                        style = Paint.Style.STROKE
                        strokeWidth = sw
                        strokeCap = if (isHl && highlighterTipStyle == HighlighterTipStyle.FLAT) Paint.Cap.BUTT else Paint.Cap.ROUND
                        if (!isHl && strokeLineStyle != StrokeLineStyle.SOLID) {
                            pathEffect = when (strokeLineStyle) {
                                StrokeLineStyle.DASHED -> DashPathEffect(floatArrayOf(sw * 3.2f, sw * 2.2f), 0f)
                                StrokeLineStyle.DOTTED -> DashPathEffect(floatArrayOf(1f, sw * 2.3f), 0f)
                                StrokeLineStyle.SOLID -> null
                            }
                        }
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
                            val tape = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = studyTapeColorArgb }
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

            // On-screen Physical Ruler & Protractor
            if (ruler.visible) {
                drawRulerAndProtractor(canvas, density)
            }

            // Infinite Canvas Mini Map (2D Infinite only; draggable via top grip bar to Top/Bottom/Left/Right/corners)
            if (viewport.isUnbounded && showMiniMapEnabled && width > 240 && height > 280) {
                drawMiniMap(canvas)
            }
        }

        private fun drawLaserOverlay(canvas: Canvas, density: Float) {
            val now = System.currentTimeMillis()
            val fadeMs = (laserFadeSeconds * 1000f).toLong().coerceAtLeast(500L)
            val rgb = laserColorArgb and 0x00FFFFFF

            if (laserMode == LaserMode.SPOTLIGHT) {
                val head = laserSegments.lastOrNull()?.points?.lastOrNull() ?: return
                val age = if (laserPointerDown) 0L else (now - head.timeMs)
                if (age >= fadeMs) {
                    laserSegments.clear()
                    return
                }
                val alphaFrac = (1f - age.toFloat() / fadeMs).coerceIn(0f, 1f)
                val p = viewport.worldToScreen(head.worldX, head.worldY)
                laserDotPaint.color = rgb or (((alphaFrac * 70f).toInt().coerceIn(0, 255)) shl 24)
                canvas.drawCircle(p.x, p.y, 22f * density, laserDotPaint)
                laserDotPaint.color = rgb or (((alphaFrac * 165f).toInt().coerceIn(0, 255)) shl 24)
                canvas.drawCircle(p.x, p.y, 11f * density, laserDotPaint)
                laserDotPaint.color = 0x00FFFFFF or (((alphaFrac * 255f).toInt().coerceIn(0, 255)) shl 24)
                canvas.drawCircle(p.x, p.y, 5f * density, laserDotPaint)
                if (!laserPointerDown) postInvalidateOnAnimation()
                return
            }

            // Multi-segment smooth tapered laser trail in continuous world space (seamless across PDF page gaps)
            val segIter = laserSegments.iterator()
            while (segIter.hasNext()) {
                val seg = segIter.next()
                seg.points.removeAll { now - it.timeMs >= fadeMs }
                if (seg.points.isEmpty()) segIter.remove()
            }
            if (laserSegments.isEmpty()) return

            val curvePath = Path()
            val lastSegIndex = laserSegments.lastIndex
            for ((segIndex, seg) in laserSegments.withIndex()) {
                val pts = seg.points
                if (pts.size == 1) {
                    val s = pts[0]
                    val p = viewport.worldToScreen(s.worldX, s.worldY)
                    val alphaFrac = (1f - (now - s.timeMs).toFloat() / fadeMs).coerceIn(0f, 1f)
                    laserDotPaint.color = rgb or (((alphaFrac * 160f).toInt().coerceIn(0, 255)) shl 24)
                    canvas.drawCircle(p.x, p.y, 10f * density * (0.4f + 0.6f * alphaFrac), laserDotPaint)
                    laserDotPaint.color = 0x00FFFFFF or (((alphaFrac * 255f).toInt().coerceIn(0, 255)) shl 24)
                    canvas.drawCircle(p.x, p.y, 4.5f * density * (0.4f + 0.6f * alphaFrac), laserDotPaint)
                    continue
                }
                val screenPts = Array(pts.size) { i -> viewport.worldToScreen(pts[i].worldX, pts[i].worldY) }
                for (i in 1 until screenPts.size) {
                    val rawFrac = (1f - (now - pts[i].timeMs).toFloat() / fadeMs).coerceIn(0f, 1f)
                    val posFrac = i.toFloat() / (screenPts.size - 1).coerceAtLeast(1)
                    val taper = (rawFrac * (0.25f + 0.75f * posFrac)).coerceIn(0f, 1f)
                    val eased = taper * taper * (3f - 2f * taper) // smoothstep

                    val prevMidX = if (i == 1) screenPts[0].x else (screenPts[i - 2].x + screenPts[i - 1].x) * 0.5f
                    val prevMidY = if (i == 1) screenPts[0].y else (screenPts[i - 2].y + screenPts[i - 1].y) * 0.5f
                    val nextMidX = if (i == screenPts.size - 1) screenPts[i].x else (screenPts[i - 1].x + screenPts[i].x) * 0.5f
                    val nextMidY = if (i == screenPts.size - 1) screenPts[i].y else (screenPts[i - 1].y + screenPts[i].y) * 0.5f

                    curvePath.reset()
                    curvePath.moveTo(prevMidX, prevMidY)
                    curvePath.quadTo(screenPts[i - 1].x, screenPts[i - 1].y, nextMidX, nextMidY)

                    // Outer soft neon halo
                    laserGlowPaint.strokeWidth = 14f * density * (0.15f + 0.85f * eased)
                    laserGlowPaint.color = rgb or (((eased * 115f).toInt().coerceIn(0, 255)) shl 24)
                    canvas.drawPath(curvePath, laserGlowPaint)

                    // Mid vivid neon beam
                    laserGlowPaint.strokeWidth = 7f * density * (0.2f + 0.8f * eased)
                    laserGlowPaint.color = rgb or (((eased * 210f).toInt().coerceIn(0, 255)) shl 24)
                    canvas.drawPath(curvePath, laserGlowPaint)

                    // Bright glowing white core
                    laserCorePaint.strokeWidth = 3.2f * density * (0.2f + 0.8f * eased)
                    laserCorePaint.color = 0x00FFFFFF or (((eased * 250f).toInt().coerceIn(0, 255)) shl 24)
                    canvas.drawPath(curvePath, laserCorePaint)
                }

                // Draw bright leading head dot only on the active/latest trail segment
                if (segIndex == lastSegIndex) {
                    val headSample = pts.last()
                    val headScreen = screenPts.last()
                    val headFrac = (1f - (now - headSample.timeMs).toFloat() / fadeMs).coerceIn(0f, 1f)
                    laserDotPaint.color = rgb or (((headFrac * 95f).toInt().coerceIn(0, 255)) shl 24)
                    canvas.drawCircle(headScreen.x, headScreen.y, 13f * density * (0.5f + 0.5f * headFrac), laserDotPaint)
                    laserDotPaint.color = rgb or (((headFrac * 200f).toInt().coerceIn(0, 255)) shl 24)
                    canvas.drawCircle(headScreen.x, headScreen.y, 7f * density * (0.5f + 0.5f * headFrac), laserDotPaint)
                    laserDotPaint.color = 0x00FFFFFF or (((headFrac * 255f).toInt().coerceIn(0, 255)) shl 24)
                    canvas.drawCircle(headScreen.x, headScreen.y, 3.6f * density * (0.5f + 0.5f * headFrac), laserDotPaint)
                }
            }
            postInvalidateOnAnimation()
        }

        private fun drawRulerAndProtractor(canvas: Canvas, density: Float) {
            canvas.save()
            canvas.translate(ruler.centerX, ruler.centerY)
            canvas.rotate(ruler.angleDeg)
            val halfL = ruler.lengthPx * 0.5f
            val halfT = ruler.thicknessPx * 0.5f
            val corner = 8f * density
            val rect = RectF(-halfL, -halfT, halfL, halfT)

            val bodyBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6222832.toInt() }
            val bodyBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (rulerLinePageId != null || resizingRulerThickness || resizingRulerHandle) {
                    0xFF64B5F6.toInt()
                } else {
                    0xCC607D8B.toInt()
                }
                style = Paint.Style.STROKE
                strokeWidth = 1.6f * density
            }
            val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xCCE2E8F0.toInt()
                strokeWidth = 1.2f * density
            }
            val tickLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xBB94A3B8.toInt()
                textSize = 8.5f * density
                textAlign = Paint.Align.CENTER
            }

            canvas.drawRoundRect(rect, corner, corner, bodyBg)
            canvas.drawRoundRect(rect, corner, corner, bodyBorder)

            // Density-scaled millimeter / centimeter graduations along both straightedges
            val mmStep = 5.5f * density
            val maxTickLen = (halfT * 0.42f).coerceAtLeast(3.5f * density)
            var x = -halfL + 10f * density
            var tickIdx = 0
            val thickHandleX = ruler.thicknessHandleLocalX(density)
            val rotX = ruler.rotateHandleLocalX(density)
            val resizeX = ruler.resizeHandleLocalX(density)
            while (x <= halfL - 10f * density) {
                val isMajor = tickIdx % 10 == 0
                val isMid = tickIdx % 5 == 0
                val rawLen = when {
                    isMajor -> 12f * density
                    isMid -> 8f * density
                    else -> 4.5f * density
                }
                val len = min(rawLen, maxTickLen)
                canvas.drawLine(x, -halfT, x, -halfT + len, tickPaint)
                canvas.drawLine(x, halfT, x, halfT - len, tickPaint)
                if (isMajor &&
                    tickIdx > 0 &&
                    halfT >= 28f * density &&
                    abs(x) > 28f * density &&
                    x > thickHandleX + 22f * density &&
                    x < rotX - 22f * density
                ) {
                    canvas.drawText("${tickIdx / 10}", x, -halfT + len + 9f * density, tickLabelPaint)
                }
                x += mmStep
                tickIdx++
            }

            // Adaptive button & badge radii so thin or thick rulers both render crisply
            val badgeR = min(17f * density, (halfT * 0.72f).coerceAtLeast(11f * density))
            val btnR = min(14.5f * density, (halfT * 0.64f).coerceAtLeast(10.5f * density))

            // Center angle degree badge
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2563EB.toInt() }
            canvas.drawCircle(0f, 0f, badgeR, badgePaint)
            val degPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = min(11.5f * density, badgeR * 0.72f)
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("${ruler.normalizedAngleDeg()}°", 0f, degPaint.textSize * 0.36f, degPaint)

            val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = min(14f * density, btnR * 0.96f)
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            val iconBaselineY = iconPaint.textSize * 0.36f

            // Left end: Thickness Resize button (↕ — swipe perpendicular to ruler to make thicker/thinner)
            val thickBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (resizingRulerThickness) 0xFFF59E0B.toInt() else 0xFFB45309.toInt()
            }
            canvas.drawCircle(thickHandleX, 0f, btnR, thickBg)
            canvas.drawText("↕", thickHandleX, iconBaselineY, iconPaint)

            // Right side: Rotate button (↻) and Length/2D Resize button (↔)
            val rotBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (rotatingRulerHandle) 0xFF3B82F6.toInt() else 0xFF1E40AF.toInt()
            }
            canvas.drawCircle(rotX, 0f, btnR, rotBg)
            canvas.drawText("↻", rotX, iconBaselineY, iconPaint)

            val resizeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (resizingRulerHandle) 0xFF10B981.toInt() else 0xFF0F766E.toInt()
            }
            canvas.drawCircle(resizeX, 0f, btnR, resizeBg)
            canvas.drawText("↔", resizeX, iconBaselineY, iconPaint)

            canvas.restore()
        }

        private fun drawMiniMap(canvas: Canvas) {
            val bounds = computeUnboundedWorldBounds()
            val density = resources.displayMetrics.density.coerceAtLeast(1f)
            val corner = 10f * density
            val headerH = miniMapHeaderHeightPx(density)
            val bodyRect = RectF(miniMapRect.left, miniMapRect.top + headerH, miniMapRect.right, miniMapRect.bottom)

            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE61F2329.toInt() }
            val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (movingMiniMap) 0xFF28416E.toInt() else 0xFF2A2F38.toInt()
            }
            val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (movingMiniMap) 0xFF81A6FF.toInt() else 0xFF5A6577.toInt()
                style = Paint.Style.STROKE
                strokeWidth = (if (movingMiniMap) 2.2f else 1.5f) * density
            }

            canvas.drawRoundRect(miniMapRect, corner, corner, bg)
            canvas.save()
            val clipPath = Path().apply { addRoundRect(miniMapRect, corner, corner, Path.Direction.CW) }
            canvas.clipPath(clipPath)

            // Draggable top grip header bar (drag to snap minimap to Top/Bottom/Left/Right/corners)
            canvas.drawRect(miniMapRect.left, miniMapRect.top, miniMapRect.right, bodyRect.top, headerBg)
            val gripW = 28f * density
            val gripH = 3.5f * density
            val gripCx = miniMapRect.centerX()
            val gripCy = miniMapRect.top + headerH * 0.5f
            val gripPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (movingMiniMap) 0xFFFFFFFF.toInt() else 0xAA9AA5B4.toInt()
            }
            canvas.drawRoundRect(
                gripCx - gripW * 0.5f,
                gripCy - gripH * 0.5f,
                gripCx + gripW * 0.5f,
                gripCy + gripH * 0.5f,
                gripH * 0.5f,
                gripH * 0.5f,
                gripPaint,
            )

            canvas.clipRect(bodyRect)
            val scaleX = bodyRect.width() / bounds.width.coerceAtLeast(1f)
            val scaleY = bodyRect.height() / bounds.height.coerceAtLeast(1f)

            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF90CAF9.toInt()
                style = Paint.Style.FILL
            }
            val pid = pages.firstOrNull()?.id
            if (pid != null) {
                for (s in strokesByPage[pid].orEmpty()) {
                    val b = s.computeWorldBounds()
                    val mx = bodyRect.left + (b.centerX - bounds.left) * scaleX
                    val my = bodyRect.top + (b.centerY - bounds.top) * scaleY
                    canvas.drawCircle(mx, my, 2f * density, dotPaint)
                }
                val rich = richByPage[pid]
                if (rich != null) {
                    val richPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0xFF81C784.toInt()
                        style = Paint.Style.FILL
                    }
                    for (tb in rich.textBoxes) {
                        val rx = bodyRect.left + (tb.x - bounds.left) * scaleX
                        val ry = bodyRect.top + (tb.y - bounds.top) * scaleY
                        canvas.drawRect(rx, ry, rx + (tb.width * scaleX).coerceAtLeast(3f), ry + (tb.height * scaleY).coerceAtLeast(2f), richPaint)
                    }
                    for (img in rich.images) {
                        val rx = bodyRect.left + (img.x - bounds.left) * scaleX
                        val ry = bodyRect.top + (img.y - bounds.top) * scaleY
                        canvas.drawRect(rx, ry, rx + (img.width * scaleX).coerceAtLeast(3f), ry + (img.height * scaleY).coerceAtLeast(2f), richPaint)
                    }
                }
            }

            // Draw active viewport rectangle (clamped inside MiniMap body)
            val vis = viewport.visibleWorldRect()
            val vr = RectF(
                (bodyRect.left + (vis.left - bounds.left) * scaleX).coerceIn(bodyRect.left, bodyRect.right),
                (bodyRect.top + (vis.top - bounds.top) * scaleY).coerceIn(bodyRect.top, bodyRect.bottom),
                (bodyRect.left + (vis.right - bounds.left) * scaleX).coerceIn(bodyRect.left, bodyRect.right),
                (bodyRect.top + (vis.bottom - bounds.top) * scaleY).coerceIn(bodyRect.top, bodyRect.bottom),
            )
            val vpPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF3E7BFA.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 2f * density
            }
            val vpFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x333E7BFA }
            canvas.drawRect(vr, vpFill)
            canvas.drawRect(vr, vpPaint)
            canvas.restore()
            canvas.drawRoundRect(miniMapRect, corner, corner, border)
        }
    }
}
