package com.eyecontrol.app

import android.content.Context
import android.graphics.PointF

/** Thread-safe gaze state, per-eye calibration and pose-conditioned mapping. */
object EyeTrackingState {
    @Volatile var rawGaze: PointF? = null
    @Volatile var screenPoint: PointF = PointF(0.5f, 0.5f)
    @Volatile var faceDetected: Boolean = false
    @Volatile var gazeConfidence: Float = 0f
    @Volatile var lastError: String? = null
    @Volatile var lastCalibrationFailure: String? = null
        private set
    @Volatile var calibrated: Boolean = false
        private set

    private data class RecentGaze(
        val x: Float, val y: Float,
        val leftX: Float, val leftY: Float, val leftQ: Float,
        val rightX: Float, val rightY: Float, val rightQ: Float,
        val yaw: Float, val pitch: Float
    )
    private data class StableGaze(
        val leftX: Float, val leftY: Float, val rightX: Float, val rightY: Float,
        val yaw: Float, val pitch: Float, val leftQ: Float, val rightQ: Float
    )

    private val recent = ArrayDeque<RecentGaze>()
    private val fusedTemporal = GazeTemporalFilter(3)
    private val leftTemporal = GazeTemporalFilter(3)
    private val rightTemporal = GazeTemporalFilter(3)
    private val oneEuroX = OneEuroGazeFilter()
    private val oneEuroY = OneEuroGazeFilter()
    // Each eye gets its own adaptive filter. Filtering only the binocular
    // average left the actual per-eye calibration inputs comparatively noisy.
    private val leftOneEuroX = OneEuroGazeFilter()
    private val leftOneEuroY = OneEuroGazeFilter()
    private val rightOneEuroX = OneEuroGazeFilter()
    private val rightOneEuroY = OneEuroGazeFilter()
    private val leftSamples = mutableListOf<CalibrationSample>()
    private val rightSamples = mutableListOf<CalibrationSample>()
    private var leftCoefficients: CalibrationCoefficients? = null
    private var rightCoefficients: CalibrationCoefficients? = null
    @Volatile private var smoothing = 0.28f
    private var smoothedX = 0.5f
    private var smoothedY = 0.5f

    private const val PREFS = "eye_control_private"
    private const val CALIBRATION_VERSION = 4
    private const val MAX_RECENT = 45
    private const val STABILITY_WINDOW = 30
    private const val MIN_STABILITY_SAMPLES = 18
    private const val MAX_AXIS_VARIANCE = 0.0036f

    @Synchronized fun initialize(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        smoothing = prefs.getFloat("smoothing", 0.28f).coerceIn(0.08f, 0.9f)
        if (prefs.getInt("calibration_version", 0) == CALIBRATION_VERSION &&
            prefs.getBoolean("calibrated", false)) {
            val lx = DoubleArray(8) { prefs.getFloat("left_x_$it", 0f).toDouble() }
            val ly = DoubleArray(8) { prefs.getFloat("left_y_$it", 0f).toDouble() }
            val rx = DoubleArray(8) { prefs.getFloat("right_x_$it", 0f).toDouble() }
            val ry = DoubleArray(8) { prefs.getFloat("right_y_$it", 0f).toDouble() }
            leftCoefficients = CalibrationCoefficients(lx, ly)
            rightCoefficients = CalibrationCoefficients(rx, ry)
            calibrated = true
        } else {
            leftCoefficients = null
            rightCoefficients = null
            calibrated = false
            prefs.edit().putBoolean("calibrated", false)
                .putInt("calibration_version", CALIBRATION_VERSION).apply()
        }
    }

    @Synchronized fun setSmoothing(value: Float) { smoothing = value.coerceIn(0.08f, 0.9f) }
    @Synchronized fun getSmoothing(): Float = smoothing

    /** Compatibility entry point for callers that only have a binocular estimate. */
    @Synchronized fun update(rawX: Float, rawY: Float, confidence: Float = 1f) {
        val estimate = GazeEstimate(rawX, rawY, confidence, rawX, rawY, confidence, rawX, rawY, confidence)
        update(estimate, null, 1f)
    }

