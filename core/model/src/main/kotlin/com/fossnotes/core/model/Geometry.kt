package com.fossnotes.core.model

import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min

@Serializable
data class Point2D(
    val x: Float,
    val y: Float,
)

@Serializable
data class Rect2D(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f

    fun normalized(): Rect2D = Rect2D(
        left = min(left, right),
        top = min(top, bottom),
        right = max(left, right),
        bottom = max(top, bottom),
    )

    fun intersects(other: Rect2D): Boolean =
        left <= other.right && right >= other.left && top <= other.bottom && bottom >= other.top

    fun contains(x: Float, y: Float): Boolean =
        x in left..right && y in top..bottom

    fun expanded(pad: Float): Rect2D = Rect2D(
        left = left - pad,
        top = top - pad,
        right = right + pad,
        bottom = bottom + pad,
    )

    fun union(other: Rect2D): Rect2D = Rect2D(
        left = min(left, other.left),
        top = min(top, other.top),
        right = max(right, other.right),
        bottom = max(bottom, other.bottom),
    )

    companion object {
        val EMPTY = Rect2D(0f, 0f, 0f, 0f)

        fun fromPoints(points: List<Point2D>): Rect2D {
            if (points.isEmpty()) return EMPTY
            var minX = points[0].x
            var maxX = points[0].x
            var minY = points[0].y
            var maxY = points[0].y
            for (i in 1 until points.size) {
                val p = points[i]
                if (p.x < minX) minX = p.x
                if (p.x > maxX) maxX = p.x
                if (p.y < minY) minY = p.y
                if (p.y > maxY) maxY = p.y
            }
            return Rect2D(minX, minY, maxX, maxY)
        }
    }
}
