package com.fossnotes.engine.ink

import com.fossnotes.core.model.Point2D
import com.fossnotes.core.model.Rect2D
import com.fossnotes.core.model.ShapeKind
import com.fossnotes.core.model.StrokeSamplePoint
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin stroke post-processing & Auto Shape Recognition engine:
 *  - Weighted moving-average stroke stabilization (`Stability` slider)
 *  - Straight-line snapping (`Draw Straight Lines` for Highlighter)
 *  - Hand-drawn geometric shape recognition (Line, Circle/Ellipse, Rectangle, Triangle)
 */
object ShapeRecognizer {

    data class RecognizedShape(
        val kind: ShapeKind,
        val startX: Float,
        val startY: Float,
        val endX: Float,
        val endY: Float,
    )

    /**
     * Smooths raw stroke coordinates based on [stability] in `[0f, 1f]` while keeping endpoints anchored.
     */
    fun smoothPoints(points: List<StrokeSamplePoint>, stability: Float): List<StrokeSamplePoint> {
        if (points.size < 4 || stability <= 0.05f) return points
        val passes = (stability * 3f).toInt().coerceIn(1, 3)
        val alpha = (stability * 0.45f).coerceIn(0.05f, 0.45f)
        var current = points
        repeat(passes) {
            val next = ArrayList<StrokeSamplePoint>(current.size)
            next.add(current.first())
            for (i in 1 until current.size - 1) {
                val prev = current[i - 1]
                val cur = current[i]
                val nxt = current[i + 1]
                val avgX = (prev.x + nxt.x) * 0.5f
                val avgY = (prev.y + nxt.y) * 0.5f
                next.add(
                    cur.copy(
                        x = cur.x * (1f - alpha) + avgX * alpha,
                        y = cur.y * (1f - alpha) + avgY * alpha,
                    ),
                )
            }
            next.add(current.last())
            current = next
        }
        return current
    }

