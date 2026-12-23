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

    fun findSelectedStrokeIds(
        strokes: List<RawStrokeData>,
        lassoPolygon: List<Point2D>,
    ): Set<String> {
        if (lassoPolygon.size < 3 || strokes.isEmpty()) return emptySet()
        val polyBounds = Rect2D.fromPoints(lassoPolygon)
        val selected = LinkedHashSet<String>()
        for (stroke in strokes) {
            if (StrokeMaskEngine.isFullyErased(stroke.masks)) continue
            if (!stroke.computeWorldBounds().intersects(polyBounds)) continue
            val visibleSubs = StrokeMaskEngine.extractVisibleSubStrokes(stroke)
            var totalSamples = 0
            var insideSamples = 0
            var intersectsPolygonEdge = false
            for (sub in visibleSubs) {
                var prevWorld: Point2D? = null
                for (pt in sub) {
                    val world = stroke.transform.mapPoint(pt.x, pt.y)
                    totalSamples++
                    if (pointInPolygon(world, lassoPolygon)) {
                        insideSamples++
                    }
                    if (!intersectsPolygonEdge && prevWorld != null) {
                        if (segmentIntersectsPolygon(prevWorld, world, lassoPolygon)) {
                            intersectsPolygonEdge = true
                        }
                    }
                    prevWorld = world
                }
            }
            val matchedBySamples = totalSamples > 0 && insideSamples > 0 && (
                totalSamples <= 3 ||
                    insideSamples * 4 >= totalSamples ||
                    insideSamples >= 2
                )
            if (matchedBySamples || intersectsPolygonEdge) {
                selected.add(stroke.id)
            }
        }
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

    private fun segmentIntersectsPolygon(a: Point2D, b: Point2D, polygon: List<Point2D>): Boolean {
        var j = polygon.size - 1
        for (i in polygon.indices) {
            if (StrokeMaskEngine.segmentToSegmentDistance(a, b, polygon[j], polygon[i]) <= 1e-3f) {
                return true
            }
            j = i
        }
        return false
    }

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
