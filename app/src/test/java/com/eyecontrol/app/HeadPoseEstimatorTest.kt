package com.eyecontrol.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class HeadPoseEstimatorTest {
    private fun point(x: Float, y: Float) = GazePoint3D(x, y, 0f)

    private fun neutralPose() = HeadPoseEstimator.estimate(
        nose = point(0.5f, 0.48f),
        forehead = point(0.5f, 0.1f),
        chin = point(0.5f, 0.9f),
        leftEye = point(0.3f, 0.35f),
        rightEye = point(0.7f, 0.35f),
        leftMouth = point(0.38f, 0.68f),
        rightMouth = point(0.62f, 0.68f)
    )

    @Test fun estimatesNeutralHeadPose() {
        val pose = neutralPose()
        assertNotNull(pose)
        assertEquals(0f, pose!!.yaw, 0.001f)
        assertEquals(0.1625f, pose.pitch, 0.01f)
        assertEquals(0f, pose.roll, 0.001f)
    }

    @Test fun rejectsDegenerateFaceGeometry() {
        val p = point(0.5f, 0.5f)
        assertNull(HeadPoseEstimator.estimate(p, p, p, p, p, p, p))
    }

    @Test fun stableHeadKeepsFullConfidenceAndMovementReducesIt() {
        val tracker = HeadPoseMotionTracker()
        val base = neutralPose()!!
        assertEquals(1f, tracker.confidence(base), 0.001f)
        assertEquals(1f, tracker.confidence(base), 0.001f)
        val moved = FacePose(base.yaw + 0.3f, base.pitch + 0.2f, base.roll + 0.1f)
        assert(tracker.confidence(moved) < 1f)
        assert(tracker.confidence(moved) >= 0.45f)
    }

    @Test fun resetLearnsANewNeutralPose() {
        val tracker = HeadPoseMotionTracker()
        val first = neutralPose()!!
        tracker.confidence(first)
        tracker.confidence(FacePose(first.yaw + 0.4f, first.pitch, first.roll))
        tracker.reset()
        assertEquals(1f, tracker.confidence(FacePose(first.yaw + 0.4f, first.pitch, first.roll)), 0.001f)
    }

    @Test fun threeDimensionalNoseDepthContributesToYaw() {
        val base = neutralPose()!!
        val turned = HeadPoseEstimator.estimate(
            nose = GazePoint3D(0.5f, 0.48f, 0.12f),
            forehead = point(0.5f, 0.1f),
            chin = point(0.5f, 0.9f),
            leftEye = point(0.3f, 0.35f),
            rightEye = point(0.7f, 0.35f),
            leftMouth = point(0.38f, 0.68f),
            rightMouth = point(0.62f, 0.68f)
        )!!
        assertEquals(0f, base.yaw, 0.001f)
        assert(turned.yaw > 0.1f)
    }

    @Test fun commonCameraTranslationDoesNotChangeHeadPose() {
        val base = neutralPose()!!
        fun shifted(p: GazePoint3D) = GazePoint3D(p.x + 0.2f, p.y - 0.1f, p.z + 0.3f)
        val moved = HeadPoseEstimator.estimate(
            shifted(point(0.5f, 0.48f)), shifted(point(0.5f, 0.1f)),
            shifted(point(0.5f, 0.9f)), shifted(point(0.3f, 0.35f)),
            shifted(point(0.7f, 0.35f)), shifted(point(0.38f, 0.68f)),
            shifted(point(0.62f, 0.68f))
        )!!
        assertEquals(base.yaw, moved.yaw, 0.001f)
        assertEquals(base.pitch, moved.pitch, 0.001f)
    }

    @Test fun yawAndPitchRemainStableWhenTheFaceRolls() {
        fun rotate(p: GazePoint3D, angle: Float): GazePoint3D {
            val c = kotlin.math.cos(angle)
            val s = kotlin.math.sin(angle)
            val x = p.x - 0.5f
            val y = p.y - 0.5f
            return GazePoint3D(0.5f + x * c - y * s, 0.5f + x * s + y * c, p.z)
        }
        val points = listOf(
            point(0.5f, 0.48f), point(0.5f, 0.1f), point(0.5f, 0.9f),
            point(0.3f, 0.35f), point(0.7f, 0.35f),
            point(0.38f, 0.68f), point(0.62f, 0.68f)
        )
        val base = HeadPoseEstimator.estimate(
            points[0], points[1], points[2], points[3], points[4], points[5], points[6]
        )!!
        val rotated = points.map { rotate(it, 0.55f) }
        val rolled = HeadPoseEstimator.estimate(
            rotated[0], rotated[1], rotated[2], rotated[3], rotated[4], rotated[5], rotated[6]
        )!!
        assertEquals(base.yaw, rolled.yaw, 0.015f)
        assertEquals(base.pitch, rolled.pitch, 0.015f)
    }
}