    @Synchronized fun update(estimate: GazeEstimate, pose: FacePose?, poseConfidence: Float = 1f) {
        val confidence = estimate.confidence * poseConfidence
        if (!confidence.isFinite() || confidence < 0.16f) return
        val timestamp = System.nanoTime() / 1_000_000L
        val leftMedian = if (estimate.leftConfidence >= 0.16f) {
            leftTemporal.filter(estimate.leftX, estimate.leftY, estimate.leftConfidence * poseConfidence)
        } else null
        val rightMedian = if (estimate.rightConfidence >= 0.16f) {
            rightTemporal.filter(estimate.rightX, estimate.rightY, estimate.rightConfidence * poseConfidence)
        } else null
        val fused = fusedTemporal.filter(estimate.x, estimate.y, confidence) ?: return
        val x = oneEuroX.filter(fused.x, timestamp, fused.confidence, smoothing) ?: return
        val y = oneEuroY.filter(fused.y, timestamp, fused.confidence, smoothing) ?: return
        val left = leftMedian?.let {
            val lx = leftOneEuroX.filter(it.x, timestamp, it.confidence, smoothing)
            val ly = leftOneEuroY.filter(it.y, timestamp, it.confidence, smoothing)
            if (lx != null && ly != null) FilteredGaze(lx, ly, it.confidence) else null
        }
        val right = rightMedian?.let {
            val rx = rightOneEuroX.filter(it.x, timestamp, it.confidence, smoothing)
            val ry = rightOneEuroY.filter(it.y, timestamp, it.confidence, smoothing)
            if (rx != null && ry != null) FilteredGaze(rx, ry, it.confidence) else null
        }
        gazeConfidence = fused.confidence
        rawGaze = PointF(x, y)

        val leftX = left?.x ?: x
        val leftY = left?.y ?: y
        val rightX = right?.x ?: x
        val rightY = right?.y ?: y
        val leftQ = if (left == null) 0f else estimate.leftConfidence * poseConfidence
        val rightQ = if (right == null) 0f else estimate.rightConfidence * poseConfidence
        val yaw = pose?.yaw ?: 0f
        val pitch = pose?.pitch ?: 0f
        recent.addLast(RecentGaze(x, y, leftX, leftY, leftQ, rightX, rightY, rightQ, yaw, pitch))
        while (recent.size > MAX_RECENT) recent.removeFirst()

        val leftMapped = if (leftQ > 0f) leftCoefficients?.map(leftX, leftY, yaw, pitch) else null
        val rightMapped = if (rightQ > 0f) rightCoefficients?.map(rightX, rightY, yaw, pitch) else null
        val mapped = when {
            leftMapped != null && rightMapped != null ->
                CalibrationSolver.combineBinocularMappings(leftMapped, rightMapped, leftQ, rightQ)
            leftMapped != null -> leftMapped
            rightMapped != null -> rightMapped
            else -> 0.5f + (x - 0.5f) * 0.65f to 0.5f + (y - 0.5f) * 0.65f
        }
        smoothedX = mapped.first.coerceIn(0.015f, 0.985f)
        smoothedY = mapped.second.coerceIn(0.015f, 0.985f)
        screenPoint = PointF(smoothedX, smoothedY)
        faceDetected = true
    }

    @Synchronized fun beginCalibrationPoint() {
        recent.clear()
        fusedTemporal.clear()
        leftTemporal.clear()
        rightTemporal.clear()
        oneEuroX.clear()
        oneEuroY.clear()
        leftOneEuroX.clear()
        leftOneEuroY.clear()
        rightOneEuroX.clear()
        rightOneEuroY.clear()
    }

    @Synchronized fun isGazeStable(): Boolean = stableAverage() != null

    @Synchronized private fun stableAverage(): StableGaze? {
        lastCalibrationFailure = null
        if (recent.size < MIN_STABILITY_SAMPLES) {
            lastCalibrationFailure = "Yeterli göz karesi alınamadı. Kameraya bakıp biraz daha bekle."
            return null
        }
        val values = recent.takeLast(minOf(STABILITY_WINDOW, recent.size))
        fun median(input: List<Float>): Float {
            val sorted = input.sorted()
            val middle = sorted.size / 2
            return if (sorted.size % 2 == 0) (sorted[middle - 1] + sorted[middle]) / 2f else sorted[middle]
        }
        val medianX = median(values.map { it.x })
        val medianY = median(values.map { it.y })
        val inliers = values.filter {
            kotlin.math.abs(it.x - medianX) <= 0.09f && kotlin.math.abs(it.y - medianY) <= 0.09f
        }
        if (inliers.size < maxOf(MIN_STABILITY_SAMPLES, (values.size * 0.65f).toInt())) {
            lastCalibrationFailure = "Bakış ölçümü kararsız. Telefonu sabit tutup sarı hedefe bak."
            return null
        }
        val meanX = inliers.map { it.x }.average().toFloat()
        val meanY = inliers.map { it.y }.average().toFloat()
        val varianceX = inliers.map { (it.x - meanX) * (it.x - meanX) }.average().toFloat()
        val varianceY = inliers.map { (it.y - meanY) * (it.y - meanY) }.average().toFloat()
        if (varianceX > MAX_AXIS_VARIANCE || varianceY > MAX_AXIS_VARIANCE) {
            lastCalibrationFailure = "Bakışın hâlâ hareket ediyor. Hedefe sabit bakıp tekrar dene."
            return null
        }
        val left = inliers.filter { it.leftQ >= 0.16f }
        val right = inliers.filter { it.rightQ >= 0.16f }
        if (left.size < MIN_STABILITY_SAMPLES || right.size < MIN_STABILITY_SAMPLES) {
            lastCalibrationFailure = "İki göz de net algılanamıyor. Gözlük yansımasını azaltıp tekrar dene."
            return null
        }
        return StableGaze(
            left.map { it.leftX }.average().toFloat(),
            left.map { it.leftY }.average().toFloat(),
            right.map { it.rightX }.average().toFloat(),
            right.map { it.rightY }.average().toFloat(),
            inliers.map { it.yaw }.average().toFloat(),
            inliers.map { it.pitch }.average().toFloat(),
            left.map { it.leftQ }.average().toFloat(),
            right.map { it.rightQ }.average().toFloat()
        )
    }

