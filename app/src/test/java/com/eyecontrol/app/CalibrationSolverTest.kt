package com.eyecontrol.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalibrationSolverTest {
    @Test fun ninePointGridProducesStableMapping() {
        val coords = listOf(0.12f, 0.50f, 0.88f)
        val samples = buildList {
            for (y in coords) for (x in coords) add(CalibrationSample(x, y, x, y))
        }
        val model = CalibrationSolver.fit(samples)!!
        val center = model.map(0.50f, 0.50f)
        val corner = model.map(0.12f, 0.12f)
        assertEquals(0.50f, center.first, 0.02f)
        assertEquals(0.50f, center.second, 0.02f)
        assertEquals(0.12f, corner.first, 0.03f)
        assertEquals(0.12f, corner.second, 0.03f)
    }

    @Test fun fewerThanNineSamplesAreRejected() {
        val samples = (0 until 8).map {
            CalibrationSample(it / 10f, it / 10f, it / 10f, it / 10f)
        }
        assertNull(CalibrationSolver.fit(samples))
    }
}