package com.eyecontrol.app

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Lightweight head-pose proxy derived from MediaPipe face landmarks.
 * It is not a calibrated 6DoF camera solve; it measures relative yaw, pitch
 * and roll changes to detect when head movement makes eye-only gaze less reliable.
 */
data class FacePose(val yaw: Float, val pitch: Float, val roll: Float)

object HeadPoseEstimator {
    fun estimate(
        nose: GazePoint3D,
        forehead: GazePoint3D,
        chin: GazePoint3D,
        leftEye: GazePoint3D,
        rightEye: GazePoint3D,
        leftMouth: GazePoint3D,
        rightMouth: GazePoint3D
    ): FacePose? {
        val points = listOf(nose, forehead, chin, leftEye, rightEye, leftMouth, rightMouth)
        if (points.any { !it.x.isFinite() || !it.y.isFinite() || !it.z.isFinite() }) return null
        fun subtract(a: GazePoint3D, b: GazePoint3D) =
            GazePoint3D(a.x - b.x, a.y - b.y, a.z - b.z)
        fun dot(a: GazePoint3D, b: GazePoint3D) = a.x * b.x + a.y * b.y + a.z * b.z
        fun scale(a: GazePoint3D, amount: Float) =
            GazePoint3D(a.x * amount, a.y * amount, a.z * amount)
        fun cross(a: GazePoint3D, b: GazePoint3D) = GazePoint3D(
            a.y * b.z - a.z * b.y,
            a.z * b.x - a.x * b.z,
            a.x * b.y - a.y * b.x
        )
        fun unit(a: GazePoint3D): GazePoint3D? {
            val length = sqrt(dot(a, a))
            return if (length > 1e-5f && length.isFinite()) scale(a, 1f / length) else null
        }

        val eyeVector = subtract(rightEye, leftEye)
        val eyeDistance = sqrt(dot(eyeVector, eyeVector))
        val horizontalAxis = unit(eyeVector) ?: return null
        val rawVertical = subtract(chin, forehead)
        val verticalOrthogonal = subtract(rawVertical, scale(horizontalAxis, dot(rawVertical, horizontalAxis)))
        val verticalAxis = unit(verticalOrthogonal) ?: return null
        val faceNormal = unit(cross(horizontalAxis, verticalAxis)) ?: return null
        val faceHeight = sqrt(dot(verticalOrthogonal, verticalOrthogonal))
        if (eyeDistance < 1e-4f || faceHeight < 1e-4f) return null

        val eyeMid = scale(GazePoint3D(
            leftEye.x + rightEye.x, leftEye.y + rightEye.y, leftEye.z + rightEye.z
        ), 0.5f)
        val mouthMid = scale(GazePoint3D(
            leftMouth.x + rightMouth.x, leftMouth.y + rightMouth.y, leftMouth.z + rightMouth.z
        ), 0.5f)
        val noseVector = subtract(nose, eyeMid)
        val mouthVector = subtract(mouthMid, eyeMid)

        // Build an orthonormal 3D face coordinate frame. Yaw is nose/mouth
        // displacement along the face normal; pitch is displacement along the
        // forehead-to-chin axis. This uses MediaPipe relative depth rather
        // than treating a 2D nose shift as the whole head rotation.
        val yaw = (dot(noseVector, faceNormal) * 0.82f +
            dot(mouthVector, faceNormal) * 0.18f) / eyeDistance
        val pitch = dot(noseVector, verticalAxis) / faceHeight
        val roll = atan2(rightEye.y - leftEye.y, rightEye.x - leftEye.x)
        if (!yaw.isFinite() || !pitch.isFinite() || !roll.isFinite()) return null
        return FacePose(yaw, pitch, roll)
    }
}

/**
 * Establishes a neutral pose on the first valid frame. Confidence falls when
 * the head moves far from that pose or rotates quickly, allowing gaze filters
 * to suppress unreliable frames without abruptly hiding the cursor.
 */
class HeadPoseMotionTracker {
    private var neutral: FacePose? = null
    private var previous: FacePose? = null

    @Synchronized
    fun confidence(current: FacePose): Float {
        val baseline = neutral ?: current.also { neutral = it }
        val prior = previous ?: current
        val yawOffset = abs(current.yaw - baseline.yaw)
        val pitchOffset = abs(current.pitch - baseline.pitch)
        val rollOffset = abs(current.roll - baseline.roll)
        val yawSpeed = abs(current.yaw - prior.yaw)
        val pitchSpeed = abs(current.pitch - prior.pitch)
        val rollSpeed = abs(current.roll - prior.roll)
        previous = current

        val posePenalty = yawOffset * 0.55f + pitchOffset * 0.55f + rollOffset * 0.25f
        val motionPenalty = yawSpeed * 2.0f + pitchSpeed * 2.0f + rollSpeed * 0.8f
        return (1f - posePenalty - motionPenalty).coerceIn(0.45f, 1f)
    }

    @Synchronized
    fun reset() {
        neutral = null
        previous = null
    }
}
