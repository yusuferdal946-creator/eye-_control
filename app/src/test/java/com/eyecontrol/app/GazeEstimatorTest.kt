package com.eyecontrol.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GazeEstimatorTest {
    private fun eye(irisX: Float = 0.5f, irisY: Float = 0.5f, aperture: Float = 0.25f) =
        EyeLandmarks3D(
            GazePoint3D(irisX, 0.5f + (irisY - 0.5f) * aperture, 0.02f),
            GazePoint3D(0f, 0.5f, 0f),
            GazePoint3D(1f, 0.5f, 0f),
            GazePoint3D(0.5f, 0.5f - aperture / 2f, 0.01f),
            GazePoint3D(0.5f, 0.5f + aperture / 2f, 0.01f)
        )

    @Test fun binocularEstimateUsesBothEyes() {
        val result = GazeEstimator.estimate(eye(0.42f, 0.48f), eye(0.46f, 0.52f))!!
        assertEquals(0.44f, result.x, 0.01f)
        assertEquals(0.50f, result.y, 0.02f)
        assert(result.confidence > 0.5f)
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

    @Test fun local3dProjectionHandlesDepthAxis() {
        val left = EyeLandmarks3D(
            GazePoint3D(0.5f, 0.5f, 0.03f),
            GazePoint3D(0f, 0.5f, 0f),
            GazePoint3D(1f, 0.5f, 0f),
            GazePoint3D(0.5f, 0.4f, 0f),
            GazePoint3D(0.5f, 0.6f, 0f)
        )
        val result = GazeEstimator.estimate(left, left)!!
        assertEquals(0.5f, result.x, 0.01f)
        assertEquals(0.5f, result.y, 0.01f)
    }
}
