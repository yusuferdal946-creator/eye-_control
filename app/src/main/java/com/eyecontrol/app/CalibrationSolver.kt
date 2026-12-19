package com.eyecontrol.app

import kotlin.math.abs

data class CalibrationSample(val gazeX: Float, val gazeY: Float, val targetX: Float, val targetY: Float)

data class CalibrationCoefficients(val x: DoubleArray, val y: DoubleArray) {
    fun map(gazeX: Float, gazeY: Float): Pair<Float, Float> {
        val f = doubleArrayOf(1.0, gazeX.toDouble(), gazeY.toDouble(),
            (gazeX * gazeX).toDouble(), (gazeY * gazeY).toDouble(), (gazeX * gazeY).toDouble())
        return evaluate(x, f) to evaluate(y, f)
    }

    private fun evaluate(coefficients: DoubleArray, features: DoubleArray): Float =
        (0 until 6).sumOf { coefficients[it] * features[it] }.toFloat()
}

object CalibrationSolver {
    fun fit(samples: List<CalibrationSample>): CalibrationCoefficients? {
        if (samples.size < 9) return null
        val matrix = Array(6) { DoubleArray(6) }
        val bx = DoubleArray(6)
        val by = DoubleArray(6)
        for (sample in samples) {
            val f = doubleArrayOf(1.0, sample.gazeX.toDouble(), sample.gazeY.toDouble(),
                (sample.gazeX * sample.gazeX).toDouble(),
                (sample.gazeY * sample.gazeY).toDouble(),
                (sample.gazeX * sample.gazeY).toDouble())
            for (r in 0 until 6) {
                bx[r] += f[r] * sample.targetX
                by[r] += f[r] * sample.targetY
                for (c in 0 until 6) matrix[r][c] += f[r] * f[c]
            }
        }
        for (i in 0 until 6) matrix[i][i] += 1e-4
        val x = solve(matrix, bx) ?: return null
        val y = solve(matrix, by) ?: return null
        return CalibrationCoefficients(x, y)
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
        return DoubleArray(n) { a[it][n] }
    }
}