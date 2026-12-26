package com.eyecontrol.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UncalibratedGazeMapperTest {
    @Test fun centerOfEyeRangeMapsToCenterOfScreen() {
        val mapped = UncalibratedGazeMapper.map(0.5f, 0.5f)!!
        assertEquals(0.5f, mapped.first, 0.0001f)
        assertEquals(0.5f, mapped.second, 0.0001f)
    }

    @Test fun movementIsNotCompressedTowardScreenCenter() {
        val left = UncalibratedGazeMapper.map(0.3f, 0.5f)!!
        val right = UncalibratedGazeMapper.map(0.7f, 0.5f)!!
        assertEquals(0.23f, left.first, 0.001f)
        assertEquals(0.77f, right.first, 0.001f)
        assert(left.first < 0.5f)
        assert(right.first > 0.5f)
    }

    @Test fun mappedCoordinatesStayInsideSafeScreenBounds() {
        val low = UncalibratedGazeMapper.map(0f, 0f)!!
        val high = UncalibratedGazeMapper.map(1f, 1f)!!
        assertEquals(0.015f, low.first, 0.0001f)
        assertEquals(0.015f, low.second, 0.0001f)
        assertEquals(0.985f, high.first, 0.0001f)
        assertEquals(0.985f, high.second, 0.0001f)
    }

    @Test fun invalidCoordinatesAreRejected() {
        assertNull(UncalibratedGazeMapper.map(Float.NaN, 0.5f))
        assertNull(UncalibratedGazeMapper.map(0.5f, Float.POSITIVE_INFINITY))
        assertNull(UncalibratedGazeMapper.map(-0.1f, 0.5f))
        assertNull(UncalibratedGazeMapper.map(0.5f, 1.1f))
    }
}
