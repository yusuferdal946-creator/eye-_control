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
}
