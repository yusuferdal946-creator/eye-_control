package com.eyecontrol.app

import kotlin.math.abs
import kotlin.math.sqrt

data class CalibrationSample(
    val gazeX: Float, val gazeY: Float, val targetX: Float, val targetY: Float,
    val headYaw: Float = 0f, val headPitch: Float = 0f
)

data class CalibrationCoefficients(val x: DoubleArray, val y: DoubleArray) {
    fun map(gazeX: Float, gazeY: Float, headYaw: Float = 0f, headPitch: Float = 0f): Pair<Float, Float> {
        val f = features(gazeX.toDouble(), gazeY.toDouble(), headYaw.toDouble(), headPitch.toDouble())
        return evaluate(x, f) to evaluate(y, f)
    }
    private fun evaluate(coefficients: DoubleArray, values: DoubleArray): Float =
        (0 until 8).sumOf { coefficients[it] * values[it] }.toFloat()

    companion object {
        internal fun features(x: Double, y: Double, yaw: Double = 0.0, pitch: Double = 0.0) =
            doubleArrayOf(
                1.0, (x - 0.5) * 2.0, (y - 0.5) * 2.0,
                ((x - 0.5) * 2.0).let { it * it },
                ((y - 0.5) * 2.0).let { it * it },
                ((x - 0.5) * 2.0) * ((y - 0.5) * 2.0),
                yaw.coerceIn(-1.5, 1.5) * 2.0,
                pitch.coerceIn(-1.5, 1.5) * 2.0
            )
    }
}

/** Robust eye-to-screen fit. Head yaw/pitch are learned as additional features when enough captures exist. */
object CalibrationSolver {
    private const val RIDGE = 1e-3
    private const val MAX_QUADRATIC_RMS_ERROR = 0.20
    private const val MAX_AFFINE_RMS_ERROR = 0.30
    private const val ROBUST_ITERATIONS = 5

    /** Combines independently calibrated eye predictions using the same rule in tracking and validation. */
    fun combineBinocularMappings(
        left: Pair<Float, Float>,
        right: Pair<Float, Float>,
        leftQuality: Float,
        rightQuality: Float
    ): Pair<Float, Float> {
        val lq = leftQuality.coerceAtLeast(0f)
        val rq = rightQuality.coerceAtLeast(0f)
        val total = (lq + rq).coerceAtLeast(1e-4f)
        val averageX = (left.first * lq + right.first * rq) / total
        val averageY = (left.second * lq + right.second * rq) / total
        val disagreement = sqrt(
            (left.first - right.first) * (left.first - right.first) +
                (left.second - right.second) * (left.second - right.second)
        )
        val dominantWeight = ((disagreement - 0.10f) / 0.42f).coerceIn(0f, 0.78f)
        val stronger = if (lq >= rq) left else right
        return (
            averageX * (1f - dominantWeight) + stronger.first * dominantWeight
        ) to (
            averageY * (1f - dominantWeight) + stronger.second * dominantWeight
        )
    }

    fun fit(samples: List<CalibrationSample>): CalibrationCoefficients? {
        if (samples.size < 9) return null
        if (samples.any {
            !it.gazeX.isFinite() || !it.gazeY.isFinite() ||
                !it.targetX.isFinite() || !it.targetY.isFinite() ||
                !it.headYaw.isFinite() || !it.headPitch.isFinite() ||
                it.gazeX !in 0f..1f || it.gazeY !in 0f..1f ||
                it.targetX !in 0f..1f || it.targetY !in 0f..1f
        }) return null
        val rangeX = samples.maxOf { it.gazeX } - samples.minOf { it.gazeX }
        val rangeY = samples.maxOf { it.gazeY } - samples.minOf { it.gazeY }
        if (rangeX < 0.025f || rangeY < 0.025f) return null

        val yawRange = samples.maxOf { it.headYaw } - samples.minOf { it.headYaw }
        val pitchRange = samples.maxOf { it.headPitch } - samples.minOf { it.headPitch }
        // Do not fit head-motion coefficients when the calibration did not
        // actually sample enough head movement. Otherwise ridge regularization
        // can hide an under-constrained model and produce unstable extrapolation.
        if (samples.size >= 12 && yawRange >= 0.035f && pitchRange >= 0.035f &&
            hasBalancedHeadPoseCoverage(samples)) {
            fitRobust(samples, 8, MAX_QUADRATIC_RMS_ERROR)?.let { return it }
        }
        return fitRobust(samples, 6, MAX_QUADRATIC_RMS_ERROR)
            ?: fitRobust(samples, 3, MAX_AFFINE_RMS_ERROR)
    }

