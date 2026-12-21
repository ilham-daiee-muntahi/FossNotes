package com.fossnotes.engine.ink

import com.fossnotes.core.model.Point2D
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.Rect2D
import com.fossnotes.core.model.StrokeMask
import com.fossnotes.core.model.StrokeSamplePoint
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin non-destructive pixel/stroke eraser geometry engine.
 * Appends normalized arc-length [StrokeMask] intervals instead of deleting raw samples.
 */
object StrokeMaskEngine {

    private const val MIN_VISIBLE_SPAN = 0.0005f

    fun computeAccumulatedLengths(points: List<StrokeSamplePoint>): FloatArray {
        if (points.isEmpty()) return FloatArray(0)
        val acc = FloatArray(points.size)
        var total = 0f
        for (i in 1 until points.size) {
            total += hypot(
                (points[i].x - points[i - 1].x).toDouble(),
                (points[i].y - points[i - 1].y).toDouble(),
            ).toFloat()
            acc[i] = total
        }
        return acc
    }

    fun mergeMasks(masks: List<StrokeMask>): List<StrokeMask> {
        if (masks.size <= 1) return masks
        val sorted = masks.sortedBy { it.startNorm }
        val merged = ArrayList<StrokeMask>(sorted.size)
        var current = sorted[0]
        for (i in 1 until sorted.size) {
            val next = sorted[i]
            if (next.startNorm <= current.endNorm + 1e-4f) {
                current = StrokeMask.clamped(current.startNorm, max(current.endNorm, next.endNorm))
            } else {
                merged.add(current)
                current = next
            }
        }
        merged.add(current)
        return merged
    }

    fun computeVisibleIntervals(masks: List<StrokeMask>): List<Pair<Float, Float>> {
        if (masks.isEmpty()) return listOf(0f to 1f)
        val merged = mergeMasks(masks)
        val visible = ArrayList<Pair<Float, Float>>(merged.size + 1)
        var cursor = 0f
        for (mask in merged) {
            if (mask.startNorm - cursor > MIN_VISIBLE_SPAN) {
                visible.add(cursor to mask.startNorm)
            }
            cursor = max(cursor, mask.endNorm)
        }
        if (1f - cursor > MIN_VISIBLE_SPAN) {
            visible.add(cursor to 1f)
        }
        return visible
    }

    fun isFullyErased(masks: List<StrokeMask>): Boolean = computeVisibleIntervals(masks).isEmpty()

    /**
     * Tests eraser capsule `(p0, p1, radius)` against a stroke in world space.
     * Returns merged updated masks if hit, or `null` if unchanged.
     */
    fun eraseWithCapsule(
        stroke: RawStrokeData,
        p0: Point2D,
        p1: Point2D,
        radius: Float,
    ): List<StrokeMask>? {
        val pts = stroke.points
        if (pts.isEmpty()) return null
        val scaleMag = max(stroke.transform.scaleXMagnitude, stroke.transform.scaleYMagnitude)
        val effectiveRadius = radius + stroke.brushSize * 0.5f * scaleMag
        val capsuleBounds = Rect2D(
            left = min(p0.x, p1.x) - effectiveRadius,
            top = min(p0.y, p1.y) - effectiveRadius,
            right = max(p0.x, p1.x) + effectiveRadius,
            bottom = max(p0.y, p1.y) + effectiveRadius,
        )
        if (!stroke.computeWorldBounds().intersects(capsuleBounds)) return null

        val worldPts = pts.map { stroke.transform.mapPoint(it.x, it.y) }
        if (worldPts.size == 1) {
            return if (pointToSegmentDistance(worldPts[0], p0, p1) <= effectiveRadius) {
                listOf(StrokeMask(0f, 1f))
            } else {
                null
            }
        }

        val acc = FloatArray(worldPts.size)
        var totalLen = 0f
        for (i in 1 until worldPts.size) {
            totalLen += hypot(
                (worldPts[i].x - worldPts[i - 1].x).toDouble(),
                (worldPts[i].y - worldPts[i - 1].y).toDouble(),
            ).toFloat()
            acc[i] = totalLen
        }
        if (totalLen <= 1e-4f) {
            return if (pointToSegmentDistance(worldPts[0], p0, p1) <= effectiveRadius) {
                listOf(StrokeMask(0f, 1f))
            } else {
                null
            }
        }

        val newMasks = ArrayList<StrokeMask>()
        for (i in 0 until worldPts.size - 1) {
            val a = worldPts[i]
            val b = worldPts[i + 1]
            if (segmentToSegmentDistance(a, b, p0, p1) <= effectiveRadius) {
                val segLen = acc[i + 1] - acc[i]
                if (segLen <= 1e-5f) {
                    val t = (acc[i] / totalLen).coerceIn(0f, 1f)
                    newMasks.add(StrokeMask.clamped(t, t))
                } else {
                    val tStart = (acc[i] / totalLen).coerceIn(0f, 1f)
                    val tEnd = (acc[i + 1] / totalLen).coerceIn(0f, 1f)
                    newMasks.add(StrokeMask.clamped(tStart, tEnd))
                }
            }
        }

        if (newMasks.isEmpty()) return null
        val merged = mergeMasks(stroke.masks + newMasks)
        return if (merged == mergeMasks(stroke.masks)) null else merged
    }

