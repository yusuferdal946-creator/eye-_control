package com.eyecontrol.app

import kotlin.math.abs
import kotlin.math.sqrt

/** MediaPipe normalized 3D landmark coordinates. */
data class GazePoint3D(val x: Float, val y: Float, val z: Float)

data class EyeLandmarks3D(
    val iris: GazePoint3D,
    val outerCorner: GazePoint3D,
    val innerCorner: GazePoint3D,
    val upperLid: GazePoint3D,
    val lowerLid: GazePoint3D
)

data class GazeEstimate(val x: Float, val y: Float, val confidence: Float)

/**
 * Estimates iris position in a per-eye orthonormal coordinate frame.
 * The frame is built from eye corners and eyelids, so image roll and much
 * of the head/camera framing variation are normalized before calibration.
 *
 * This estimates eye-in-socket direction from monocular RGB landmarks. It is
 * not a physical depth measurement and still requires per-device calibration.
 */
object GazeEstimator {
    private data class EyeSignal(val x: Float, val y: Float, val quality: Float)

    fun estimate(left: EyeLandmarks3D, right: EyeLandmarks3D): GazeEstimate? {
        val a = eyeSignal(left)
        val b = eyeSignal(right)
        if (a == null && b == null) return null
        if (a == null) return b?.let { GazeEstimate(it.x, it.y, it.quality * 0.5f) }
        if (b == null) return GazeEstimate(a.x, a.y, a.quality * 0.5f)

        val disagreement = abs(a.x - b.x) + abs(a.y - b.y)
        if (disagreement > 0.62f) {
            val strongest = if (a.quality >= b.quality) a else b
            return GazeEstimate(strongest.x, strongest.y, strongest.quality * 0.35f)
        }

        val total = a.quality + b.quality
        val agreement = (1f - disagreement / 0.9f).coerceIn(0.25f, 1f)
        return GazeEstimate(
            ((a.x * a.quality + b.x * b.quality) / total).coerceIn(0f, 1f),
            ((a.y * a.quality + b.y * b.quality) / total).coerceIn(0f, 1f),
            (((a.quality + b.quality) * 0.5f) * agreement).coerceIn(0f, 1f)
        )
    }

    private fun eyeSignal(eye: EyeLandmarks3D): EyeSignal? {
        val horizontal = eye.innerCorner - eye.outerCorner
        val width = horizontal.length()
        if (!width.isFinite() || width < 1e-4f) return null
        val h = horizontal / width

        val rawVertical = eye.lowerLid - eye.upperLid
        // Gram-Schmidt: remove any component parallel to the horizontal axis.
        val vertical = rawVertical - h * rawVertical.dot(h)
        val aperture = vertical.length()
        if (!aperture.isFinite() || aperture / width !in 0.075f..0.60f) return null
        val v = vertical / aperture

        val eyeCenter = (eye.outerCorner + eye.innerCorner + eye.upperLid + eye.lowerLid) / 4f
        val irisOffset = eye.iris - eyeCenter
        val x = 0.5f + irisOffset.dot(h) / width
        val y = 0.5f + irisOffset.dot(v) / aperture
        if (!x.isFinite() || !y.isFinite() || x !in -0.25f..1.25f || y !in -0.25f..1.25f) return null

        val openness = ((aperture / width - 0.075f) / 0.20f).coerceIn(0.15f, 1f)
        val boundsQuality = (1f - (maxOf(abs(x - 0.5f), abs(y - 0.5f)) - 0.5f).coerceAtLeast(0f))
            .coerceIn(0.4f, 1f)
        return EyeSignal(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f), openness * boundsQuality)
    }

    private operator fun GazePoint3D.minus(o: GazePoint3D) = GazePoint3D(x-o.x, y-o.y, z-o.z)
    private operator fun GazePoint3D.plus(o: GazePoint3D) = GazePoint3D(x+o.x, y+o.y, z+o.z)
    private operator fun GazePoint3D.div(s: Float) = GazePoint3D(x/s, y/s, z/s)
    private operator fun GazePoint3D.times(s: Float) = GazePoint3D(x*s, y*s, z*s)
    private fun GazePoint3D.dot(o: GazePoint3D) = x*o.x + y*o.y + z*o.z
    private fun GazePoint3D.length() = sqrt(dot(this))
}
