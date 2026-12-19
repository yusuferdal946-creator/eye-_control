package com.eyecontrol.app

import kotlin.math.abs
import kotlin.math.sqrt

data class CalibrationSample(val gazeX: Float, val gazeY: Float, val targetX: Float, val targetY: Float)

data class CalibrationCoefficients(val x: DoubleArray, val y: DoubleArray) {
    fun map(gazeX: Float, gazeY: Float): Pair<Float, Float> {
        val f = features(gazeX.toDouble(), gazeY.toDouble())
        return evaluate(x, f) to evaluate(y, f)
    }
    private fun evaluate(coefficients: DoubleArray, values: DoubleArray): Float =
        (0 until 6).sumOf { coefficients[it] * values[it] }
            .toFloat()

    companion object {
        internal fun features(x: Double, y: Double) = doubleArrayOf(
            1.0, (x - 0.5) * 2.0, (y - 0.5) * 2.0,
            ((x - 0.5) * 2.0).let { it * it },
            ((y - 0.5) * 2.0).let { it * it },
            ((x - 0.5) * 2.0) * ((y - 0.5) * 2.0)
        )
    }
}

object CalibrationSolver {
    private const val RIDGE = 1e-3
    private const val MAX_QUADRATIC_RMS_ERROR = 0.20
    private const val MAX_AFFINE_RMS_ERROR = 0.30

    fun fit(samples: List<CalibrationSample>): CalibrationCoefficients? {
        if (samples.size < 9) return null
        if (samples.any {
                !it.gazeX.isFinite() || !it.gazeY.isFinite() ||
                    !it.targetX.isFinite() || !it.targetY.isFinite() ||
                    it.gazeX !in 0f..1f || it.gazeY !in 0f..1f ||
                    it.targetX !in 0f..1f || it.targetY !in 0f..1f
            }) return null
        val rangeX = samples.maxOf { it.gazeX } - samples.minOf { it.gazeX }
        val rangeY = samples.maxOf { it.gazeY } - samples.minOf { it.gazeY }
        if (rangeX < 0.025f || rangeY < 0.025f) return null

        // Prefer the six-feature quadratic mapping, but do not strand the user
        // on point 9 when noisy camera samples make that model unstable.
        return fitWithFeatureCount(samples, 6, MAX_QUADRATIC_RMS_ERROR)
            ?: fitWithFeatureCount(samples, 3, MAX_AFFINE_RMS_ERROR)
    }

    private fun fitWithFeatureCount(
        samples: List<CalibrationSample>,
        featureCount: Int,
        maxRmsError: Double
    ): CalibrationCoefficients? {
        val matrix = Array(featureCount) { DoubleArray(featureCount) }
        val bx = DoubleArray(featureCount)
        val by = DoubleArray(featureCount)
        for (sample in samples) {
            val f = CalibrationCoefficients.features(sample.gazeX.toDouble(), sample.gazeY.toDouble())
            for (r in 0 until featureCount) {
                bx[r] += f[r] * sample.targetX
                by[r] += f[r] * sample.targetY
                for (c in 0 until featureCount) matrix[r][c] += f[r] * f[c]
            }
        }
        for (i in 0 until featureCount) matrix[i][i] += RIDGE
        val shortX = solve(matrix, bx) ?: return null
        val shortY = solve(matrix, by) ?: return null
        val x = DoubleArray(6) { if (it < featureCount) shortX[it] else 0.0 }
        val y = DoubleArray(6) { if (it < featureCount) shortY[it] else 0.0 }
        val model = CalibrationCoefficients(x, y)
        val squaredError = samples.sumOf { sample ->
            val predicted = model.map(sample.gazeX, sample.gazeY)
            val dx = predicted.first - sample.targetX
            val dy = predicted.second - sample.targetY
            (dx * dx + dy * dy).toDouble()
        }
        val rms = sqrt(squaredError / samples.size)
        if (!rms.isFinite() || rms > maxRmsError) return null
        return model
    }

    private fun solve(source: Array<DoubleArray>, target: DoubleArray): DoubleArray? {
        val n = target.size
        val a = Array(n) { r -> DoubleArray(n + 1) { c -> if (c == n) target[r] else source[r][c] } }
        for (col in 0 until n) {
            var pivot = col
            for (r in col + 1 until n) if (abs(a[r][col]) > abs(a[pivot][col])) pivot = r
            if (abs(a[pivot][col]) < 1e-10) return null
            val temp = a[col]; a[col] = a[pivot]; a[pivot] = temp
            val divisor = a[col][col]
            for (c in col until n + 1) a[col][c] /= divisor
            for (r in 0 until n) {
                if (r == col) continue
                val factor = a[r][col]
                for (c in col until n + 1) a[r][c] -= factor * a[col][c]
            }
        }
        return DoubleArray(n) { a[it][n] }.takeIf { values -> values.all { it.isFinite() } }
    }
}
