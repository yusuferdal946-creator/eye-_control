package com.eyecontrol.app

import kotlin.math.sqrt

data class EyeOpeningMetrics(val apertureRatio: Float, val normalizedOpenness: Float, val isOpen: Boolean)

/** Estimates eyelid aperture relative to eye width using normalized 3D face landmarks. */
object EyeOpeningAnalyzer {
    fun measure(
        outer: GazePoint3D,
        inner: GazePoint3D,
        upper: GazePoint3D,
        lower: GazePoint3D
    ): EyeOpeningMetrics? {
        val points = listOf(outer, inner, upper, lower)
        if (points.any { !it.x.isFinite() || !it.y.isFinite() || !it.z.isFinite() }) return null
        fun distance(a: GazePoint3D, b: GazePoint3D): Float {
            val dx = a.x - b.x
            val dy = a.y - b.y
            val dz = a.z - b.z
            return sqrt(dx * dx + dy * dy + dz * dz)
        }
        val width = distance(outer, inner)
        val aperture = distance(upper, lower)
        if (!width.isFinite() || !aperture.isFinite() || width < 1e-5f) return null
        val ratio = aperture / width
        if (!ratio.isFinite() || ratio !in 0f..1.2f) return null
        return EyeOpeningMetrics(
            apertureRatio = ratio,
            normalizedOpenness = ((ratio - 0.075f) / 0.22f).coerceIn(0f, 1f),
            isOpen = ratio >= 0.075f
        )
    }
}
