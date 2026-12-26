package com.eyecontrol.app

import org.junit.Assert.*
import org.junit.Test

class EyeOpeningAnalyzerTest {
    private val outer = GazePoint3D(0f, 0.5f, 0f)
    private val inner = GazePoint3D(1f, 0.5f, 0f)

    @Test fun openEyeProducesHighOpenness() {
        val result = EyeOpeningAnalyzer.measure(outer, inner, GazePoint3D(0.5f, 0.35f, 0f), GazePoint3D(0.5f, 0.65f, 0f))!!
        assertTrue(result.isOpen)
        assertEquals(1f, result.normalizedOpenness, 0.0001f)
    }

    @Test fun closedEyeIsNotMarkedOpen() {
        val result = EyeOpeningAnalyzer.measure(outer, inner, GazePoint3D(0.5f, 0.49f, 0f), GazePoint3D(0.5f, 0.51f, 0f))!!
        assertFalse(result.isOpen)
        assertEquals(0f, result.normalizedOpenness, 0.0001f)
    }

    @Test fun invalidCoordinatesAreRejected() {
        assertNull(EyeOpeningAnalyzer.measure(outer, inner, GazePoint3D(Float.NaN, 0f, 0f), GazePoint3D(0f, 1f, 0f)))
    }

    @Test fun degenerateEyeWidthIsRejected() {
        val point = GazePoint3D(0.2f, 0.2f, 0f)
        assertNull(EyeOpeningAnalyzer.measure(point, point, point, point))
    }
}
