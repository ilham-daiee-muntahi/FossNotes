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
     * from a hand-drawn polyline. Strictly verifies geometric fit (size, perimeter fidelity,
     * edge deviation, interior angles, and angular sweep) so ordinary handwriting letters
     * are never falsely snapped into triangles, rectangles, or lines.
     */
    fun recognize(points: List<Point2D>): RecognizedShape? {
        if (points.size < 8) return null
        val bounds = Rect2D.fromPoints(points)
        val w = bounds.width
        val h = bounds.height
        val diag = hypot(w.toDouble(), h.toDouble()).toFloat()
        if (diag < 72f) return null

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
        if (pathLen < 68f) return null

        // 1. Straight line check (open deliberate stroke with very low chord deviation)
        if (endDist >= 80f && endDist > diag * 0.88f && pathLen <= endDist * 1.10f) {
            var maxDev = 0f
            var sumDev = 0f
            for (pt in points) {
                val d = StrokeMaskEngine.pointToSegmentDistance(pt, start, end)
                sumDev += d
                if (d > maxDev) maxDev = d
            }
            val meanDev = sumDev / points.size
            if (maxDev <= max(8f, endDist * 0.048f) && meanDev <= max(3.5f, endDist * 0.022f)) {
                com.fossnotes.core.model.DebugTraceLogger.log(
                    "Ink",
                    "ShapeRecognizer.recognize",
                    "matched=LINE len=${endDist.toInt()} maxDev=${"%.1f".format(maxDev)}",
                )
                return RecognizedShape(ShapeKind.LINE, start.x, start.y, end.x, end.y)
            }
        }

        // Closed shape candidates require clear closure, non-letter dimensions, and reasonable aspect ratio
        val isClosed = endDist <= min(42f, diag * 0.22f)
        if (!isClosed || w < 46f || h < 46f || diag < 76f) return null
        val aspect = max(w, h) / min(w, h).coerceAtLeast(1f)
        if (aspect > 4.5f) return null

        // 2. Circle / Ellipse check: low radial error + single monotonic ~360-degree sweep + perimeter match
        val cx = bounds.centerX
        val cy = bounds.centerY
        val rx = (w * 0.5f).coerceAtLeast(1f)
        val ry = (h * 0.5f).coerceAtLeast(1f)
        var radialErrSum = 0f
        var maxRadialErr = 0f
        var signedAngleSweep = 0.0
        var posSweep = 0.0
        var negSweep = 0.0
        var prevAngle = kotlin.math.atan2(((points[0].y - cy) / ry).toDouble(), ((points[0].x - cx) / rx).toDouble())
        for (i in points.indices) {
            val pt = points[i]
            val nx = (pt.x - cx) / rx
            val ny = (pt.y - cy) / ry
            val err = abs(hypot(nx.toDouble(), ny.toDouble()).toFloat() - 1f)
            radialErrSum += err
            if (err > maxRadialErr) maxRadialErr = err
            if (i > 0) {
                val curAngle = kotlin.math.atan2(ny.toDouble(), nx.toDouble())
                var delta = curAngle - prevAngle
                while (delta > Math.PI) delta -= 2.0 * Math.PI
                while (delta < -Math.PI) delta += 2.0 * Math.PI
                signedAngleSweep += delta
                if (delta >= 0.0) posSweep += delta else negSweep -= delta
                prevAngle = curAngle
            }
        }
        val meanRadialErr = radialErrSum / points.size
        val absSweepDeg = Math.toDegrees(abs(signedAngleSweep))
        val totalAbsSweep = (posSweep + negSweep).coerceAtLeast(1e-6)
        val dominantRatio = max(posSweep, negSweep) / totalAbsSweep
        // Ramanujan ellipse perimeter approximation
        val hTerm = ((rx - ry) * (rx - ry)) / ((rx + ry) * (rx + ry)).coerceAtLeast(1f)
        val expectedEllipsePerim = (Math.PI * (rx + ry) * (1.0 + (3.0 * hTerm) / (10.0 + kotlin.math.sqrt(4.0 - 3.0 * hTerm)))).toFloat()
        val ellipseLenRatio = pathLen / expectedEllipsePerim.coerceAtLeast(1f)

        if (meanRadialErr < 0.095f &&
            maxRadialErr < 0.24f &&
            absSweepDeg in 295.0..440.0 &&
            dominantRatio >= 0.85 &&
            ellipseLenRatio in 0.84f..1.22f
        ) {
            com.fossnotes.core.model.DebugTraceLogger.log(
                "Ink",
                "ShapeRecognizer.recognize",
                "matched=ELLIPSE w=${w.toInt()} h=${h.toInt()} radErr=${"%.3f".format(meanRadialErr)}",
            )
            return RecognizedShape(ShapeKind.ELLIPSE, bounds.left, bounds.top, bounds.right, bounds.bottom)
        }

        // 3. Polygon corner extraction via Ramer-Douglas-Peucker simplification + vertex cleanup
        val simplified = rdpSimplify(points, epsilon = max(7f, diag * 0.048f))
        val vertices = cleanClosedPolygonVertices(simplified, diag)
        if (vertices.size !in 3..4) return null

        // Verify polygon perimeter fidelity (rejects double-traced strokes and cursive tails)
        var polyPerim = 0f
        var minEdgeLen = Float.MAX_VALUE
        for (i in vertices.indices) {
            val a = vertices[i]
            val b = vertices[(i + 1) % vertices.size]
            val len = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
            polyPerim += len
            if (len < minEdgeLen) minEdgeLen = len
        }
        if (polyPerim < 1f) return null
        val perimRatio = pathLen / polyPerim
        if (perimRatio !in 0.88f..1.18f) return null

        // Verify all raw points hug the straight polygon edges tightly (rejects curved letters like 'a','d','o','ব')
        var edgeErrSum = 0f
        var maxEdgeErr = 0f
        for (pt in points) {
            var bestD = Float.MAX_VALUE
            for (i in vertices.indices) {
                val a = vertices[i]
                val b = vertices[(i + 1) % vertices.size]
                val d = StrokeMaskEngine.pointToSegmentDistance(pt, a, b)
                if (d < bestD) bestD = d
            }
            edgeErrSum += bestD
            if (bestD > maxEdgeErr) maxEdgeErr = bestD
        }
        val meanEdgeErr = edgeErrSum / points.size
        if (meanEdgeErr > diag * 0.036f || maxEdgeErr > diag * 0.095f) return null

        val polyArea = abs(polygonSignedArea(vertices))
        val boxArea = (w * h).coerceAtLeast(1f)

        if (vertices.size == 3) {
            if (minEdgeLen < diag * 0.28f) return null
            if (polyArea < boxArea * 0.24f) return null
            // Reject smooth ovals that barely missed ellipse check
            if (meanRadialErr < 0.08f) return null
            for (i in 0 until 3) {
                val angleDeg = interiorAngleDeg(
                    vertices[(i + 2) % 3],
                    vertices[i],
                    vertices[(i + 1) % 3],
                )
                if (angleDeg !in 28f..135f) return null
            }
            com.fossnotes.core.model.DebugTraceLogger.log(
                "Ink",
                "ShapeRecognizer.recognize",
                "matched=TRIANGLE w=${w.toInt()} h=${h.toInt()} edgeErr=${"%.1f".format(meanEdgeErr)}",
            )
            return RecognizedShape(ShapeKind.TRIANGLE, bounds.left, bounds.top, bounds.right, bounds.bottom)
        }

        if (vertices.size == 4) {
            if (minEdgeLen < min(w, h) * 0.55f) return null
            if (polyArea < boxArea * 0.62f) return null
            for (i in 0 until 4) {
                val angleDeg = interiorAngleDeg(
                    vertices[(i + 3) % 4],
                    vertices[i],
                    vertices[(i + 1) % 4],
                )
                if (angleDeg !in 68f..112f) return null
            }
            // Verify samples stay close to the axis-aligned bounding box AND cover all 4 sides
            val sideTol = max(8f, diag * 0.065f)
            var rectErrSum = 0f
            var leftHits = 0
            var rightHits = 0
            var topHits = 0
            var bottomHits = 0
            for (pt in points) {
                val dLeft = abs(pt.x - bounds.left)
                val dRight = abs(pt.x - bounds.right)
                val dTop = abs(pt.y - bounds.top)
                val dBottom = abs(pt.y - bounds.bottom)
                val dMin = min(min(dLeft, dRight), min(dTop, dBottom))
                rectErrSum += dMin
                if (dLeft <= sideTol) leftHits++
                if (dRight <= sideTol) rightHits++
                if (dTop <= sideTol) topHits++
                if (dBottom <= sideTol) bottomHits++
            }
            val minSideHits = max(2, points.size / 14)
            if (rectErrSum / points.size <= max(7f, diag * 0.045f) &&
                leftHits >= minSideHits &&
                rightHits >= minSideHits &&
                topHits >= minSideHits &&
                bottomHits >= minSideHits
            ) {
                com.fossnotes.core.model.DebugTraceLogger.log(
                    "Ink",
                    "ShapeRecognizer.recognize",
                    "matched=RECTANGLE w=${w.toInt()} h=${h.toInt()} rectErr=${"%.1f".format(rectErrSum / points.size)}",
                )
                return RecognizedShape(ShapeKind.RECTANGLE, bounds.left, bounds.top, bounds.right, bounds.bottom)
            }
        }

        return null
    }

    private fun cleanClosedPolygonVertices(simplified: List<Point2D>, diag: Float): List<Point2D> {
        if (simplified.size < 3) return simplified
        val mergeTol = diag * 0.14f
        val list = ArrayList<Point2D>(simplified.size)
        for (pt in simplified) {
            val prev = list.lastOrNull()
            if (prev == null || hypot((pt.x - prev.x).toDouble(), (pt.y - prev.y).toDouble()) >= mergeTol) {
                list.add(pt)
            }
        }
        // Remove closing duplicate vertex near first vertex
        while (list.size > 2 &&
            hypot((list.last().x - list.first().x).toDouble(), (list.last().y - list.first().y).toDouble()) < diag * 0.18f
        ) {
            list.removeAt(list.lastIndex)
        }
        return list
    }

    private fun polygonSignedArea(vertices: List<Point2D>): Float {
        if (vertices.size < 3) return 0f
        var sum = 0f
        for (i in vertices.indices) {
            val a = vertices[i]
            val b = vertices[(i + 1) % vertices.size]
            sum += a.x * b.y - b.x * a.y
        }
        return sum * 0.5f
    }

    private fun interiorAngleDeg(prev: Point2D, corner: Point2D, next: Point2D): Float {
        val ax = prev.x - corner.x
        val ay = prev.y - corner.y
        val bx = next.x - corner.x
        val by = next.y - corner.y
        val lenA = hypot(ax.toDouble(), ay.toDouble())
        val lenB = hypot(bx.toDouble(), by.toDouble())
        if (lenA < 1e-4 || lenB < 1e-4) return 0f
        val cosTheta = ((ax * bx + ay * by) / (lenA * lenB)).coerceIn(-1.0, 1.0)
        return Math.toDegrees(kotlin.math.acos(cosTheta)).toFloat()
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