    @Synchronized fun resetCalibration(context: Context? = null) {
        leftSamples.clear()
        rightSamples.clear()
        recent.clear()
        fusedTemporal.clear()
        leftTemporal.clear()
        rightTemporal.clear()
        oneEuroX.clear()
        oneEuroY.clear()
        leftOneEuroX.clear()
        leftOneEuroY.clear()
        rightOneEuroX.clear()
        rightOneEuroY.clear()
        leftCoefficients = null
        rightCoefficients = null
        calibrated = false
        smoothedX = 0.5f
        smoothedY = 0.5f
        screenPoint = PointF(0.5f, 0.5f)
        context?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()
            ?.putBoolean("calibrated", false)?.apply()
    }

    @Synchronized fun addCalibrationPoint(targetX: Float, targetY: Float): Boolean {
        val gaze = stableAverage() ?: return false
        if (!targetX.isFinite() || !targetY.isFinite()) {
            lastCalibrationFailure = "Kalibrasyon hedefinin ekran koordinatı geçersiz."
            return false
        }
        leftSamples.add(CalibrationSample(gaze.leftX, gaze.leftY, targetX, targetY, gaze.yaw, gaze.pitch))
        rightSamples.add(CalibrationSample(gaze.rightX, gaze.rightY, targetX, targetY, gaze.yaw, gaze.pitch))
        if (leftSamples.size >= 9) {
            val leftFit = CalibrationSolver.fit(leftSamples)
            val rightFit = CalibrationSolver.fit(rightSamples)
            if (leftFit != null && rightFit != null) {
                leftCoefficients = leftFit
                rightCoefficients = rightFit
                calibrated = true
            } else if (leftSamples.size < 12) {
                lastCalibrationFailure = "İki gözün modeli henüz oturmadı. Ek kalibrasyon noktalarına devam et."
            } else if (leftCoefficients != null && rightCoefficients != null) {
                lastCalibrationFailure = "Son ek nokta tutarsızdı; önceki güvenilir kalibrasyon korundu."
            } else {
                leftSamples.removeAt(leftSamples.lastIndex)
                rightSamples.removeAt(rightSamples.lastIndex)
                lastCalibrationFailure = "12 nokta sonunda iki göz için güvenilir model oluşmadı. Kalibrasyonu yeniden dene."
                return false
            }
        }
        return true
    }

    @Synchronized fun saveCalibration(context: Context) {
        val left = leftCoefficients ?: return
        val right = rightCoefficients ?: return
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("calibrated", calibrated)
            .putInt("calibration_version", CALIBRATION_VERSION)
            .putFloat("smoothing", smoothing)
        for (i in 0 until 8) {
            editor.putFloat("left_x_$i", left.x[i].toFloat())
            editor.putFloat("left_y_$i", left.y[i].toFloat())
            editor.putFloat("right_x_$i", right.x[i].toFloat())
            editor.putFloat("right_y_$i", right.y[i].toFloat())
        }
        editor.apply()
    }

    private val validationErrors = mutableListOf<Float>()
    private val validationLeftSamples = mutableListOf<CalibrationSample>()
    private val validationRightSamples = mutableListOf<CalibrationSample>()

    @Synchronized fun resetValidation() {
        validationErrors.clear()
        validationLeftSamples.clear()
        validationRightSamples.clear()
    }

