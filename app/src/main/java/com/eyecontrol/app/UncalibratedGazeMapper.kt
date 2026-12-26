package com.eyecontrol.app

/**
 * Relative fallback mapping for users who skip calibration.
 *
 * This is deliberately not presented as pixel-accurate gaze estimation:
 * iris-in-eye coordinates are not a universal screen coordinate system.
 */
internal object UncalibratedGazeMapper {
    private const val CENTER = 0.5f
    private const val HORIZONTAL_GAIN = 1.35f
    private const val VERTICAL_GAIN = 1.45f
    private const val EDGE_MARGIN = 0.015f

    fun map(gazeX: Float, gazeY: Float): Pair<Float, Float>? {
        if (!gazeX.isFinite() || !gazeY.isFinite()) return null
        if (gazeX !in 0f..1f || gazeY !in 0f..1f) return null

        val x = (CENTER + (gazeX - CENTER) * HORIZONTAL_GAIN)
            .coerceIn(EDGE_MARGIN, 1f - EDGE_MARGIN)
        val y = (CENTER + (gazeY - CENTER) * VERTICAL_GAIN)
            .coerceIn(EDGE_MARGIN, 1f - EDGE_MARGIN)
        return x to y
    }
}
