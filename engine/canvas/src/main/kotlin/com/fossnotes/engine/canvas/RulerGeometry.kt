package com.fossnotes.engine.canvas

import com.fossnotes.core.model.Point2D
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure Kotlin geometry for FossNotes's on-screen Ruler & Protractor tool.
 * Supports angle snapping (0°/45°/90°), protractor readout, and straightedge stroke snapping.
 */
data class RulerState(
    val visible: Boolean = false,
    val centerX: Float = 540f,
    val centerY: Float = 640f,
    val angleDeg: Float = 0f,
    val lengthPx: Float = 680f,
    val thicknessPx: Float = 92f,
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

    fun isPointInsideBody(sx: Float, sy: Float): Boolean {
        val local = toLocal(sx, sy)
        return abs(local.x) <= lengthPx * 0.5f && abs(local.y) <= thicknessPx * 0.5f
    }

    /**
     * If screen point `(sx, sy)` is within `snapMarginPx` of the top or bottom straightedge,
     * returns the projected point locked onto that straightedge; otherwise returns null.
     */
    fun snapToEdge(sx: Float, sy: Float, snapMarginPx: Float = 42f): Point2D? {
        val local = toLocal(sx, sy)
        if (abs(local.x) > lengthPx * 0.52f) return null
        val halfT = thicknessPx * 0.5f
        val distTop = abs(local.y - (-halfT))
        val distBottom = abs(local.y - halfT)
        return when {
            distTop <= snapMarginPx && distTop <= distBottom -> toScreen(local.x, -halfT)
            distBottom <= snapMarginPx -> toScreen(local.x, halfT)
            else -> null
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
