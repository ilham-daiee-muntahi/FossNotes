package com.fossnotes.engine.canvas

import com.fossnotes.core.model.Point2D
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure Kotlin geometry for FossNotes's physical on-screen Ruler & Protractor tool.
 * Supports:
 * - Angle snapping (0° / 45° / 90° / ...)
 * - Continuous drag-to-resize handle positioned next to the rotate handle
 * - Edge-locked straightedge snapping (top or bottom edge, never jumps sides mid-stroke)
 * - Physical body collision blocking (freehand strokes hitting the ruler slide along its edge
 *   and never cross underneath the ruler body)
 */
data class RulerState(
    val visible: Boolean = false,
    val centerX: Float = 540f,
    val centerY: Float = 640f,
    val angleDeg: Float = 0f,
    val lengthPx: Float = 680f,
    val thicknessPx: Float = 140f,
) {
    fun normalizedAngleDeg(): Int {
        var norm = angleDeg % 360f
        if (norm < 0f) norm += 360f
        return norm.roundToInt() % 360
    }

    fun snappedAngle(rawAngleDeg: Float, snapToleranceDeg: Float = 3.5f): Float {
        var a = rawAngleDeg % 360f
        if (a < 0f) a += 360f
        val snapTargets = floatArrayOf(0f, 45f, 90f, 135f, 180f, 225f, 270f, 315f, 360f)
        for (target in snapTargets) {
            if (abs(a - target) <= snapToleranceDeg) {
                return target % 360f
            }
        }
        return a
    }

    /** Local X coordinate of the Length Resize button (right end of ruler). */
    fun resizeHandleLocalX(density: Float = 1f): Float {
        val halfL = lengthPx * 0.5f
        return (halfL - 24f * density).coerceAtLeast(52f * density)
    }

    /** Local X coordinate of the Rotate button (directly beside the Length Resize button). */
    fun rotateHandleLocalX(density: Float = 1f): Float {
        val resizeX = resizeHandleLocalX(density)
        return (resizeX - 42f * density).coerceAtLeast(28f * density)
    }

    /** Local X coordinate of the Thickness Resize button (left end of ruler, symmetric with length handle). */
    fun thicknessHandleLocalX(density: Float = 1f): Float {
        val halfL = lengthPx * 0.5f
        return -(halfL - 24f * density).coerceAtLeast(44f * density)
    }

    fun rotateHandleScreen(density: Float = 1f): Point2D = toScreen(rotateHandleLocalX(density), 0f)

    fun resizeHandleScreen(density: Float = 1f): Point2D = toScreen(resizeHandleLocalX(density), 0f)

    fun thicknessHandleScreen(density: Float = 1f): Point2D = toScreen(thicknessHandleLocalX(density), 0f)

    fun clampedThickness(rawThicknessPx: Float, density: Float = 1f): Float =
        rawThicknessPx.coerceIn(MIN_THICKNESS_DP * density, MAX_THICKNESS_DP * density)

    fun isPointInsideBody(sx: Float, sy: Float, marginPx: Float = 0f): Boolean {
        val local = toLocal(sx, sy)
        return abs(local.x) <= lengthPx * 0.5f + marginPx && abs(local.y) <= thicknessPx * 0.5f + marginPx
    }

    companion object {
        const val MIN_LENGTH_DP = 180f
        const val MIN_THICKNESS_DP = 44f
        const val MAX_THICKNESS_DP = 280f
    }

    /**
     * Checks if screen point `(sx, sy)` is within [snapMarginPx] of the top (`-1`) or bottom (`+1`)
     * straightedge of the ruler. Returns `(edgeSign, snappedScreenPoint)` or `null`.
     */
    fun snapToEdgeWithSide(sx: Float, sy: Float, snapMarginPx: Float = 42f): Pair<Int, Point2D>? {
        val local = toLocal(sx, sy)
        if (abs(local.x) > lengthPx * 0.52f) return null
        val halfT = thicknessPx * 0.5f
        val distTop = abs(local.y - (-halfT))
        val distBottom = abs(local.y - halfT)
        return when {
            distTop <= snapMarginPx && distTop <= distBottom -> -1 to toScreen(local.x, -halfT)
            distBottom <= snapMarginPx -> 1 to toScreen(local.x, halfT)
            else -> null
        }
    }

    fun snapToEdge(sx: Float, sy: Float, snapMarginPx: Float = 42f): Point2D? =
        snapToEdgeWithSide(sx, sy, snapMarginPx)?.second

    /**
     * Projects `(sx, sy)` strictly onto the locked straightedge (`edgeSign = -1` top or `+1` bottom).
     * Never jumps to the opposite edge and stays locked along the ruler axis even if the stylus moves
     * slightly past the ruler ends or away from the edge.
     */
    fun projectOntoLockedEdge(sx: Float, sy: Float, edgeSign: Int, edgeOffsetPx: Float = 0f): Point2D {
        val local = toLocal(sx, sy)
        val clampedX = local.x.coerceIn(-lengthPx * 0.5f, lengthPx * 0.5f)
        val halfT = thicknessPx * 0.5f + edgeOffsetPx
        val ly = if (edgeSign < 0) -halfT else halfT
        return toScreen(clampedX, ly)
    }

    /**
     * Enforces physical ruler collision for freehand strokes: if `(currScreenX, currScreenY)`
     * tries to enter or cross through the ruler body, deflects it cleanly onto the side of the
     * ruler that `(prevScreenX, prevScreenY)` approached from so the line slides smoothly along
     * the ruler edge and never draws underneath.
     */
    fun resolveBodyCollision(
        prevScreenX: Float,
        prevScreenY: Float,
        currScreenX: Float,
        currScreenY: Float,
        clearancePx: Float = 0f,
    ): Point2D {
        val halfL = lengthPx * 0.5f + clearancePx
        val halfT = thicknessPx * 0.5f + clearancePx
        val cur = toLocal(currScreenX, currScreenY)
        val prev = toLocal(prevScreenX, prevScreenY)

        val currInside = abs(cur.x) <= halfL && abs(cur.y) <= halfT
        val crossedAcrossBody = !currInside &&
            ((prev.y < -halfT && cur.y > halfT) || (prev.y > halfT && cur.y < -halfT)) &&
            (minOf(prev.x, cur.x) <= halfL && maxOf(prev.x, cur.x) >= -halfL)

        if (!currInside && !crossedAcrossBody) {
            return Point2D(currScreenX, currScreenY)
        }

        // Determine which boundary to slide along based on approach side of previous point
        val clampedX = cur.x.coerceIn(-halfL, halfL)
        return when {
            prev.y <= -halfT + 1f -> toScreen(clampedX, -halfT)
            prev.y >= halfT - 1f -> toScreen(clampedX, halfT)
            prev.x < -halfL -> toScreen(-halfL, cur.y.coerceIn(-halfT, halfT))
            prev.x > halfL -> toScreen(halfL, cur.y.coerceIn(-halfT, halfT))
            // Fallback: push to nearest long edge
            cur.y <= 0f -> toScreen(clampedX, -halfT)
            else -> toScreen(clampedX, halfT)
        }
    }

    fun toLocal(sx: Float, sy: Float): Point2D {
        val dx = sx - centerX
        val dy = sy - centerY
        val rad = Math.toRadians(-angleDeg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return Point2D(dx * c - dy * s, dx * s + dy * c)
    }

    fun toScreen(lx: Float, ly: Float): Point2D {
        val rad = Math.toRadians(angleDeg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        return Point2D(
            centerX + lx * c - ly * s,
            centerY + lx * s + ly * c,
        )
    }
}
