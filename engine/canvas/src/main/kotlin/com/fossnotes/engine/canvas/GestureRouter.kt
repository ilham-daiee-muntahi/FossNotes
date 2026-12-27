package com.fossnotes.engine.canvas

import android.content.Context
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import androidx.input.motionprediction.MotionEventPredictor
import com.fossnotes.core.model.StylusButtonAction
import com.fossnotes.core.model.ToolKind
import kotlin.math.hypot

/**
 * Classifies touch/stylus streams: palm rejection, stylus-only mode, pinch-zoom,
 * single-finger pan, 2-finger tap undo, 3-finger tap redo, and customizable stylus button gestures.
 */
class GestureRouter(
    context: Context,
    hostView: View,
    private val listener: Listener,
) {
    interface Listener {
        fun onPan(dx: Float, dy: Float)
        fun onZoom(scaleFactor: Float, focusX: Float, focusY: Float)
        fun onUndoGesture()
        fun onRedoGesture()
        fun onToolDown(event: MotionEvent, pointerId: Int, predicted: MotionEvent?, toolOverride: ToolKind?)
        fun onToolMove(event: MotionEvent, pointerId: Int, predicted: MotionEvent?, toolOverride: ToolKind?)
        fun onToolUp(event: MotionEvent, pointerId: Int, toolOverride: ToolKind?)
        fun onToolCancel(pointerId: Int)
        fun onStylusButtonTrigger(action: StylusButtonAction) {}
        fun onSingleTap(screenX: Float, screenY: Float): Boolean = false
        fun onDoubleTap(screenX: Float, screenY: Float) {}
        fun onLongPress(screenX: Float, screenY: Float) {}
        fun shouldSuppressLongPress(): Boolean = false
    }

    var activeTool: ToolKind = ToolKind.FOUNTAIN
    var stylusOnlyMode: Boolean = false
    var undoGestureEnabled: Boolean = true
    var suppressInkLongPress: Boolean = false
    var stylusButtonAction: StylusButtonAction = StylusButtonAction.ERASER
    var stylusSecondaryButtonAction: StylusButtonAction = StylusButtonAction.NONE

    private val predictor: MotionEventPredictor? = runCatching { MotionEventPredictor.newInstance(hostView) }.getOrNull()
    private val host: View = hostView
    private val density: Float = context.resources.displayMetrics.density.coerceAtLeast(1f)

    private var activeToolPointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var activeToolOverride: ToolKind? = null
    private var stylusPanActive: Boolean = false
    private var stylusTriggerSwallowStroke: Boolean = false
    private var lastHoverButtonState: Int = 0
    private var lastStylusTriggerMs: Long = 0L

    private var isPanning: Boolean = false
    private var lastPanX: Float = 0f
    private var lastPanY: Float = 0f

    private var multiTapMaxPointers: Int = 0
    private var multiTapDownTimeMs: Long = 0L
    private var multiTapMovedTooMuch: Boolean = false
    private var multiTapStartX: Float = 0f
    private var multiTapStartY: Float = 0f
    private var sawStylusInStream: Boolean = false
    private var hadToolStrokeInStream: Boolean = false
    private var lastSingleTapTimeMs: Long = 0L
    private var lastSingleTapX: Float = 0f
    private var lastSingleTapY: Float = 0f
    private var longPressTriggered: Boolean = false
    private var longPressRunnable: Runnable? = null

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                cancelLongPressTimer()
                listener.onZoom(detector.scaleFactor, detector.focusX, detector.focusY)
                return true
            }
        },
    )

    fun cancelLongPressTimer() {
        longPressRunnable?.let { host.removeCallbacks(it) }
        longPressRunnable = null
    }

    private fun scheduleLongPressTimer(sx: Float, sy: Float, isInkStream: Boolean) {
        cancelLongPressTimer()
        if (isInkStream && suppressInkLongPress) return
        val effTool = activeToolOverride ?: activeTool
        if (activeToolPointerId != MotionEvent.INVALID_POINTER_ID &&
            (effTool == ToolKind.ERASER || effTool == ToolKind.LASER)
        ) return
        if (listener.shouldSuppressLongPress()) return
        val runnable = Runnable {
            longPressTriggered = true
            if (activeToolPointerId != MotionEvent.INVALID_POINTER_ID) {
                listener.onToolCancel(activeToolPointerId)
                activeToolPointerId = MotionEvent.INVALID_POINTER_ID
                activeToolOverride = null
            }
            isPanning = false
            stylusPanActive = false
            listener.onLongPress(sx, sy)
        }
        longPressRunnable = runnable
        host.postDelayed(runnable, 520L)
    }

    /**
     * Handles stylus hover & generic motion button presses (e.g., clicking S Pen / Wacom side button
     * while hovering above the screen for one-shot actions like Undo, Redo, Toggle Eraser, Cycle Colors).
     */
    fun onHoverOrGenericMotion(event: MotionEvent): Boolean {
        val idx = event.actionIndex.coerceIn(0, (event.pointerCount - 1).coerceAtLeast(0))
        val toolType = event.getToolType(idx)
        if (toolType != MotionEvent.TOOL_TYPE_STYLUS && toolType != MotionEvent.TOOL_TYPE_ERASER) {
            return false
        }
        val state = event.buttonState
        val newlyPressed = state and lastHoverButtonState.inv()
        lastHoverButtonState = state
        if (event.actionMasked == MotionEvent.ACTION_HOVER_EXIT) {
            lastHoverButtonState = 0
            return false
        }
        val triggeredAction = when {
            (newlyPressed and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0 -> stylusButtonAction
            (newlyPressed and MotionEvent.BUTTON_STYLUS_SECONDARY) != 0 -> stylusSecondaryButtonAction
            else -> null
        }
        if (triggeredAction != null && isOneShotAction(triggeredAction)) {
            fireOneShotStylusAction(triggeredAction, event.eventTime)
            return true
        }
        return false
    }

    private fun isOneShotAction(action: StylusButtonAction): Boolean = when (action) {
        StylusButtonAction.UNDO,
        StylusButtonAction.REDO,
        StylusButtonAction.TOGGLE_ERASER,
        StylusButtonAction.COLOR_CYCLE,
        -> true
        else -> false
    }

    private fun fireOneShotStylusAction(action: StylusButtonAction, eventTimeMs: Long) {
        if (eventTimeMs - lastStylusTriggerMs < 280L) return
        lastStylusTriggerMs = eventTimeMs
        when (action) {
            StylusButtonAction.UNDO -> listener.onUndoGesture()
            StylusButtonAction.REDO -> listener.onRedoGesture()
            else -> listener.onStylusButtonTrigger(action)
        }
    }

    /** Resolves which StylusButtonAction is currently held on the stylus, if any. */
    private fun activeStylusSideButtonAction(event: MotionEvent): StylusButtonAction? {
        val state = event.buttonState
        if ((state and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0) {
            return stylusButtonAction.takeIf { it != StylusButtonAction.NONE }
        }
        if ((state and MotionEvent.BUTTON_STYLUS_SECONDARY) != 0) {
            return stylusSecondaryButtonAction.takeIf { it != StylusButtonAction.NONE }
        }
        return null
    }

    /** Resolves a hold-tool override for the current stylus down event. */
    private fun resolveToolOverride(event: MotionEvent, toolType: Int): ToolKind? {
        // Physical tail-end eraser on stylus ALWAYS erases regardless of side button config
        if (toolType == MotionEvent.TOOL_TYPE_ERASER) return ToolKind.ERASER
        val btnAction = activeStylusSideButtonAction(event) ?: return null
        return when (btnAction) {
            StylusButtonAction.ERASER -> ToolKind.ERASER
            StylusButtonAction.LASSO -> ToolKind.LASSO
            StylusButtonAction.HIGHLIGHTER -> ToolKind.HIGHLIGHTER
            StylusButtonAction.LASER -> ToolKind.LASER
            else -> null
        }
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val pointerIndex = event.actionIndex
        val toolType = event.getToolType(pointerIndex)
        val isStylus = toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER

        if (isStylus) {
            predictor?.record(event)
            sawStylusInStream = true
        }

        // Handle multi-finger tap undo/redo & pinch-zoom only when no stylus is involved in the touch stream.
        if (!sawStylusInStream && activeToolPointerId == MotionEvent.INVALID_POINTER_ID && !isStylus) {
            scaleDetector.onTouchEvent(event)
        }

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                multiTapMaxPointers = 1
                multiTapDownTimeMs = event.eventTime
                multiTapMovedTooMuch = false
                multiTapStartX = event.x
                multiTapStartY = event.y
                sawStylusInStream = isStylus
                hadToolStrokeInStream = false
                longPressTriggered = false
                stylusPanActive = false
                stylusTriggerSwallowStroke = false

                // Check customizable stylus side button action when stylus touches down
                val sideAction = if (isStylus && toolType != MotionEvent.TOOL_TYPE_ERASER) {
                    activeStylusSideButtonAction(event)
                } else {
                    null
                }
                if (sideAction != null && isOneShotAction(sideAction)) {
                    fireOneShotStylusAction(sideAction, event.eventTime)
                    stylusTriggerSwallowStroke = true
                    return true
                }
                if (sideAction == StylusButtonAction.PAN) {
                    stylusPanActive = true
                    isPanning = true
                    lastPanX = event.x
                    lastPanY = event.y
                    return true
                }

                val overrideTool = if (isStylus) resolveToolOverride(event, toolType) else null
                val shouldUseTool = (overrideTool != null) || (activeTool != ToolKind.HAND && (isStylus || !stylusOnlyMode))
                if (shouldUseTool) {
                    val pointerId = event.getPointerId(pointerIndex)
                    activeToolPointerId = pointerId
                    activeToolOverride = overrideTool
                    hadToolStrokeInStream = true
                    val predicted = if (isStylus) predictor?.predict() else null
                    listener.onToolDown(event, pointerId, predicted, activeToolOverride)
                    predicted?.recycle()
                    // Never cancel an active stylus ink stroke with the 520ms long-press paste timer
                    val effTool = activeToolOverride ?: activeTool
                    if (activeToolOverride == null && !(isStylus && effTool.isInkTool)) {
                        scheduleLongPressTimer(event.x, event.y, isInkStream = effTool.isInkTool)
                    }
                } else {
                    isPanning = true
                    lastPanX = event.x
                    lastPanY = event.y
                    scheduleLongPressTimer(event.x, event.y, isInkStream = false)
                }
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                cancelLongPressTimer()
                multiTapMaxPointers = maxOf(multiTapMaxPointers, event.pointerCount)
                // If stylus touches down while palm/finger is already resting on screen, prioritize the stylus stroke
                if (isStylus && activeToolPointerId == MotionEvent.INVALID_POINTER_ID) {
                    val sideAction = if (toolType != MotionEvent.TOOL_TYPE_ERASER) activeStylusSideButtonAction(event) else null
                    if (sideAction != null && isOneShotAction(sideAction)) {
                        fireOneShotStylusAction(sideAction, event.eventTime)
                        stylusTriggerSwallowStroke = true
                        return true
                    }
                    if (sideAction == StylusButtonAction.PAN) {
                        stylusPanActive = true
                        isPanning = true
                        lastPanX = event.getX(pointerIndex)
                        lastPanY = event.getY(pointerIndex)
                        return true
                    }
                    val overrideTool = resolveToolOverride(event, toolType)
                    if (overrideTool != null || activeTool != ToolKind.HAND) {
                        isPanning = false
                        val pointerId = event.getPointerId(pointerIndex)
                        activeToolPointerId = pointerId
                        activeToolOverride = overrideTool
                        hadToolStrokeInStream = true
                        val predicted = predictor?.predict()
                        listener.onToolDown(event, pointerId, predicted, activeToolOverride)
                        predicted?.recycle()
                        return true
                    }
                }
                // Second finger cancels an in-progress finger stroke (palm rejection / pinch intent),
                // but NEVER disturbs an active stylus stroke.
                if (activeToolPointerId != MotionEvent.INVALID_POINTER_ID) {
                    val activeIdx = event.findPointerIndex(activeToolPointerId)
                    val activeType = if (activeIdx >= 0) event.getToolType(activeIdx) else MotionEvent.TOOL_TYPE_UNKNOWN
                    val activeIsStylus = activeType == MotionEvent.TOOL_TYPE_STYLUS || activeType == MotionEvent.TOOL_TYPE_ERASER
                    if (activeIsStylus) {
                        return true
                    }
                    listener.onToolCancel(activeToolPointerId)
                    activeToolPointerId = MotionEvent.INVALID_POINTER_ID
                    activeToolOverride = null
                }
                if (!sawStylusInStream) {
                    isPanning = true
                    lastPanX = focalX(event)
                    lastPanY = focalY(event)
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (longPressTriggered || stylusTriggerSwallowStroke) return true
                val slop = 14.0 * density
                if (hypot((event.x - multiTapStartX).toDouble(), (event.y - multiTapStartY).toDouble()) > slop) {
                    multiTapMovedTooMuch = true
                    cancelLongPressTimer()
                }
                if (stylusPanActive) {
                    val dx = event.x - lastPanX
                    val dy = event.y - lastPanY
                    listener.onPan(dx, dy)
                    lastPanX = event.x
                    lastPanY = event.y
                    return true
                }
                if (activeToolPointerId != MotionEvent.INVALID_POINTER_ID) {
                    val idx = event.findPointerIndex(activeToolPointerId)
                    if (idx >= 0) {
                        val predicted = if (event.getToolType(idx) == MotionEvent.TOOL_TYPE_STYLUS) predictor?.predict() else null
                        listener.onToolMove(event, activeToolPointerId, predicted, activeToolOverride)
                        predicted?.recycle()
                    }
                    return true
                }
                if (isPanning && !sawStylusInStream) {
                    val fx = focalX(event)
                    val fy = focalY(event)
                    val dx = fx - lastPanX
                    val dy = fy - lastPanY
                    if (!scaleDetector.isInProgress || event.pointerCount >= 2) {
                        listener.onPan(dx, dy)
                    }
                    lastPanX = fx
                    lastPanY = fy
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                cancelLongPressTimer()
                val liftedId = event.getPointerId(pointerIndex)
                if (liftedId == activeToolPointerId) {
                    listener.onToolUp(event, liftedId, activeToolOverride)
                    activeToolPointerId = MotionEvent.INVALID_POINTER_ID
                    activeToolOverride = null
                }
                // Recompute focal point excluding the lifted pointer.
                val remaining = event.pointerCount - 1
                if (remaining > 0) {
                    var sumX = 0f
                    var sumY = 0f
                    for (i in 0 until event.pointerCount) {
                        if (i == pointerIndex) continue
                        sumX += event.getX(i)
                        sumY += event.getY(i)
                    }
                    lastPanX = sumX / remaining
                    lastPanY = sumY / remaining
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                cancelLongPressTimer()
                if (longPressTriggered || stylusTriggerSwallowStroke || stylusPanActive) {
                    longPressTriggered = false
                    stylusTriggerSwallowStroke = false
                    stylusPanActive = false
                    isPanning = false
                    multiTapMaxPointers = 0
                    sawStylusInStream = false
                    hadToolStrokeInStream = false
                    return true
                }
                val liftedId = event.getPointerId(pointerIndex)
                if (liftedId == activeToolPointerId) {
                    lastSingleTapTimeMs = 0L
                    listener.onToolUp(event, liftedId, activeToolOverride)
                    activeToolPointerId = MotionEvent.INVALID_POINTER_ID
                    activeToolOverride = null
                } else if (!sawStylusInStream &&
                    !hadToolStrokeInStream &&
                    !multiTapMovedTooMuch &&
                    (event.eventTime - multiTapDownTimeMs) < 280L
                ) {
                    when (multiTapMaxPointers) {
                        1 -> {
                            val now = event.eventTime
                            val isDoubleTap = lastSingleTapTimeMs > 0L &&
                                (now - lastSingleTapTimeMs) <= 320L &&
                                hypot((event.x - lastSingleTapX).toDouble(), (event.y - lastSingleTapY).toDouble()) <= 44.0 * density
                            if (isDoubleTap) {
                                lastSingleTapTimeMs = 0L
                                listener.onDoubleTap(event.x, event.y)
                            } else {
                                val consumed = listener.onSingleTap(event.x, event.y)
                                if (consumed) {
                                    lastSingleTapTimeMs = 0L
                                } else {
                                    lastSingleTapTimeMs = now
                                    lastSingleTapX = event.x
                                    lastSingleTapY = event.y
                                }
                            }
                        }
                        2 -> {
                            lastSingleTapTimeMs = 0L
                            if (undoGestureEnabled) listener.onUndoGesture()
                        }
                        3 -> {
                            lastSingleTapTimeMs = 0L
                            if (undoGestureEnabled) listener.onRedoGesture()
                        }
                        else -> lastSingleTapTimeMs = 0L
                    }
                } else {
                    lastSingleTapTimeMs = 0L
                }
                isPanning = false
                multiTapMaxPointers = 0
                sawStylusInStream = false
                hadToolStrokeInStream = false
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelLongPressTimer()
                longPressTriggered = false
                stylusTriggerSwallowStroke = false
                stylusPanActive = false
                if (activeToolPointerId != MotionEvent.INVALID_POINTER_ID) {
                    listener.onToolCancel(activeToolPointerId)
                    activeToolPointerId = MotionEvent.INVALID_POINTER_ID
                    activeToolOverride = null
                }
                isPanning = false
                multiTapMaxPointers = 0
                sawStylusInStream = false
                hadToolStrokeInStream = false
                return true
            }
        }
        return false
    }

    private fun focalX(event: MotionEvent): Float {
        var sum = 0f
        for (i in 0 until event.pointerCount) sum += event.getX(i)
        return sum / event.pointerCount.coerceAtLeast(1)
    }

    private fun focalY(event: MotionEvent): Float {
        var sum = 0f
        for (i in 0 until event.pointerCount) sum += event.getY(i)
        return sum / event.pointerCount.coerceAtLeast(1)
    }
}
