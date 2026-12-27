package com.fossnotes.engine.ink

import com.fossnotes.core.model.Point2D
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.Rect2D
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.StrokeMask
import com.fossnotes.core.model.StrokeSamplePoint
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure Kotlin non-destructive pixel/stroke/selection eraser geometry engine.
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
     * Computes exact hit sub-intervals along each segment (with stroke cap clearance so rounded caps
     * never bridge across an erased cut) and returns merged updated masks, or `null` if unchanged.
     */
    fun eraseWithCapsule(
        stroke: RawStrokeData,
        p0: Point2D,
        p1: Point2D,
        radius: Float,
    ): List<StrokeMask>? {
        val pts = stroke.points
        if (pts.isEmpty()) return null
        val scaleMag = max(stroke.transform.scaleXMagnitude, stroke.transform.scaleYMagnitude).coerceAtLeast(1e-3f)
        val strokeHalfWidth = stroke.brushSize * 0.5f * scaleMag
        val effectiveRadius = radius + strokeHalfWidth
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
                val merged = listOf(StrokeMask(0f, 1f))
                if (merged == mergeMasks(stroke.masks)) null else merged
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
                val merged = listOf(StrokeMask(0f, 1f))
                if (merged == mergeMasks(stroke.masks)) null else merged
            } else {
                null
            }
        }

        // Pad erased arc intervals slightly so round end-caps of Jetpack Ink don't visually cover the erased gap.
        val capPadDist = min(strokeHalfWidth * 0.6f, radius * 0.5f)
        val newMasks = ArrayList<StrokeMask>()
        for (i in 0 until worldPts.size - 1) {
            val a = worldPts[i]
            val b = worldPts[i + 1]
            if (segmentToSegmentDistance(a, b, p0, p1) <= effectiveRadius) {
                val segLen = acc[i + 1] - acc[i]
                if (segLen <= 1e-4f) {
                    val d0 = (acc[i] - effectiveRadius).coerceIn(0f, totalLen)
                    val d1 = (acc[i] + effectiveRadius).coerceIn(0f, totalLen)
                    newMasks.add(StrokeMask.clamped(d0 / totalLen, d1 / totalLen))
                } else {
                    // Find precise sub-interval [u0, u1] on segment (a -> b) within effectiveRadius of capsule (p0 -> p1)
                    val (u0, u1) = segmentCapsuleHitRange(a, b, p0, p1, effectiveRadius)
                    val dStart = (acc[i] + u0 * segLen - capPadDist).coerceIn(0f, totalLen)
                    val dEnd = (acc[i] + u1 * segLen + capPadDist).coerceIn(0f, totalLen)
                    if (dEnd > dStart + 1e-5f) {
                        newMasks.add(StrokeMask.clamped(dStart / totalLen, dEnd / totalLen))
                    }
                }
            }
        }

        if (newMasks.isEmpty()) return null
        val prevMerged = mergeMasks(stroke.masks)
        val merged = mergeMasks(prevMerged + newMasks)
        return if (merged == prevMerged) null else merged
    }

    /**
     * Computes normalized [uStart, uEnd] in [0, 1] along segment `a -> b` that falls within `radius`
     * of capsule `p0 -> p1`. Accurate for both short dense segments and long sparse segments (like ruler lines).
     */
    private fun segmentCapsuleHitRange(
        a: Point2D,
        b: Point2D,
        p0: Point2D,
        p1: Point2D,
        radius: Float,
    ): Pair<Float, Float> {
        val segLen = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
        if (segLen <= radius * 0.8f) return 0f to 1f

        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 1e-6f) return 0f to 1f

        // Project p0, p1, and intersection point onto segment a -> b
        var minU = 1f
        var maxU = 0f

        fun includePointHit(center: Point2D) {
            val proj = ((center.x - a.x) * dx + (center.y - a.y) * dy) / lenSq
            val lineX = a.x + proj * dx
            val lineY = a.y + proj * dy
            val perpSq = (center.x - lineX) * (center.x - lineX) + (center.y - lineY) * (center.y - lineY)
            val rSq = radius * radius
            if (perpSq <= rSq) {
                val chordHalfU = sqrt((rSq - perpSq).coerceAtLeast(0f)) / segLen
                val u0 = proj - chordHalfU
                val u1 = proj + chordHalfU
                if (u1 >= 0f && u0 <= 1f) {
                    minU = min(minU, u0.coerceIn(0f, 1f))
                    maxU = max(maxU, u1.coerceIn(0f, 1f))
                }
            }
        }

        includePointHit(p0)
        includePointHit(p1)

        // Check mid-capsule samples for long fast eraser swipes crossing a long segment
        val capsuleLen = hypot((p1.x - p0.x).toDouble(), (p1.y - p0.y).toDouble()).toFloat()
        if (capsuleLen > radius * 0.45f) {
            val steps = (capsuleLen / max(radius * 0.45f, 4f)).toInt().coerceIn(2, 128)
            for (s in 1 until steps) {
                val frac = s.toFloat() / steps
                includePointHit(Point2D(p0.x + (p1.x - p0.x) * frac, p0.y + (p1.y - p0.y) * frac))
            }
        }

        return if (minU <= maxU) minU to maxU else 0f to 0f
    }

    fun hitTestWholeStroke(
        stroke: RawStrokeData,
        p0: Point2D,
        p1: Point2D,
        radius: Float,
    ): Boolean {
        if (isFullyErased(stroke.masks)) return false
        val scaleMag = max(stroke.transform.scaleXMagnitude, stroke.transform.scaleYMagnitude).coerceAtLeast(1e-3f)
        val effectiveRadius = radius + stroke.brushSize * 0.5f * scaleMag
        val capsuleBounds = Rect2D(
            left = min(p0.x, p1.x) - effectiveRadius,
            top = min(p0.y, p1.y) - effectiveRadius,
            right = max(p0.x, p1.x) + effectiveRadius,
            bottom = max(p0.y, p1.y) + effectiveRadius,
        )
        if (!stroke.computeWorldBounds().intersects(capsuleBounds)) return false

        val subStrokes = extractVisibleSubStrokes(stroke)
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

    /**
     * Selection/Area Eraser hit test: returns true if any visible sample or segment intersects [rect].
     */
    fun hitTestRect(stroke: RawStrokeData, rect: Rect2D): Boolean {
        if (isFullyErased(stroke.masks)) return false
        if (!stroke.computeWorldBounds().intersects(rect)) return false
        val subStrokes = extractVisibleSubStrokes(stroke)
        val tl = Point2D(rect.left, rect.top)
        val tr = Point2D(rect.right, rect.top)
        val br = Point2D(rect.right, rect.bottom)
        val bl = Point2D(rect.left, rect.bottom)
        for (sub in subStrokes) {
            val worldPts = sub.map { stroke.transform.mapPoint(it.x, it.y) }
            for (pt in worldPts) {
                if (rect.contains(pt.x, pt.y)) return true
            }
            for (i in 0 until worldPts.size - 1) {
                val a = worldPts[i]
                val b = worldPts[i + 1]
                if (segmentsIntersect(a, b, tl, tr) ||
                    segmentsIntersect(a, b, tr, br) ||
                    segmentsIntersect(a, b, br, bl) ||
                    segmentsIntersect(a, b, bl, tl)
                ) {
                    return true
                }
            }
        }
        return false
    }

    /**
     * Tests whether an eraser capsule hits a vector [ShapeItem] (either its perimeter or filled body).
     */
    fun hitTestShape(shape: ShapeItem, p0: Point2D, p1: Point2D, radius: Float): Boolean {
        val left = min(shape.startX, shape.endX)
        val right = max(shape.startX, shape.endX)
        val top = min(shape.startY, shape.endY)
        val bottom = max(shape.startY, shape.endY)
        val pad = radius + shape.strokeWidth * 0.5f
        val expanded = Rect2D(left - pad, top - pad, right + pad, bottom + pad)
        val capsuleBounds = Rect2D(
            min(p0.x, p1.x) - pad,
            min(p0.y, p1.y) - pad,
            max(p0.x, p1.x) + pad,
            max(p0.y, p1.y) + pad,
        )
        if (!expanded.intersects(capsuleBounds)) return false

        // Line-like shapes only test the actual line segment (not empty bounding box corners)
        val isLineLike = shape.kind.name == "LINE" ||
            shape.kind.name == "ARROW" ||
            shape.kind.name == "DOUBLE_ARROW" ||
            shape.kind.name == "CURVED_LINE"
        if (isLineLike) {
            val sPt = Point2D(shape.startX, shape.startY)
            val ePt = Point2D(shape.endX, shape.endY)
            return segmentToSegmentDistance(sPt, ePt, p0, p1) <= pad
        }

        // Filled shapes & study tape hit anywhere inside bounding rect
        val hasFill = (shape.fillColorArgb ushr 24) > 0 || shape.kind.name == "STUDY_TAPE"
        if (hasFill) {
            if (expanded.contains(p0.x, p0.y) || expanded.contains(p1.x, p1.y)) return true
        }
        // Closed unfilled shapes hit only along perimeter edges (not hollow interior)
        val tl = Point2D(left, top)
        val tr = Point2D(right, top)
        val br = Point2D(right, bottom)
        val bl = Point2D(left, bottom)
        return segmentToSegmentDistance(tl, tr, p0, p1) <= pad ||
            segmentToSegmentDistance(tr, br, p0, p1) <= pad ||
            segmentToSegmentDistance(br, bl, p0, p1) <= pad ||
            segmentToSegmentDistance(bl, tl, p0, p1) <= pad
    }

    fun isShapeInRect(shape: ShapeItem, rect: Rect2D): Boolean {
        val bounds = Rect2D(
            min(shape.startX, shape.endX),
            min(shape.startY, shape.endY),
            max(shape.startX, shape.endX),
            max(shape.startY, shape.endY),
        )
        return bounds.intersects(rect)
    }

    /**
     * Detects an intentional back-and-forth or dense looping scribble gesture ("Scribble to Erase")
     * across horizontal, vertical, and diagonal (45°/135°) axes while rejecting ordinary cursive or
     * connected handwriting (e.g. "Respirat", "Nervo", Bangla script) that marches across the line.
     */
    fun isScribbleEraseGesture(points: List<Point2D>, minReversals: Int = 3): Boolean {
        if (points.size < 5) return false
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var totalPathLen = 0f
        for (i in points.indices) {
            val p = points[i]
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
            if (i > 0) {
                totalPathLen += hypot(
                    (p.x - points[i - 1].x).toDouble(),
                    (p.y - points[i - 1].y).toDouble(),
                ).toFloat()
            }
        }
        val boxW = (maxX - minX).coerceAtLeast(1f)
        val boxH = (maxY - minY).coerceAtLeast(1f)
        val diag = hypot(boxW.toDouble(), boxH.toDouble()).toFloat()
        if (diag < 18f || totalPathLen < diag * 2.15f) return false

        // Test 4 canonical projection axes: 0° (horizontal), 90° (vertical), 45° and 135° (diagonal)
        val invSqrt2 = 0.70710677f
        val axesCos = floatArrayOf(1f, 0f, invSqrt2, -invSqrt2)
        val axesSin = floatArrayOf(0f, 1f, invSqrt2, invSqrt2)

        fun axisMatchesScribble(cosA: Float, sinA: Float): Boolean {
            var minU = Float.MAX_VALUE
            var maxU = -Float.MAX_VALUE
            var minV = Float.MAX_VALUE
            var maxV = -Float.MAX_VALUE
            val uVals = FloatArray(points.size)
            val vVals = FloatArray(points.size)
            for (i in points.indices) {
                val p = points[i]
                val u = p.x * cosA + p.y * sinA
                val v = -p.x * sinA + p.y * cosA
                uVals[i] = u
                vVals[i] = v
                if (u < minU) minU = u
                if (u > maxU) maxU = u
                if (v < minV) minV = v
                if (v > maxV) maxV = v
            }
            val uSpan = (maxU - minU).coerceAtLeast(1f)
            val vSpan = (maxV - minV).coerceAtLeast(1f)
            // Reject monotonic handwriting progressing far along the perpendicular axis
            if (uSpan < 16f || vSpan > uSpan * 1.45f) return false

            val minStep = max(uSpan * 0.25f, 10f)
            var reversals = 0
            var lastDir = 0
            var extreme = uVals[0]
            var legStart = extreme
            var legSpanSum = 0f
            var legCount = 0

            for (i in 1 until uVals.size) {
                val u = uVals[i]
                if (lastDir == 0) {
                    val delta = u - extreme
                    if (abs(delta) >= minStep) {
                        lastDir = if (delta > 0f) 1 else -1
                        extreme = u
                    }
                } else if (lastDir > 0) {
                    if (u > extreme) {
                        extreme = u
                    } else if (extreme - u >= minStep) {
                        legSpanSum += abs(extreme - legStart)
                        legCount++
                        legStart = extreme
                        reversals++
                        lastDir = -1
                        extreme = u
                    }
                } else {
                    if (u < extreme) {
                        extreme = u
                    } else if (u - extreme >= minStep) {
                        legSpanSum += abs(extreme - legStart)
                        legCount++
                        legStart = extreme
                        reversals++
                        lastDir = 1
                        extreme = u
                    }
                }
            }
            if (lastDir != 0) {
                legSpanSum += abs(extreme - legStart)
                legCount++
            }
            if (reversals < minReversals || legCount < minReversals + 1) return false

            val avgLegSpan = legSpanSum / legCount
            if (avgLegSpan < uSpan * 0.36f) return false

            // First half and second half must retrace over the same oscillating span (not march forward like handwriting)
            val mid = uVals.size / 2
            var firstMinU = Float.MAX_VALUE
            var firstMaxU = -Float.MAX_VALUE
            var secondMinU = Float.MAX_VALUE
            var secondMaxU = -Float.MAX_VALUE
            var firstMinV = Float.MAX_VALUE
            var firstMaxV = -Float.MAX_VALUE
            var secondMinV = Float.MAX_VALUE
            var secondMaxV = -Float.MAX_VALUE
            for (i in 0 until mid) {
                val u = uVals[i]
                val v = vVals[i]
                if (u < firstMinU) firstMinU = u
                if (u > firstMaxU) firstMaxU = u
                if (v < firstMinV) firstMinV = v
                if (v > firstMaxV) firstMaxV = v
            }
            for (i in mid until uVals.size) {
                val u = uVals[i]
                val v = vVals[i]
                if (u < secondMinU) secondMinU = u
                if (u > secondMaxU) secondMaxU = u
                if (v < secondMinV) secondMinV = v
                if (v > secondMaxV) secondMaxV = v
            }
            val uOverlap = (min(firstMaxU, secondMaxU) - max(firstMinU, secondMinU)).coerceAtLeast(0f)
            if (uOverlap < uSpan * 0.38f) return false

            // When the scribble is almost square (vSpan close to uSpan), ensure it isn't steadily marching one-way
            if (vSpan > uSpan * 0.80f) {
                val vOverlap = (min(firstMaxV, secondMaxV) - max(firstMinV, secondMinV)).coerceAtLeast(0f)
                if (vOverlap < vSpan * 0.18f && totalPathLen < diag * 3.0f) return false
            }
            return true
        }

        for (a in axesCos.indices) {
            if (axisMatchesScribble(axesCos[a], axesSin[a])) {
                com.fossnotes.core.model.DebugTraceLogger.log(
                    "Ink",
                    "isScribbleEraseGesture",
                    "matched=axis#$a pts=${points.size} pathRatio=${"%.2f".format(totalPathLen / diag)}",
                )
                return true
            }
        }

        // Secondary detector: dense self-intersecting scribble (e.g. tight circular cross-out over a short word)
        if (totalPathLen >= diag * 2.8f) {
            val mid = points.size / 2
            var fMinX = Float.MAX_VALUE
            var fMaxX = -Float.MAX_VALUE
            var fMinY = Float.MAX_VALUE
            var fMaxY = -Float.MAX_VALUE
            var sMinX = Float.MAX_VALUE
            var sMaxX = -Float.MAX_VALUE
            var sMinY = Float.MAX_VALUE
            var sMaxY = -Float.MAX_VALUE
            for (i in 0 until mid) {
                val p = points[i]
                if (p.x < fMinX) fMinX = p.x; if (p.x > fMaxX) fMaxX = p.x
                if (p.y < fMinY) fMinY = p.y; if (p.y > fMaxY) fMaxY = p.y
            }
            for (i in mid until points.size) {
                val p = points[i]
                if (p.x < sMinX) sMinX = p.x; if (p.x > sMaxX) sMaxX = p.x
                if (p.y < sMinY) sMinY = p.y; if (p.y > sMaxY) sMaxY = p.y
            }
            val xOverlap = (min(fMaxX, sMaxX) - max(fMinX, sMinX)).coerceAtLeast(0f)
            val yOverlap = (min(fMaxY, sMaxY) - max(fMinY, sMinY)).coerceAtLeast(0f)
            if (xOverlap >= boxW * 0.42f && yOverlap >= boxH * 0.42f) {
                val step = max(1, points.size / 40)
                val sampled = ArrayList<Point2D>(44)
                var idx = 0
                while (idx < points.size) {
                    sampled.add(points[idx])
                    idx += step
                }
                if (sampled.last() != points.last()) sampled.add(points.last())
                var crossings = 0
                for (i in 0 until sampled.size - 1) {
                    val a1 = sampled[i]
                    val a2 = sampled[i + 1]
                    for (j in i + 2 until sampled.size - 1) {
                        if (segmentsIntersect(a1, a2, sampled[j], sampled[j + 1])) {
                            crossings++
                            if (crossings >= 3) {
                                com.fossnotes.core.model.DebugTraceLogger.log(
                                    "Ink",
                                    "isScribbleEraseGesture",
                                    "matched=selfIntersect pts=${points.size} pathRatio=${"%.2f".format(totalPathLen / diag)}",
                                )
                                return true
                            }
                        }
                    }
                }
            }
        }
        return false
    }

    /**
     * Precise hit test for Scribble-to-Erase: verifies that the scribble polyline actually crosses
     * [candidate] rather than merely sharing an expanded bounding box with neighboring text.
     */
    fun scribbleHitsStroke(
        scribbleWorldPts: List<Point2D>,
        candidate: RawStrokeData,
        tolerance: Float = 14f,
    ): Boolean {
        if (scribbleWorldPts.size < 2 || isFullyErased(candidate.masks)) return false
        val scribbleBounds = Rect2D.fromPoints(scribbleWorldPts).expanded(tolerance)
        if (!candidate.computeWorldBounds().intersects(scribbleBounds)) return false

        val step = max(1, scribbleWorldPts.size / 48)
        var i = 0
        while (i < scribbleWorldPts.size - 1) {
            val nextIdx = min(i + step, scribbleWorldPts.size - 1)
            if (hitTestWholeStroke(candidate, scribbleWorldPts[i], scribbleWorldPts[nextIdx], tolerance)) {
                return true
            }
            i = nextIdx
        }
        return false
    }

    /** Tests whether a scribble-to-erase polyline crosses a vector [ShapeItem]. */
    fun scribbleHitsShape(
        scribbleWorldPts: List<Point2D>,
        shape: ShapeItem,
        tolerance: Float = 14f,
    ): Boolean {
        if (scribbleWorldPts.size < 2) return false
        val step = max(1, scribbleWorldPts.size / 36)
        var i = 0
        while (i < scribbleWorldPts.size - 1) {
            val nextIdx = min(i + step, scribbleWorldPts.size - 1)
            if (hitTestShape(shape, scribbleWorldPts[i], scribbleWorldPts[nextIdx], tolerance)) {
                return true
            }
            i = nextIdx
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