    /**
     * Head-pose coefficients need repeated observations in both directions.
     * Four cardinal captures provide only one observation per sign and make
     * the 8-feature regression under-constrained, so fall back to gaze-only.
     */
    private fun hasBalancedHeadPoseCoverage(samples: List<CalibrationSample>): Boolean {
        fun median(values: List<Float>): Float {
            val sorted = values.sorted()
            val middle = sorted.size / 2
            return if (sorted.size % 2 == 0) {
                (sorted[middle - 1] + sorted[middle]) / 2f
            } else sorted[middle]
        }
        val neutralYaw = median(samples.map { it.headYaw })
        val neutralPitch = median(samples.map { it.headPitch })
        val threshold = 0.035f
        val yawPositive = samples.count { it.headYaw - neutralYaw >= threshold }
        val yawNegative = samples.count { neutralYaw - it.headYaw >= threshold }
        val pitchPositive = samples.count { it.headPitch - neutralPitch >= threshold }
        val pitchNegative = samples.count { neutralPitch - it.headPitch >= threshold }
        val poseDiverse = samples.count {
            kotlin.math.abs(it.headYaw - neutralYaw) >= threshold ||
                kotlin.math.abs(it.headPitch - neutralPitch) >= threshold
        }
        return poseDiverse >= 8 && yawPositive >= 2 && yawNegative >= 2 &&
            pitchPositive >= 2 && pitchNegative >= 2
    }

    private fun fitRobust(samples: List<CalibrationSample>, featureCount: Int, maxRmsError: Double): CalibrationCoefficients? {
        val weights = DoubleArray(samples.size) { 1.0 }
        var model: CalibrationCoefficients? = null
        repeat(ROBUST_ITERATIONS) {
            model = solveWeighted(samples, weights, featureCount) ?: return null
            val residuals = samples.map { sample ->
                val predicted = model!!.map(sample.gazeX, sample.gazeY, sample.headYaw, sample.headPitch)
                val dx = (predicted.first - sample.targetX).toDouble()
                val dy = (predicted.second - sample.targetY).toDouble()
                sqrt(dx * dx + dy * dy)
            }
            val sorted = residuals.sorted()
            val median = if (sorted.size % 2 == 0) (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) * 0.5 else sorted[sorted.size / 2]
            val huberLimit = 1.5 * maxOf(0.012, median * 1.4826)
            for (i in residuals.indices) {
                val error = residuals[i]
                weights[i] = if (error <= huberLimit || error <= 1e-9) 1.0 else (huberLimit / error).coerceIn(0.02, 1.0)
            }
        }
        val finalModel = solveWeighted(samples, weights, featureCount) ?: model ?: return null
        val residuals = samples.map { sample ->
            val predicted = finalModel.map(sample.gazeX, sample.gazeY, sample.headYaw, sample.headPitch)
            val dx = (predicted.first - sample.targetX).toDouble()
            val dy = (predicted.second - sample.targetY).toDouble()
            sqrt(dx * dx + dy * dy)
        }
        val inlierLimit = maxOf(0.075, residuals.sorted()[residuals.size / 2] * 3.0)
        if (residuals.count { it <= inlierLimit } < maxOf(7, (samples.size * 0.70).toInt())) return null
        val weightedSquaredError = residuals.indices.sumOf { i -> weights[i] * residuals[i] * residuals[i] }
        val weightedRms = sqrt(weightedSquaredError / weights.sum().coerceAtLeast(1e-9))
        if (!weightedRms.isFinite() || weightedRms > maxRmsError) return null
        return finalModel
    }

    private fun solveWeighted(samples: List<CalibrationSample>, weights: DoubleArray, featureCount: Int): CalibrationCoefficients? {
        val matrix = Array(featureCount) { DoubleArray(featureCount) }
        val bx = DoubleArray(featureCount)
        val by = DoubleArray(featureCount)
        for (index in samples.indices) {
            val sample = samples[index]
            val weight = weights[index]
            val f = CalibrationCoefficients.features(sample.gazeX.toDouble(), sample.gazeY.toDouble(), sample.headYaw.toDouble(), sample.headPitch.toDouble())
            for (r in 0 until featureCount) {
                bx[r] += weight * f[r] * sample.targetX
                by[r] += weight * f[r] * sample.targetY
                for (c in 0 until featureCount) matrix[r][c] += weight * f[r] * f[c]
            }
        }
        for (i in 0 until featureCount) matrix[i][i] += RIDGE
        val shortX = solve(matrix, bx) ?: return null
        val shortY = solve(matrix, by) ?: return null
        return CalibrationCoefficients(DoubleArray(8) { if (it < featureCount) shortX[it] else 0.0 }, DoubleArray(8) { if (it < featureCount) shortY[it] else 0.0 })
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
