package com.fossnotes.engine.ink

import com.fossnotes.core.model.ImageItem
import com.fossnotes.core.model.Point2D
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.Rect2D
import com.fossnotes.core.model.ShapeItem
import com.fossnotes.core.model.TextBoxItem
import kotlin.math.max
import kotlin.math.min

/** Pure Kotlin ray-casting and rectangular marquee lasso hit-tester with AABB pre-filtering. */
object LassoHitTester {

    fun pointInPolygon(point: Point2D, polygon: List<Point2D>): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.size - 1
        for (i in polygon.indices) {
            val pi = polygon[i]
            val pj = polygon[j]
            val crossesY = (pi.y > point.y) != (pj.y > point.y)
            if (crossesY) {
                val intersectX = (pj.x - pi.x) * (point.y - pi.y) / (pj.y - pi.y + 1e-9f) + pi.x
                if (point.x < intersectX) {
                    inside = !inside
                }
            }
            j = i
        }
        return inside
    }

    fun simplifyLassoPolygon(polygon: List<Point2D>): List<Point2D> {
        if (polygon.size <= 32) return polygon
        val bounds = Rect2D.fromPoints(polygon)
        val diag = kotlin.math.hypot(bounds.width.toDouble(), bounds.height.toDouble()).toFloat()
        val minDist = max(4f, diag * 0.012f)
        val minDistSq = minDist * minDist
        val out = ArrayList<Point2D>(min(polygon.size, 96))
        var last = polygon[0]
        out.add(last)
        for (i in 1 until polygon.size) {
            val pt = polygon[i]
            val dx = pt.x - last.x
            val dy = pt.y - last.y
            if (dx * dx + dy * dy >= minDistSq) {
                out.add(pt)
                last = pt
            }
        }
        if (out.size < 3) return polygon
        return out
    }

    fun findSelectedStrokeIds(
        strokes: List<RawStrokeData>,
        lassoPolygon: List<Point2D>,
    ): Set<String> {
        if (lassoPolygon.size < 3 || strokes.isEmpty()) return emptySet()
        val poly = simplifyLassoPolygon(lassoPolygon)
        val polyBounds = Rect2D.fromPoints(poly)
        val nEdges = poly.size
        val eMinX = FloatArray(nEdges)
        val eMaxX = FloatArray(nEdges)
        val eMinY = FloatArray(nEdges)
        val eMaxY = FloatArray(nEdges)
        var prevIdx = nEdges - 1
        for (i in 0 until nEdges) {
            val a = poly[prevIdx]
            val b = poly[i]
            eMinX[i] = min(a.x, b.x)
            eMaxX[i] = max(a.x, b.x)
            eMinY[i] = min(a.y, b.y)
            eMaxY[i] = max(a.y, b.y)
            prevIdx = i
        }

        val selected = LinkedHashSet<String>()
        for (stroke in strokes) {
            if (StrokeMaskEngine.isFullyErased(stroke.masks)) continue
            if (!stroke.computeWorldBounds().intersects(polyBounds)) continue
            val visibleSubs = StrokeMaskEngine.extractVisibleSubStrokes(stroke)
            var totalSamples = 0
            var insideSamples = 0
            var matched = false
            outer@ for (sub in visibleSubs) {
                val stride = if (sub.size > 64) 2 else 1
                var prevWorld: Point2D? = null
                var i = 0
                while (i < sub.size) {
                    val pt = sub[i]
                    val world = stroke.transform.mapPoint(pt.x, pt.y)
                    totalSamples++
                    if (polyBounds.contains(world.x, world.y) && pointInPolygon(world, poly)) {
                        insideSamples++
                        if (insideSamples >= 2) {
                            matched = true
                            break@outer
                        }
                    }
                    if (prevWorld != null &&
                        segmentIntersectsPolygonFast(prevWorld, world, poly, eMinX, eMaxX, eMinY, eMaxY)
                    ) {
                        matched = true
                        break@outer
                    }
                    prevWorld = world
                    i = if (i + stride >= sub.size && i < sub.lastIndex) sub.lastIndex else i + stride
                }
            }
            if (!matched && totalSamples in 1..3 && insideSamples > 0) {
                matched = true
            }
            if (matched) {
                selected.add(stroke.id)
            }
        }
        com.fossnotes.core.model.DebugTraceLogger.log(
            "Lasso",
            "findSelectedStrokeIds",
            "polyPts=${lassoPolygon.size}->${poly.size} strokes=${strokes.size} matched=${selected.size}",
        )
        return selected
    }

    /** Selects the topmost visible stroke under a single tap in Lasso mode. */
    fun findTopmostStrokeAtPoint(
        strokes: List<RawStrokeData>,
        point: Point2D,
        hitRadius: Float,
    ): String? {
        for (i in strokes.lastIndex downTo 0) {
            val s = strokes[i]
            if (StrokeMaskEngine.hitTestWholeStroke(s, point, point, hitRadius)) {
                return s.id
            }
        }
        return null
    }

    fun findSelectedStrokeIdsInRect(
        strokes: List<RawStrokeData>,
        rect: Rect2D,
    ): Set<String> {
        val norm = rect.normalized()
        if (norm.width < 2f || norm.height < 2f || strokes.isEmpty()) return emptySet()
        val selected = LinkedHashSet<String>()
        for (stroke in strokes) {
            if (StrokeMaskEngine.hitTestRect(stroke, norm)) {
                selected.add(stroke.id)
            }
        }
        return selected
    }

    private fun segmentIntersectsPolygonFast(
        a: Point2D,
        b: Point2D,
        polygon: List<Point2D>,
        eMinX: FloatArray,
        eMaxX: FloatArray,
        eMinY: FloatArray,
        eMaxY: FloatArray,
    ): Boolean {
        val segMinX = min(a.x, b.x)
        val segMaxX = max(a.x, b.x)
        val segMinY = min(a.y, b.y)
        val segMaxY = max(a.y, b.y)
        var j = polygon.size - 1
        for (i in polygon.indices) {
            if (segMaxX >= eMinX[i] && segMinX <= eMaxX[i] && segMaxY >= eMinY[i] && segMinY <= eMaxY[i]) {
                if (segmentsIntersectFast(a, b, polygon[j], polygon[i])) {
                    return true
                }
            }
            j = i
        }
        return false
    }

    private fun segmentsIntersectFast(p1: Point2D, p2: Point2D, p3: Point2D, p4: Point2D): Boolean {
        val d1 = cross(p3, p4, p1)
        val d2 = cross(p3, p4, p2)
        val d3 = cross(p1, p2, p3)
        val d4 = cross(p1, p2, p4)
        if (((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
            ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
        ) {
            return true
        }
        if (d1 == 0f && onSegment(p3, p4, p1)) return true
        if (d2 == 0f && onSegment(p3, p4, p2)) return true
        if (d3 == 0f && onSegment(p1, p2, p3)) return true
        if (d4 == 0f && onSegment(p1, p2, p4)) return true
        return false
    }

    private fun cross(a: Point2D, b: Point2D, c: Point2D): Float =
        (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)

    private fun onSegment(a: Point2D, b: Point2D, p: Point2D): Boolean =
        p.x >= min(a.x, b.x) - 1e-4f && p.x <= max(a.x, b.x) + 1e-4f &&
            p.y >= min(a.y, b.y) - 1e-4f && p.y <= max(a.y, b.y) + 1e-4f

    private fun rectMatchesPolygon(rect: Rect2D, polygon: List<Point2D>, polyBounds: Rect2D): Boolean {
        if (!rect.intersects(polyBounds)) return false
        val cx = rect.centerX
        val cy = rect.centerY
        if (pointInPolygon(Point2D(cx, cy), polygon)) return true
        val corners = listOf(
            Point2D(rect.left, rect.top),
            Point2D(rect.right, rect.top),
            Point2D(rect.right, rect.bottom),
            Point2D(rect.left, rect.bottom),
        )
        if (corners.any { pointInPolygon(it, polygon) }) return true
        return polygon.any { rect.contains(it.x, it.y) }
    }

    fun findSelectedShapeIds(shapes: List<ShapeItem>, rect: Rect2D): Set<String> {
        val norm = rect.normalized()
        return shapes.filter { sh ->
            val b = Rect2D(
                min(sh.startX, sh.endX),
                min(sh.startY, sh.endY),
                max(sh.startX, sh.endX),
                max(sh.startY, sh.endY),
            )
            b.intersects(norm)
        }.mapTo(LinkedHashSet()) { it.id }
    }

    fun findSelectedShapeIds(shapes: List<ShapeItem>, polygon: List<Point2D>): Set<String> {
        if (polygon.size < 3 || shapes.isEmpty()) return emptySet()
        val polyBounds = Rect2D.fromPoints(polygon)
        return shapes.filter { sh ->
            val b = Rect2D(
                min(sh.startX, sh.endX),
                min(sh.startY, sh.endY),
                max(sh.startX, sh.endX),
                max(sh.startY, sh.endY),
            )
            rectMatchesPolygon(b, polygon, polyBounds)
        }.mapTo(LinkedHashSet()) { it.id }
    }

    fun findSelectedTextBoxIds(textBoxes: List<TextBoxItem>, rect: Rect2D): Set<String> {
        val norm = rect.normalized()
        return textBoxes.filter { tb ->
            Rect2D(tb.x, tb.y, tb.x + tb.width, tb.y + tb.height).intersects(norm)
        }.mapTo(LinkedHashSet()) { it.id }
    }

    fun findSelectedTextBoxIds(textBoxes: List<TextBoxItem>, polygon: List<Point2D>): Set<String> {
        if (polygon.size < 3 || textBoxes.isEmpty()) return emptySet()
        val polyBounds = Rect2D.fromPoints(polygon)
        return textBoxes.filter { tb ->
            rectMatchesPolygon(Rect2D(tb.x, tb.y, tb.x + tb.width, tb.y + tb.height), polygon, polyBounds)
        }.mapTo(LinkedHashSet()) { it.id }
    }

    fun findSelectedImageIds(images: List<ImageItem>, rect: Rect2D): Set<String> {
        val norm = rect.normalized()
        return images.filter { img ->
            Rect2D(img.x, img.y, img.x + img.width, img.y + img.height).intersects(norm)
        }.mapTo(LinkedHashSet()) { it.id }
    }

    fun findSelectedImageIds(images: List<ImageItem>, polygon: List<Point2D>): Set<String> {
        if (polygon.size < 3 || images.isEmpty()) return emptySet()
        val polyBounds = Rect2D.fromPoints(polygon)
        return images.filter { img ->
            rectMatchesPolygon(Rect2D(img.x, img.y, img.x + img.width, img.y + img.height), polygon, polyBounds)
        }.mapTo(LinkedHashSet()) { it.id }
    }
}
