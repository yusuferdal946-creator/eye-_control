package com.eyecontrol.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalibrationSolverTest {
    @Test fun binocularMappingUsesQualityWeightedAverageWhenEyesAgree() {
        val mapped = CalibrationSolver.combineBinocularMappings(
            0.40f to 0.60f, 0.42f to 0.58f, 0.8f, 0.4f
        )
        assertEquals(0.4067f, mapped.first, 0.002f)
        assertEquals(0.5933f, mapped.second, 0.002f)
    }

    @Test fun binocularMappingTrustsClearerEyeWhenPredictionsDisagree() {
        val left = 0.20f to 0.30f
        val right = 0.80f to 0.70f
        val mapped = CalibrationSolver.combineBinocularMappings(left, right, 0.9f, 0.2f)
        assert(mapped.first < 0.5f)
        assert(mapped.second < 0.5f)
    }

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
        val xs = listOf(0.12f, 0.38f, 0.62f, 0.88f)
        val ys = listOf(0.15f, 0.50f, 0.85f)
        val yaws = listOf(-0.22f, 0.18f, 0.05f, -0.12f, 0.16f, -0.08f, 0.21f, -0.17f, -0.04f, 0.13f, -0.19f, 0.09f)
        val pitches = listOf(0.14f, -0.10f, 0.20f, -0.16f, -0.04f, 0.18f, -0.20f, 0.08f, 0.12f, -0.14f, 0.03f, -0.06f)
        val samples = buildList {
            var index = 0
            for (y in ys) for (x in xs) {
                val yaw = yaws[index]
                val pitch = pitches[index]
                add(CalibrationSample(x, y, x + yaw * 0.12f, y + pitch * 0.10f, yaw, pitch))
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

    @Test fun headMotionTermsAreNotInventedWhenCalibrationHasNoPoseVariation() {
        val xs = listOf(0.12f, 0.38f, 0.62f, 0.88f)
        val ys = listOf(0.15f, 0.50f, 0.85f)
        val samples = buildList {
            for (y in ys) for (x in xs) add(CalibrationSample(x, y, x, y, 0.1f, -0.08f))
        }
        val model = CalibrationSolver.fit(samples)!!
        val neutral = model.map(0.5f, 0.5f, 0.1f, -0.08f)
        val unsupportedPose = model.map(0.5f, 0.5f, 0.8f, 0.7f)
        assertEquals(neutral.first, unsupportedPose.first, 0.001f)
        assertEquals(neutral.second, unsupportedPose.second, 0.001f)
    }

    @Test fun fourCardinalHeadPoseCapturesDoNotEnablePoseRegression() {
        val xs = listOf(0.12f, 0.38f, 0.62f, 0.88f)
        val ys = listOf(0.15f, 0.50f, 0.85f)
        val samples = buildList {
            for (y in ys) for (x in xs) add(CalibrationSample(x, y, x, y))
            add(CalibrationSample(0.5f, 0.5f, 0.5f, 0.5f, -0.20f, 0f))
            add(CalibrationSample(0.5f, 0.5f, 0.5f, 0.5f, 0.20f, 0f))
            add(CalibrationSample(0.5f, 0.5f, 0.5f, 0.5f, 0f, -0.20f))
            add(CalibrationSample(0.5f, 0.5f, 0.5f, 0.5f, 0f, 0.20f))
        }
        val model = CalibrationSolver.fit(samples)!!
        assertEquals(0.0, model.x[6], 1e-9)
        assertEquals(0.0, model.y[7], 1e-9)
    }

    @Test fun eightBalancedHeadPoseCapturesCanEnablePoseRegression() {
        val xs = listOf(0.12f, 0.38f, 0.62f, 0.88f)
        val ys = listOf(0.15f, 0.50f, 0.85f)
        val samples = buildList {
            for (y in ys) for (x in xs) add(CalibrationSample(x, y, x, y))
            repeat(2) {
                add(CalibrationSample(0.5f, 0.5f, 0.476f, 0.5f, -0.20f, 0f))
                add(CalibrationSample(0.5f, 0.5f, 0.524f, 0.5f, 0.20f, 0f))
                add(CalibrationSample(0.5f, 0.5f, 0.5f, 0.48f, 0f, -0.20f))
                add(CalibrationSample(0.5f, 0.5f, 0.5f, 0.52f, 0f, 0.20f))
            }
        }
        val model = CalibrationSolver.fit(samples)!!
        assert(kotlin.math.abs(model.x[6]) > 0.01)
        assert(kotlin.math.abs(model.y[7]) > 0.01)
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
