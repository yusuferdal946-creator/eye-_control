package com.eyecontrol.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class GazeEstimatorTest {
    private fun eye(irisX: Float = 0.5f, irisY: Float = 0.5f, aperture: Float = 0.25f) =
        EyeLandmarks3D(
            GazePoint3D(irisX, 0.5f + (irisY - 0.5f) * aperture, 0.02f),
            GazePoint3D(0f, 0.5f, 0f),
            GazePoint3D(1f, 0.5f, 0f),
            GazePoint3D(0.5f, 0.5f - aperture / 2f, 0.01f),
            GazePoint3D(0.5f, 0.5f + aperture / 2f, 0.01f)
        )

    private fun rotate(point: GazePoint3D, angle: Float): GazePoint3D {
        val c = cos(angle); val s = sin(angle)
        val x = point.x - 0.5f; val y = point.y - 0.5f
        return GazePoint3D(0.5f + x*c - y*s, 0.5f + x*s + y*c, point.z)
    }

    private fun rotateEye(eye: EyeLandmarks3D, angle: Float) = EyeLandmarks3D(
        rotate(eye.iris, angle), rotate(eye.outerCorner, angle),
        rotate(eye.innerCorner, angle), rotate(eye.upperLid, angle),
        rotate(eye.lowerLid, angle)
    )

    @Test fun binocularEstimateUsesBothEyes() {
        val result = GazeEstimator.estimate(eye(0.42f, 0.48f), eye(0.46f, 0.52f))!!
        assertEquals(0.44f, result.x, 0.01f)
        assertEquals(0.50f, result.y, 0.02f)
        assert(result.confidence > 0.5f)
    }

    @Test fun independentEyeSignalsRemainAvailableForCalibration() {
        val result = GazeEstimator.estimate(eye(0.42f, 0.48f), eye(0.46f, 0.52f))!!
        assertEquals(0.42f, result.leftX, 0.02f)
        assertEquals(0.48f, result.leftY, 0.02f)
        assertEquals(0.46f, result.rightX, 0.02f)
        assertEquals(0.52f, result.rightY, 0.02f)
        assert(result.leftConfidence > 0f)
        assert(result.rightConfidence > 0f)
    }

    @Test fun closedEyesAreRejected() {
        assertNull(GazeEstimator.estimate(eye(aperture = 0.02f), eye(aperture = 0.02f)))
    }

    @Test fun oneUsableEyeCanStillProduceAnEstimate() {
        val result = GazeEstimator.estimate(eye(aperture = 0.25f), eye(aperture = 0.02f))
        assert(result != null)
        assertEquals(0.5f, result!!.x, 0.02f)
    }

    @Test fun strongBinocularDisagreementReducesConfidence() {
        val result = GazeEstimator.estimate(eye(0.1f, 0.2f), eye(0.9f, 0.8f))!!
        assert(result.confidence < 0.5f)
    }

    @Test fun orthonormalEyeFrameIsInvariantToHeadRoll() {
        val base = eye(0.43f, 0.56f)
        val rolled = rotateEye(base, 0.7f)
        val result = GazeEstimator.estimate(rolled, rolled)!!
        assertEquals(0.43f, result.x, 0.025f)
        assertEquals(0.56f, result.y, 0.025f)
    }

    @Test fun depthCoordinatesParticipateInEyeProjection() {
        val a = EyeLandmarks3D(
            GazePoint3D(0.5f, 0.5f, 0.03f),
            GazePoint3D(0f, 0.5f, 0f), GazePoint3D(1f, 0.5f, 0f),
            GazePoint3D(0.5f, 0.4f, 0f), GazePoint3D(0.5f, 0.6f, 0f)
        )
        val result = GazeEstimator.estimate(a, a)!!
        assertEquals(0.5f, result.x, 0.01f)
        assertEquals(0.5f, result.y, 0.01f)
    }
}