    /**
     * Snaps a stroke polyline into a clean straight line between its start and end points
     * (with slight horizontal/vertical axis lock if within 6 degrees).
     */
    fun snapToStraightLine(points: List<StrokeSamplePoint>): List<StrokeSamplePoint> {
        if (points.size < 2) return points
        val first = points.first()
        val last = points.last()
        var endX = last.x
        var endY = last.y
        val dx = endX - first.x
        val dy = endY - first.y
        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (len < 4f) return points
        // Snap near-horizontal or near-vertical lines cleanly
        if (abs(dy) < len * 0.10f) endY = first.y
        else if (abs(dx) < len * 0.10f) endX = first.x

        val steps = (len / 14f).toInt().coerceIn(4, 64)
        val totalTime = (last.elapsedTimeMs - first.elapsedTimeMs).coerceAtLeast(steps.toLong())
        val out = ArrayList<StrokeSamplePoint>(steps + 1)
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            out.add(
                StrokeSamplePoint(
                    x = first.x + (endX - first.x) * t,
                    y = first.y + (endY - first.y) * t,
                    elapsedTimeMs = first.elapsedTimeMs + (totalTime * t).toLong(),
                    pressure = first.pressure,
                    tiltRadians = first.tiltRadians,
                    orientationRadians = first.orientationRadians,
                ),
            )
        }
        return out
    }

    /**
     * Attempts to recognize a clean geometric primitive (LINE, ELLIPSE, RECTANGLE, TRIANGLE)
     * from a hand-drawn polyline. Returns `null` for ordinary handwriting/curves.
     */
    fun recognize(points: List<Point2D>): RecognizedShape? {
        if (points.size < 6) return null
        val bounds = Rect2D.fromPoints(points)
        val w = bounds.width
        val h = bounds.height
        val diag = hypot(w.toDouble(), h.toDouble()).toFloat()
        if (diag < 28f) return null

        val start = points.first()
        val end = points.last()
        val endDist = hypot((end.x - start.x).toDouble(), (end.y - start.y).toDouble()).toFloat()

        // Compute total path length
        var pathLen = 0f
        for (i in 1 until points.size) {
            pathLen += hypot(
                (points[i].x - points[i - 1].x).toDouble(),
                (points[i].y - points[i - 1].y).toDouble(),
            ).toFloat()
        }
        if (pathLen < 24f) return null

        // 1. Straight line check (open stroke with very low deviation from chord)
        if (endDist > diag * 0.85f && pathLen <= endDist * 1.12f) {
            var maxDev = 0f
            for (pt in points) {
                val d = StrokeMaskEngine.pointToSegmentDistance(pt, start, end)
                if (d > maxDev) maxDev = d
            }
            if (maxDev <= max(10f, endDist * 0.06f)) {
                return RecognizedShape(ShapeKind.LINE, start.x, start.y, end.x, end.y)
            }
        }

        // Closed shape candidates require endpoints close together & non-degenerate aspect
        val isClosed = endDist <= max(28f, diag * 0.24f)
        if (!isClosed || w < 20f || h < 20f) return null

        // 2. Circle / Ellipse check: normalized radial distance from center should stay near 1.0
        val cx = bounds.centerX
        val cy = bounds.centerY
        val rx = (w * 0.5f).coerceAtLeast(1f)
        val ry = (h * 0.5f).coerceAtLeast(1f)
        var radialErrSum = 0f
        var maxRadialErr = 0f
        for (pt in points) {
            val nx = (pt.x - cx) / rx
            val ny = (pt.y - cy) / ry
            val err = abs(hypot(nx.toDouble(), ny.toDouble()).toFloat() - 1f)
            radialErrSum += err
            if (err > maxRadialErr) maxRadialErr = err
        }
        val meanRadialErr = radialErrSum / points.size
        if (meanRadialErr < 0.11f && maxRadialErr < 0.28f) {
            return RecognizedShape(ShapeKind.ELLIPSE, bounds.left, bounds.top, bounds.right, bounds.bottom)
        }

        // 3. Polygon corner count via Ramer-Douglas-Peucker simplification
        val simplified = rdpSimplify(points, epsilon = max(8f, diag * 0.055f))
        // Remove closing duplicate vertex if present
        val vertices = if (simplified.size > 2 &&
            hypot((simplified.last().x - simplified.first().x).toDouble(), (simplified.last().y - simplified.first().y).toDouble()) < diag * 0.2f
        ) {
            simplified.dropLast(1)
        } else {
            simplified
        }

        if (vertices.size == 3) {
            return RecognizedShape(ShapeKind.TRIANGLE, bounds.left, bounds.top, bounds.right, bounds.bottom)
        }

        if (vertices.size == 4) {
            // Verify samples stay close to the bounding box perimeter -> Rectangle
            var rectErrSum = 0f
            for (pt in points) {
                val dLeft = abs(pt.x - bounds.left)
                val dRight = abs(pt.x - bounds.right)
                val dTop = abs(pt.y - bounds.top)
                val dBottom = abs(pt.y - bounds.bottom)
                rectErrSum += min(min(dLeft, dRight), min(dTop, dBottom))
            }
            if (rectErrSum / points.size <= max(10f, diag * 0.075f)) {
                return RecognizedShape(ShapeKind.RECTANGLE, bounds.left, bounds.top, bounds.right, bounds.bottom)
            }
        }

        return null
    }

    private fun rdpSimplify(pts: List<Point2D>, epsilon: Float): List<Point2D> {
        if (pts.size <= 2) return pts
        var maxDist = 0f
        var index = 0
        val start = pts.first()
        val end = pts.last()
        for (i in 1 until pts.size - 1) {
            val d = StrokeMaskEngine.pointToSegmentDistance(pts[i], start, end)
            if (d > maxDist) {
                maxDist = d
                index = i
            }
        }
        return if (maxDist > epsilon) {
            val left = rdpSimplify(pts.subList(0, index + 1), epsilon)
            val right = rdpSimplify(pts.subList(index, pts.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }
}
