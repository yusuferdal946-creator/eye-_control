package com.eyecontrol.app

import kotlin.math.abs
import kotlin.math.sqrt

data class GazePoint3D(val x: Float, val y: Float, val z: Float)

data class EyeLandmarks3D(
    val iris: GazePoint3D,
    val outerCorner: GazePoint3D,
    val innerCorner: GazePoint3D,
    val upperLid: GazePoint3D,
    val lowerLid: GazePoint3D
)

data class GazeEstimate(
    val x: Float, val y: Float, val confidence: Float,
    val leftX: Float, val leftY: Float, val leftConfidence: Float,
    val rightX: Float, val rightY: Float, val rightConfidence: Float
)

/** Keeps independent eye signals available for per-eye calibration. */
object GazeEstimator {
    private data class EyeSignal(val x: Float, val y: Float, val quality: Float)

    fun estimate(left: EyeLandmarks3D, right: EyeLandmarks3D): GazeEstimate? {
        val a = eyeSignal(left)
        val b = eyeSignal(right)
        if (a == null && b == null) return null
        val l = a ?: b!!
        val r = b ?: a!!
        if (a == null || b == null) {
            val only = a ?: b!!
            return GazeEstimate(
                only.x, only.y, only.quality * 0.5f,
                l.x, l.y, if (a == null) 0f else l.quality,
                r.x, r.y, if (b == null) 0f else r.quality
            )
        }
        val disagreement = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))
        val total = (a.quality + b.quality).coerceAtLeast(1e-4f)
        val agreement = (1f - disagreement / 0.58f).coerceIn(0.10f, 1f)
        val strongest = if (a.quality >= b.quality) a else b
        val averageX = (a.x * a.quality + b.x * b.quality) / total
        val averageY = (a.y * a.quality + b.y * b.quality) / total
        // Smoothly trust the clearer eye more as binocular disagreement grows.
        // This avoids the abrupt jumps caused by a hard disagreement threshold.
        val dominance = ((disagreement - 0.16f) / 0.42f).coerceIn(0f, 0.82f)
        val x = (averageX * (1f - dominance) + strongest.x * dominance).coerceIn(0f, 1f)
        val y = (averageY * (1f - dominance) + strongest.y * dominance).coerceIn(0f, 1f)
        val quality = ((total * 0.5f) * agreement * (1f - dominance * 0.18f)).coerceIn(0f, 1f)
        return GazeEstimate(x, y, quality, a.x, a.y, a.quality, b.x, b.y, b.quality)
    }

    private fun eyeSignal(eye: EyeLandmarks3D): EyeSignal? {
        val horizontal = eye.innerCorner - eye.outerCorner
        val width = horizontal.length()
        if (!width.isFinite() || width < 1e-4f) return null
        val h = horizontal / width
        val rawVertical = eye.lowerLid - eye.upperLid
        val vertical = rawVertical - h * rawVertical.dot(h)
        val aperture = vertical.length()
        val apertureRatio = aperture / width
        if (!aperture.isFinite() || apertureRatio !in 0.075f..0.60f) return null
        val v = vertical / aperture
        val center = (eye.outerCorner + eye.innerCorner + eye.upperLid + eye.lowerLid) / 4f
        val offset = eye.iris - center
        val x = 0.5f + offset.dot(h) / width
        val y = 0.5f + offset.dot(v) / aperture
        if (!x.isFinite() || !y.isFinite() || x !in -0.25f..1.25f || y !in -0.25f..1.25f) return null
        val openness = ((apertureRatio - 0.075f) / 0.22f).coerceIn(0.12f, 1f)
        val edgeDistance = maxOf(abs(x - 0.5f), abs(y - 0.5f))
        val boundsQuality = (1f - (edgeDistance - 0.42f).coerceAtLeast(0f) * 0.9f).coerceIn(0.35f, 1f)
        return EyeSignal(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f), openness * boundsQuality)
    }

    private operator fun GazePoint3D.minus(o: GazePoint3D) = GazePoint3D(x-o.x, y-o.y, z-o.z)
    private operator fun GazePoint3D.plus(o: GazePoint3D) = GazePoint3D(x+o.x, y+o.y, z+o.z)
    private operator fun GazePoint3D.div(s: Float) = GazePoint3D(x/s, y/s, z/s)
    private operator fun GazePoint3D.times(s: Float) = GazePoint3D(x*s, y*s, z*s)
    private fun GazePoint3D.dot(o: GazePoint3D) = x*o.x + y*o.y + z*o.z
    private fun GazePoint3D.length() = sqrt(dot(this))
}
