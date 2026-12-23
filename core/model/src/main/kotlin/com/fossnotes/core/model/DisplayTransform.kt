package com.fossnotes.core.model

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Immutable 2D 3x3 affine transformation matrix stored in row-major order:
 *   [ a, c, tx ]
 *   [ b, d, ty ]
 *   [ 0, 0,  1 ]
 */
class DisplayTransform private constructor(
    private val m: FloatArray,
) {
    val a: Float get() = m[0]
    val c: Float get() = m[1]
    val tx: Float get() = m[2]
    val b: Float get() = m[3]
    val d: Float get() = m[4]
    val ty: Float get() = m[5]

    val determinant: Float get() = a * d - c * b
    val isMirrored: Boolean get() = determinant < 0f
    val scaleXMagnitude: Float get() = hypot(a.toDouble(), b.toDouble()).toFloat()
    val scaleYMagnitude: Float get() = hypot(c.toDouble(), d.toDouble()).toFloat()

    val rotationDegrees: Float
        get() {
            if (isIdentity) return 0f
            val sign = if (isMirrored) -1f else 1f
            return normalizeAngle(Math.toDegrees(atan2((b * sign).toDouble(), (a * sign).toDouble())).toFloat())
        }

    val isIdentity: Boolean
        get() {
            if (this === IDENTITY) return true
            return abs(a - 1f) < EPS &&
                abs(b) < EPS &&
                abs(c) < EPS &&
                abs(d - 1f) < EPS &&
                abs(tx) < EPS &&
                abs(ty) < EPS
        }

    fun translated(dx: Float, dy: Float): DisplayTransform {
        if (abs(dx) < EPS && abs(dy) < EPS) return this
        return fromAffine6(a, b, c, d, tx + dx, ty + dy)
    }

    fun scaled(scale: Float, pivotX: Float = 0f, pivotY: Float = 0f): DisplayTransform =
        scaledXY(scale, scale, pivotX, pivotY)

    fun scaledXY(scaleX: Float, scaleY: Float, pivotX: Float = 0f, pivotY: Float = 0f): DisplayTransform {
        if (abs(scaleX - 1f) < EPS && abs(scaleY - 1f) < EPS) return this
        val scaleMatrix = fromAffine6(
            a = scaleX,
            b = 0f,
            c = 0f,
            d = scaleY,
            tx = pivotX - scaleX * pivotX,
            ty = pivotY - scaleY * pivotY,
        )
        return postConcat(scaleMatrix)
    }

    fun rotated(deltaDeg: Float, pivotX: Float, pivotY: Float): DisplayTransform {
        val rot = fromRotationAround(deltaDeg, pivotX, pivotY)
        return if (rot.isIdentity) this else postConcat(rot)
    }

    fun flippedInWorld(baseBounds: Rect2D, horizontal: Boolean): DisplayTransform {
        val cx = a * baseBounds.centerX + c * baseBounds.centerY + tx
        val cy = b * baseBounds.centerX + d * baseBounds.centerY + ty
        val flip = if (horizontal) {
            fromAffine6(-1f, 0f, 0f, 1f, cx * 2f, 0f)
        } else {
            fromAffine6(1f, 0f, 0f, -1f, 0f, cy * 2f)
        }
        return postConcat(flip)
    }

    /** Returns `other * this` so `this` is applied first and `other` second. */
    fun postConcat(other: DisplayTransform): DisplayTransform {
        if (other.isIdentity) return this
        if (isIdentity) return other
        return multiply(other.m, m)
    }

    fun invert(): DisplayTransform? {
        val det = determinant
        if (abs(det) < DET_EPS || !det.isFinite()) return null
        val invDet = 1f / det
        val ia = d * invDet
        val ib = -b * invDet
        val ic = -c * invDet
        val id = a * invDet
        val itx = -(ia * tx + ic * ty)
        val ity = -(ib * tx + id * ty)
        return fromAffine6(ia, ib, ic, id, itx, ity)
    }

    fun mapPoint(x: Float, y: Float): Point2D = Point2D(
        x = a * x + c * y + tx,
        y = b * x + d * y + ty,
    )

    fun mapPoint(point: Point2D): Point2D = mapPoint(point.x, point.y)

    fun mapPoints(pts: FloatArray) {
        if (isIdentity) return
        var i = 0
        while (i + 1 < pts.size) {
            val x = pts[i]
            val y = pts[i + 1]
            pts[i] = a * x + c * y + tx
            pts[i + 1] = b * x + d * y + ty
            i += 2
        }
    }

    fun mapBoundingBox(baseBounds: Rect2D): Rect2D {
        if (isIdentity) return baseBounds
        val corners = floatArrayOf(
            baseBounds.left, baseBounds.top,
            baseBounds.right, baseBounds.top,
            baseBounds.right, baseBounds.bottom,
            baseBounds.left, baseBounds.bottom,
        )
        mapPoints(corners)
        var minX = corners[0]
        var maxX = corners[0]
        var minY = corners[1]
        var maxY = corners[1]
        var i = 2
        while (i < corners.size) {
            val x = corners[i]
            val y = corners[i + 1]
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
            i += 2
        }
        return Rect2D(minX, minY, maxX, maxY)
    }

    fun toMatrix9(): FloatArray = m.copyOf()

    fun toAffine6(): FloatArray = floatArrayOf(a, b, c, d, tx, ty)

    fun serialize(): String? {
        if (isIdentity) return null
        return m.joinToString(",") { it.toString() }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DisplayTransform) return false
        return abs(a - other.a) < EPS &&
            abs(b - other.b) < EPS &&
            abs(c - other.c) < EPS &&
            abs(d - other.d) < EPS &&
            abs(tx - other.tx) < EPS &&
            abs(ty - other.ty) < EPS
    }

    override fun hashCode(): Int {
        var result = a.hashCode()
        result = 31 * result + b.hashCode()
        result = 31 * result + c.hashCode()
        result = 31 * result + d.hashCode()
        result = 31 * result + tx.hashCode()
        result = 31 * result + ty.hashCode()
        return result
    }

    override fun toString(): String =
        "DisplayTransform(a=$a, b=$b, c=$c, d=$d, tx=$tx, ty=$ty)"

    companion object {
        private const val EPS = 1e-6f
        private const val DET_EPS = 1e-9f

        val IDENTITY = DisplayTransform(floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f))

        fun fromAffine6(a: Float, b: Float, c: Float, d: Float, tx: Float, ty: Float): DisplayTransform =
            fromRawValues(floatArrayOf(a, c, tx, b, d, ty, 0f, 0f, 1f))

        fun fromMatrix9(values: FloatArray): DisplayTransform {
            require(values.size >= 9) { "Expected 9 floats, got ${values.size}" }
            return fromRawValues(values)
        }

        fun fromRotationAround(degrees: Float, pivotX: Float, pivotY: Float): DisplayTransform {
            val norm = normalizeAngle(degrees)
            if (norm == 0f) return IDENTITY
            val rad = Math.toRadians(norm.toDouble())
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            return fromAffine6(
                a = cosA,
                b = sinA,
                c = -sinA,
                d = cosA,
                tx = pivotX - cosA * pivotX + sinA * pivotY,
                ty = pivotY - sinA * pivotX - cosA * pivotY,
            )
        }

        fun fromSerialized(serialized: String?): DisplayTransform {
            if (serialized.isNullOrBlank()) return IDENTITY
            val parts = serialized.trim().split(",")
            if (parts.size != 9) return IDENTITY
            val values = FloatArray(9)
            for (i in 0 until 9) {
                val parsed = parts[i].trim().toFloatOrNull() ?: return IDENTITY
                if (!parsed.isFinite()) return IDENTITY
                values[i] = parsed
            }
            return fromRawValues(values)
        }

        fun normalizeAngle(degrees: Float): Float {
            if (!degrees.isFinite()) return 0f
            val mod = ((degrees % 360f) + 360f) % 360f
            return if (mod >= 360f - 1e-5f || abs(mod) < 1e-5f) 0f else mod
        }

        private fun multiply(left: FloatArray, right: FloatArray): DisplayTransform {
            val a = left[0] * right[0] + left[1] * right[3]
            val c = left[0] * right[1] + left[1] * right[4]
            val tx = left[0] * right[2] + left[1] * right[5] + left[2]
            val b = left[3] * right[0] + left[4] * right[3]
            val d = left[3] * right[1] + left[4] * right[4]
            val ty = left[3] * right[2] + left[4] * right[5] + left[5]
            return fromAffine6(a, b, c, d, tx, ty)
        }

        private fun cleanZero(v: Float): Float = if (v == 0f) 0f else v

        private fun fromRawValues(v: FloatArray): DisplayTransform {
            val a = cleanZero(v[0])
            val c = cleanZero(v[1])
            val tx = cleanZero(v[2])
            val b = cleanZero(v[3])
            val d = cleanZero(v[4])
            val ty = cleanZero(v[5])
            if (!a.isFinite() || !b.isFinite() || !c.isFinite() || !d.isFinite() || !tx.isFinite() || !ty.isFinite()) {
                return IDENTITY
            }
            val isId = abs(a - 1f) < EPS &&
                abs(b) < EPS &&
                abs(c) < EPS &&
                abs(d - 1f) < EPS &&
                abs(tx) < EPS &&
                abs(ty) < EPS
            return if (isId) IDENTITY else DisplayTransform(floatArrayOf(a, c, tx, b, d, ty, 0f, 0f, 1f))
        }
    }
}
