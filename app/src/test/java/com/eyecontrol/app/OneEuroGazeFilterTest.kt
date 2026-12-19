package com.eyecontrol.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class OneEuroGazeFilterTest {
    @Test fun stableSignalIsSmoothed() {
        val filter = OneEuroGazeFilter()
        assertEquals(0.5f, filter.filter(0.5f, 1000L, 1f, 0.28f)!!, 0.0001f)
        val next = filter.filter(0.8f, 1033L, 1f, 0.28f)!!
        assertTrue(next > 0.5f && next < 0.8f)
    }

    @Test fun fasterMovementGetsMoreResponsive() {
        val lessResponsive = OneEuroGazeFilter()
        val moreResponsive = OneEuroGazeFilter()
        lessResponsive.filter(0.5f, 1000L, 1f, 0.1f)
        moreResponsive.filter(0.5f, 1000L, 1f, 0.9f)
        val slowResult = lessResponsive.filter(0.8f, 1033L, 1f, 0.1f)!!
        val fastResult = moreResponsive.filter(0.8f, 1033L, 1f, 0.9f)!!
        assertTrue(fastResult > slowResult)
    }

    @Test fun lowConfidenceIsSmoothedMoreStrongly() {
        val high = OneEuroGazeFilter()
        val low = OneEuroGazeFilter()
        high.filter(0.5f, 1000L, 1f, 0.28f)
        low.filter(0.5f, 1000L, 0.2f, 0.28f)
        val highResult = high.filter(0.8f, 1033L, 1f, 0.28f)!!
        val lowResult = low.filter(0.8f, 1033L, 0.2f, 0.28f)!!
        assert(lowResult < highResult)
    }

    @Test fun clearResetsPreviousSignal() {
        val filter = OneEuroGazeFilter()
        filter.filter(0.1f, 1000L, 1f, 0.28f)
        filter.clear()
        assertEquals(0.9f, filter.filter(0.9f, 1000L, 1f, 0.28f)!!, 0.0001f)
    }

    @Test fun invalidValuesAreRejected() {
        val filter = OneEuroGazeFilter()
        assertNull(filter.filter(Float.NaN, 1000L, 1f, 0.28f))
    }
}
