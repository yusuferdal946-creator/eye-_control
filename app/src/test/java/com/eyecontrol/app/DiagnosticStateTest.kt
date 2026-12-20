package com.eyecontrol.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticStateTest {
    @Test
    fun stableSamplesProduceHighStability() {
        DiagnosticState.reset()
        repeat(12) { DiagnosticState.updateStability(0.5f, 0.5f) }
        assertEquals(100f, DiagnosticState.updateStability(0.5f, 0.5f), 0.01f)
    }

    @Test
    fun jitterReducesStability() {
        DiagnosticState.reset()
        var result = 0f
        repeat(12) { index ->
            val x = if (index % 2 == 0) 0.35f else 0.65f
            result = DiagnosticState.updateStability(x, 0.5f)
        }
        assertTrue("Jitter should reduce the stability score", result < 80f)
    }

    @Test
    fun missingGazeDoesNotCreateAStabilitySample() {
        DiagnosticState.reset()
        repeat(8) { DiagnosticState.updateStability(0.4f, 0.6f) }
        assertEquals(0f, DiagnosticState.updateStability(null, null), 0f)
    }
}
