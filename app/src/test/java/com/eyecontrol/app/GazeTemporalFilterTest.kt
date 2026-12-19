package com.eyecontrol.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GazeTemporalFilterTest {
    @Test fun isolatedLandmarkOutlierIsSuppressed() {
        val filter = GazeTemporalFilter()
        repeat(4) { filter.filter(0.5f, 0.5f, 0.9f) }
        val result = filter.filter(0.98f, 0.05f, 0.9f)!!
        assertEquals(0.5f, result.x, 0.001f)
        assertEquals(0.5f, result.y, 0.001f)
    }

    @Test fun sustainedEyeMovementPassesThroughMedianWindow() {
        val filter = GazeTemporalFilter()
        repeat(5) { filter.filter(0.2f, 0.3f, 0.9f) }
        var result: FilteredGaze? = null
        repeat(5) { result = filter.filter(0.8f, 0.7f, 0.9f) }
        assertEquals(0.8f, result!!.x, 0.001f)
        assertEquals(0.7f, result!!.y, 0.001f)
    }

    @Test fun invalidOrLowConfidenceSamplesAreIgnored() {
        val filter = GazeTemporalFilter()
        assertNull(filter.filter(Float.NaN, 0.5f, 1f))
        assertNull(filter.filter(0.5f, 0.5f, 0.1f))
        assertEquals(0.4f, filter.filter(0.4f, 0.6f, 0.9f)!!.x, 0.001f)
    }

    @Test fun calibrationCanClearOldTargetHistory() {
        val filter = GazeTemporalFilter()
        repeat(5) { filter.filter(0.1f, 0.1f, 0.9f) }
        filter.clear()
        val result = filter.filter(0.9f, 0.9f, 0.9f)!!
        assertEquals(0.9f, result.x, 0.001f)
        assertEquals(0.9f, result.y, 0.001f)
    }
}
