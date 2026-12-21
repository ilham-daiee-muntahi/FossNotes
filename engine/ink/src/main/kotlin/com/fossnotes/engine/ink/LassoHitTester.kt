package com.fossnotes.engine.ink

import com.fossnotes.core.model.Point2D
import com.fossnotes.core.model.RawStrokeData
import com.fossnotes.core.model.Rect2D

/** Pure Kotlin ray-casting lasso hit-tester with AABB pre-filtering. */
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
            for (sub in visibleSubs) {
                for (pt in sub) {
                    val world = stroke.transform.mapPoint(pt.x, pt.y)
                    totalSamples++
                    if (pointInPolygon(world, lassoPolygon)) {
                        insideSamples++
                    }
                }
            }
            if (totalSamples > 0 && insideSamples * 2 >= totalSamples) {
                selected.add(stroke.id)
            }
        }
        return selected
    }
}
