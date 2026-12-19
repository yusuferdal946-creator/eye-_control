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

    @Test fun degenerateGazeRangeIsRejected() {
        val samples = (0 until 9).map { index ->
            CalibrationSample(0.4f, index / 10f, (index % 3) / 2f, index / 8f)
        }
        assertNull(CalibrationSolver.fit(samples))
    }

    @Test fun invalidSamplesAreRejected() {
        val coords = listOf(0.12f, 0.50f, 0.88f)
        val samples = buildList {
            for (y in coords) for (x in coords) add(CalibrationSample(x, y, x, y))
        }.toMutableList()
        samples[0] = CalibrationSample(Float.NaN, 0.1f, 0.1f, 0.1f)
        assertNull(CalibrationSolver.fit(samples))
        samples[0] = CalibrationSample(1.2f, 0.1f, 0.1f, 0.1f)
        assertNull(CalibrationSolver.fit(samples))
    }

    @Test fun oneNoisyCalibrationCaptureDoesNotInvalidateTheWholeGrid() {
        val coords = listOf(0.12f, 0.50f, 0.88f)
        val samples = buildList {
            for (y in coords) for (x in coords) {
                add(CalibrationSample(x, y, x, y))
            }
        }.toMutableList()
        // Simulate one brief iris-landmark jump while capturing a corner.
        samples[0] = samples[0].copy(gazeX = 0.30f, gazeY = 0.28f)
        val model = CalibrationSolver.fit(samples)
        assert(model != null)
        val center = model!!.map(0.50f, 0.50f)
        assertEquals(0.50f, center.first, 0.12f)
        assertEquals(0.50f, center.second, 0.12f)
    }

    @Test fun calibrationLearnsHeadYawAndPitchCompensation() {
        val samples = buildList {
            val xs = listOf(0.12f, 0.38f, 0.62f, 0.88f)
            val ys = listOf(0.15f, 0.50f, 0.85f)
            var index = 0
            for (y in ys) for (x in xs) {
                val yaw = if (index % 2 == 0) -0.22f else 0.22f
                val pitch = if ((index / 2) % 2 == 0) -0.16f else 0.16f
                val targetX = (x + yaw * 0.12f).coerceIn(0f, 1f)
                val targetY = (y + pitch * 0.10f).coerceIn(0f, 1f)
                add(CalibrationSample(x, y, targetX, targetY, yaw, pitch))
                index++
            }
        }
        val model = CalibrationSolver.fit(samples)!!
        val neutral = model.map(0.50f, 0.50f, 0f, 0f)
        val turned = model.map(0.50f, 0.50f, 0.22f, 0.16f)
        assertEquals(0.50f, neutral.first, 0.06f)
        assertEquals(0.50f, neutral.second, 0.06f)
        assert(turned.first > neutral.first)
        assert(turned.second > neutral.second)
    }

    @Test fun normalizedQuadraticFeaturesMapCurvedCalibration() {
        val coords = listOf(0.12f, 0.50f, 0.88f)
        val samples = buildList {
            for (y in coords) for (x in coords) {
                val tx = (0.08f + 0.84f * x + 0.04f * y * (1f - y)).coerceIn(0f, 1f)
                val ty = (0.06f + 0.86f * y + 0.03f * x * (1f - x)).coerceIn(0f, 1f)
                add(CalibrationSample(x, y, tx, ty))
            }
        }
        val predicted = CalibrationSolver.fit(samples)!!.map(0.5f, 0.5f)
        assertEquals(0.51f, predicted.first, 0.04f)
        assertEquals(0.4975f, predicted.second, 0.04f)
    }
}
