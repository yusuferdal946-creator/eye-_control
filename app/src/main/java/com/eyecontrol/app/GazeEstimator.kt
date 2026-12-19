package com.eyecontrol.app

import kotlin.math.sqrt

/** A point in MediaPipe's normalized 3D face coordinate space. */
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
 * Converts iris position into a local 3D eye coordinate system.
 *
 * Projecting the iris vector onto the eye-corner and eyelid axes makes the
 * measurement less sensitive to head roll and camera framing than raw image X/Y.
 * This is still monocular RGB estimation, not a depth-camera eye tracker.
 */
object GazeEstimator {
    private data class EyeSignal(val x: Float, val y: Float, val quality: Float)

    fun estimate(left: EyeLandmarks3D, right: EyeLandmarks3D): GazeEstimate? {
        val a = eyeSignal(left)
        val b = eyeSignal(right)
        if (a == null && b == null) return null
        if (a == null) return b?.let { GazeEstimate(it.x, it.y, it.quality * 0.55f) }
        if (b == null) return GazeEstimate(a.x, a.y, a.quality * 0.55f)

        val disagreement = kotlin.math.abs(a.x - b.x) + kotlin.math.abs(a.y - b.y)
        if (disagreement > 0.62f) {
            val stronger = if (a.quality >= b.quality) a else b
            return GazeEstimate(stronger.x, stronger.y, stronger.quality * 0.45f)
        }

        val total = a.quality + b.quality
        val x = (a.x * a.quality + b.x * b.quality) / total
        val y = (a.y * a.quality + b.y * b.quality) / total
        val agreement = (1f - disagreement / 0.9f).coerceIn(0.35f, 1f)
        return GazeEstimate(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f),
            ((a.quality + b.quality) * 0.5f * agreement).coerceIn(0f, 1f))
    }

    private fun eyeSignal(eye: EyeLandmarks3D): EyeSignal? {
        val horizontal = eye.innerCorner - eye.outerCorner
        val vertical = eye.lowerLid - eye.upperLid
        val horizontalLength2 = horizontal.dot(horizontal)
        val verticalLength2 = vertical.dot(vertical)
        if (horizontalLength2 < 1e-7f || verticalLength2 < 1e-8f) return null

        val aperture = sqrt(verticalLength2 / horizontalLength2)
        // Ignore blinks/near-closed eyes and implausible landmark geometry.
        if (!aperture.isFinite() || aperture < 0.075f || aperture > 0.60f) return null

        val irisFromOuter = eye.iris - eye.outerCorner
        val irisFromUpper = eye.iris - eye.upperLid
        val x = irisFromOuter.dot(horizontal) / horizontalLength2
        val y = irisFromUpper.dot(vertical) / verticalLength2
        if (!x.isFinite() || !y.isFinite() || x !in -0.25f..1.25f || y !in -0.25f..1.25f) return null

        val quality = ((aperture - 0.075f) / 0.20f).coerceIn(0.20f, 1f)
        return EyeSignal(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f), quality)
    }

    private operator fun GazePoint3D.minus(other: GazePoint3D) =
        GazePoint3D(x - other.x, y - other.y, z - other.z)

    private fun GazePoint3D.dot(other: GazePoint3D) =
        x * other.x + y * other.y + z * other.z
}
