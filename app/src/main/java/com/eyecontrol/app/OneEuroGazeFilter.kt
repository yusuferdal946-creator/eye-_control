package com.eyecontrol.app

import kotlin.math.abs
import kotlin.math.PI

/**
 * Confidence-aware One Euro filter for normalized gaze coordinates.
 *
 * It uses a low cutoff while the gaze is steady to suppress camera/landmark
 * jitter, then raises the cutoff as movement speed increases so intentional
 * eye movement is not hidden behind excessive smoothing.
 */
class OneEuroGazeFilter {
    private var initialized = false
    private var previousValue = 0.5
    private var previousDerivative = 0.0
    private var previousTimestampMs = 0L

    @Synchronized
    fun filter(
        value: Float,
        timestampMs: Long,
        confidence: Float,
        responsiveness: Float
    ): Float? {
        if (!value.isFinite() || !confidence.isFinite() || !responsiveness.isFinite()) return null
        val input = value.coerceIn(0f, 1f).toDouble()
        val quality = confidence.coerceIn(0f, 1f).toDouble()
        val speed = responsiveness.coerceIn(0.08f, 0.9f).toDouble()

        if (!initialized) {
            initialized = true
            previousValue = input
            previousDerivative = 0.0
            previousTimestampMs = timestampMs
            return input.toFloat()
        }

        val dt = (timestampMs - previousTimestampMs) / 1000.0
        if (dt <= 0.0 || !dt.isFinite()) return previousValue.toFloat()

        val derivative = (input - previousValue) / dt
        val derivativeAlpha = alpha(dt, 1.0)
        val filteredDerivative =
            derivativeAlpha * derivative + (1.0 - derivativeAlpha) * previousDerivative

        // Lower confidence means stronger smoothing. Faster intentional movement
        // raises the adaptive cutoff through the derivative term.
        val minCutoff = (0.55 + speed * 2.0) * (0.45 + quality * 0.55)
        val beta = 0.015 + speed * 0.055
        val cutoff = minCutoff + beta * abs(filteredDerivative)
        val valueAlpha = alpha(dt, cutoff)
        val filtered = valueAlpha * input + (1.0 - valueAlpha) * previousValue

        previousValue = filtered
        previousDerivative = filteredDerivative
        previousTimestampMs = timestampMs
        return filtered.toFloat().coerceIn(0f, 1f)
    }

    @Synchronized
    fun clear() {
        initialized = false
        previousValue = 0.5
        previousDerivative = 0.0
        previousTimestampMs = 0L
    }

    private fun alpha(dt: Double, cutoff: Double): Double {
        val safeCutoff = cutoff.coerceAtLeast(0.001)
        val tau = 1.0 / (2.0 * PI * safeCutoff)
        return dt / (dt + tau)
    }
}