    fun hitTestWholeStroke(
        stroke: RawStrokeData,
        p0: Point2D,
        p1: Point2D,
        radius: Float,
    ): Boolean {
        if (isFullyErased(stroke.masks)) return false
        val subStrokes = extractVisibleSubStrokes(stroke)
        val scaleMag = max(stroke.transform.scaleXMagnitude, stroke.transform.scaleYMagnitude)
        val effectiveRadius = radius + stroke.brushSize * 0.5f * scaleMag
        for (sub in subStrokes) {
            if (sub.isEmpty()) continue
            val worldPts = sub.map { stroke.transform.mapPoint(it.x, it.y) }
            if (worldPts.size == 1) {
                if (pointToSegmentDistance(worldPts[0], p0, p1) <= effectiveRadius) return true
            } else {
                for (i in 0 until worldPts.size - 1) {
                    if (segmentToSegmentDistance(worldPts[i], worldPts[i + 1], p0, p1) <= effectiveRadius) {
                        return true
                    }
                }
            }
        }
        return false
    }

    fun extractVisibleSubStrokes(stroke: RawStrokeData): List<List<StrokeSamplePoint>> {
        val pts = stroke.points
        if (pts.isEmpty()) return emptyList()
        if (stroke.masks.isEmpty()) return listOf(pts)
        val intervals = computeVisibleIntervals(stroke.masks)
        if (intervals.isEmpty()) return emptyList()
        val acc = computeAccumulatedLengths(pts)
        val totalLen = acc.last()
        if (totalLen <= 1e-4f) {
            return if (intervals.any { it.first <= 0.5f && it.second >= 0.5f }) listOf(pts) else emptyList()
        }

        val result = ArrayList<List<StrokeSamplePoint>>(intervals.size)
        for ((normStart, normEnd) in intervals) {
            val dStart = normStart * totalLen
            val dEnd = normEnd * totalLen
            val slice = ArrayList<StrokeSamplePoint>()
            slice.add(interpolateAtDistance(pts, acc, dStart))
            for (i in pts.indices) {
                if (acc[i] > dStart + 1e-4f && acc[i] < dEnd - 1e-4f) {
                    slice.add(pts[i])
                }
            }
            slice.add(interpolateAtDistance(pts, acc, dEnd))
            if (slice.size >= 2) {
                result.add(slice)
            }
        }
        return result
    }

    private fun interpolateAtDistance(
        pts: List<StrokeSamplePoint>,
        acc: FloatArray,
        distance: Float,
    ): StrokeSamplePoint {
        val d = distance.coerceIn(0f, acc.last())
        for (i in 1 until pts.size) {
            if (acc[i] >= d) {
                val segLen = acc[i] - acc[i - 1]
                val frac = if (segLen <= 1e-5f) 0f else ((d - acc[i - 1]) / segLen).coerceIn(0f, 1f)
                val a = pts[i - 1]
                val b = pts[i]
                return StrokeSamplePoint(
                    x = a.x + (b.x - a.x) * frac,
                    y = a.y + (b.y - a.y) * frac,
                    elapsedTimeMs = a.elapsedTimeMs + ((b.elapsedTimeMs - a.elapsedTimeMs) * frac).toLong(),
                    pressure = interpolateAttr(a.pressure, b.pressure, frac),
                    tiltRadians = interpolateAttr(a.tiltRadians, b.tiltRadians, frac),
                    orientationRadians = interpolateAttr(a.orientationRadians, b.orientationRadians, frac),
                )
            }
        }
        return pts.last()
    }

    private fun interpolateAttr(a: Float, b: Float, frac: Float): Float =
        if (a < 0f || b < 0f) -1f else a + (b - a) * frac

    fun pointToSegmentDistance(p: Point2D, a: Point2D, b: Point2D): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 1e-6f) {
            return hypot((p.x - a.x).toDouble(), (p.y - a.y).toDouble()).toFloat()
        }
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = a.x + t * dx
        val projY = a.y + t * dy
        return hypot((p.x - projX).toDouble(), (p.y - projY).toDouble()).toFloat()
    }

    fun segmentToSegmentDistance(a1: Point2D, a2: Point2D, b1: Point2D, b2: Point2D): Float {
        if (segmentsIntersect(a1, a2, b1, b2)) return 0f
        return min(
            min(pointToSegmentDistance(a1, b1, b2), pointToSegmentDistance(a2, b1, b2)),
            min(pointToSegmentDistance(b1, a1, a2), pointToSegmentDistance(b2, a1, a2)),
        )
    }

    private fun segmentsIntersect(p1: Point2D, p2: Point2D, p3: Point2D, p4: Point2D): Boolean {
        val d1 = cross(p3, p4, p1)
        val d2 = cross(p3, p4, p2)
        val d3 = cross(p1, p2, p3)
        val d4 = cross(p1, p2, p4)
        return ((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
            ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
    }

    private fun cross(a: Point2D, b: Point2D, c: Point2D): Float =
        (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
}