    /** Returns normalized screen-diagonal error for a stable, independent validation target. */
    @Synchronized fun recordValidationPoint(targetX: Float, targetY: Float): Float? {
        if (!calibrated || !targetX.isFinite() || !targetY.isFinite()) return null
        val gaze = stableAverage() ?: return null
        // Validate the stable eye samples through the fitted model itself.
        // screenPoint is a continuously updated, smoothed cursor and may belong
        // to a later camera frame than the stable sample window.
        val leftModel = leftCoefficients ?: return null
        val rightModel = rightCoefficients ?: return null
        val leftMapped = leftModel.map(gaze.leftX, gaze.leftY, gaze.yaw, gaze.pitch)
        val rightMapped = rightModel.map(gaze.rightX, gaze.rightY, gaze.yaw, gaze.pitch)
        val predicted = CalibrationSolver.combineBinocularMappings(
            leftMapped, rightMapped, gaze.leftQ, gaze.rightQ
        )
        val dx = predicted.first - targetX
        val dy = predicted.second - targetY
        val error = kotlin.math.sqrt(dx * dx + dy * dy)
        if (!error.isFinite()) return null
        validationErrors.add(error)
        validationLeftSamples.add(
            CalibrationSample(gaze.leftX, gaze.leftY, targetX, targetY, gaze.yaw, gaze.pitch)
        )
        validationRightSamples.add(
            CalibrationSample(gaze.rightX, gaze.rightY, targetX, targetY, gaze.yaw, gaze.pitch)
        )
        return error
    }

    /**
     * Uses the five independent validation captures only when leave-one-out
     * error improves. Each held-out point is predicted by a model that was not
     * trained on that point, preventing simple in-sample overfitting.
     */
    @Synchronized fun refineCalibrationFromValidation(): Boolean {
        if (validationLeftSamples.size < 5 || validationRightSamples.size < 5) return false
        val oldLeft = leftCoefficients ?: return false
        val oldRight = rightCoefficients ?: return false

        fun heldOutError(
            base: List<CalibrationSample>,
            validation: List<CalibrationSample>
        ): Double? {
            var total = 0.0
            for (heldOutIndex in validation.indices) {
                val training = base + validation.filterIndexed { index, _ -> index != heldOutIndex }
                val model = CalibrationSolver.fit(training) ?: return null
                val sample = validation[heldOutIndex]
                val predicted = model.map(sample.gazeX, sample.gazeY, sample.headYaw, sample.headPitch)
                val dx = (predicted.first - sample.targetX).toDouble()
                val dy = (predicted.second - sample.targetY).toDouble()
                total += kotlin.math.sqrt(dx * dx + dy * dy)
            }
            return total / validation.size
        }

        fun baselineError(model: CalibrationCoefficients, validation: List<CalibrationSample>): Double =
            validation.map { sample ->
                val predicted = model.map(sample.gazeX, sample.gazeY, sample.headYaw, sample.headPitch)
                val dx = (predicted.first - sample.targetX).toDouble()
                val dy = (predicted.second - sample.targetY).toDouble()
                kotlin.math.sqrt(dx * dx + dy * dy)
            }.average()

        val leftBaseline = baselineError(oldLeft, validationLeftSamples)
        val rightBaseline = baselineError(oldRight, validationRightSamples)
        val leftCrossValidated = heldOutError(leftSamples, validationLeftSamples) ?: return false
        val rightCrossValidated = heldOutError(rightSamples, validationRightSamples) ?: return false
        val baseline = leftBaseline + rightBaseline
        val crossValidated = leftCrossValidated + rightCrossValidated
        if (crossValidated >= baseline * 0.97) return false

        val refinedLeft = CalibrationSolver.fit(leftSamples + validationLeftSamples) ?: return false
        val refinedRight = CalibrationSolver.fit(rightSamples + validationRightSamples) ?: return false
        leftSamples.addAll(validationLeftSamples)
        rightSamples.addAll(validationRightSamples)
        leftCoefficients = refinedLeft
        rightCoefficients = refinedRight
        calibrated = true
        return true
    }

    @Synchronized fun averageValidationError(): Float? =
        validationErrors.takeIf { it.isNotEmpty() }?.average()?.toFloat()

    @Synchronized fun maximumValidationError(): Float? = validationErrors.maxOrNull()

    /** Five-point validation is only called successful when both average and worst-point errors are acceptable. */
    @Synchronized fun isValidationAccurate(
        maxAverageError: Float = 0.12f,
        maxSinglePointError: Float = 0.22f
    ): Boolean {
        val average = averageValidationError() ?: return false
        val maximum = maximumValidationError() ?: return false
        return average <= maxAverageError && maximum <= maxSinglePointError
    }

    @Synchronized fun calibrationCount() = leftSamples.size
}
