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
        val eyeDx = rightEye.x - leftEye.x
        val eyeDy = rightEye.y - leftEye.y
        val eyeDistance = sqrt(eyeDx * eyeDx + eyeDy * eyeDy)
        if (eyeDistance < 1e-4f) return null
        val axisX = eyeDx / eyeDistance
        val axisY = eyeDy / eyeDistance
        val faceHeight = abs((chin.x - forehead.x) * -axisY + (chin.y - forehead.y) * axisX)
        if (faceHeight < 1e-4f) return null

        val eyeMidX = (leftEye.x + rightEye.x) * 0.5f
        val eyeMidY = (leftEye.y + rightEye.y) * 0.5f
        val mouthMidX = (leftMouth.x + rightMouth.x) * 0.5f
        // Project facial landmarks onto the eye-line coordinate system so
        // ordinary head roll does not masquerade as yaw or pitch.
        val noseAlongEyeLine = (nose.x - eyeMidX) * axisX + (nose.y - eyeMidY) * axisY
        val mouthAlongEyeLine = (mouthMidX - eyeMidX) * axisX +
            (((leftMouth.y + rightMouth.y) * 0.5f) - eyeMidY) * axisY
        val yaw2d = (noseAlongEyeLine * 0.75f + mouthAlongEyeLine * 0.25f) / eyeDistance
        // MediaPipe's relative landmark depth provides a second, independent
        // yaw cue when one side of the face moves closer to the camera.
        val depthYaw = (rightEye.z - leftEye.z) / eyeDistance
        val yaw = yaw2d * 0.72f + depthYaw * 0.28f
        val pitch = ((nose.x - eyeMidX) * -axisY + (nose.y - eyeMidY) * axisX) / faceHeight
        val roll = atan2(eyeDy, eyeDx)
        if (!yaw.isFinite() || !pitch.isFinite() || !roll.isFinite() || !mouthMidX.isFinite()) return null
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
