package com.eyecontrol.app

import android.content.Context
import android.graphics.PointF

/** Thread-safe gaze state shared by the camera analyzer, calibration UI and overlay. */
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
    private val recent = ArrayDeque<PointF>()
    private val temporalFilter = GazeTemporalFilter()
    private val oneEuroX = OneEuroGazeFilter()
    private val oneEuroY = OneEuroGazeFilter()
    private val samples = mutableListOf<CalibrationSample>()
    private var coefficients: CalibrationCoefficients? = null
    @Volatile private var smoothing = 0.28f
    @Volatile private var smoothedX = 0.5f
    @Volatile private var smoothedY = 0.5f
    private const val PREFS = "eye_control_private"
    private const val CALIBRATION_VERSION = 2
    private const val MAX_RECENT = 45
    private const val STABILITY_WINDOW = 30
    private const val MIN_STABILITY_SAMPLES = 18
    private const val MAX_AXIS_VARIANCE = 0.0036f

    @Synchronized fun initialize(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        smoothing = prefs.getFloat("smoothing", 0.28f).coerceIn(0.08f, 0.9f)
        // 0.4.0 uses normalized polynomial features; legacy coefficients use a different basis.
        val compatibleCalibration = prefs.getInt("calibration_version", 0) == CALIBRATION_VERSION
        if (compatibleCalibration && prefs.getBoolean("calibrated", false)) {
            val x = DoubleArray(6) { prefs.getFloat("x_$it", 0f).toDouble() }
            val y = DoubleArray(6) { prefs.getFloat("y_$it", 0f).toDouble() }
            coefficients = CalibrationCoefficients(x, y)
            calibrated = true
        } else {
            coefficients = null
            calibrated = false
            prefs.edit().putBoolean("calibrated", false)
                .putInt("calibration_version", CALIBRATION_VERSION).apply()
        }
    }

    @Synchronized fun setSmoothing(value: Float) { smoothing = value.coerceIn(0.08f, 0.9f) }
    @Synchronized fun getSmoothing(): Float = smoothing

    @Synchronized fun update(rawX: Float, rawY: Float, confidence: Float = 1f) {
        if (!rawX.isFinite() || !rawY.isFinite() || !confidence.isFinite() || confidence < 0.16f) return
        gazeConfidence = confidence.coerceIn(0f, 1f)
        val filtered = temporalFilter.filter(rawX.coerceIn(0f, 1f), rawY.coerceIn(0f, 1f), confidence) ?: return
        val timestamp = System.nanoTime() / 1_000_000L
        val x = oneEuroX.filter(filtered.x, timestamp, filtered.confidence, smoothing) ?: return
        val y = oneEuroY.filter(filtered.y, timestamp, filtered.confidence, smoothing) ?: return
        gazeConfidence = filtered.confidence
        rawGaze = PointF(x, y)
        recent.addLast(PointF(x, y))
        while (recent.size > MAX_RECENT) recent.removeFirst()
        val mapped = coefficients?.map(x, y)
            ?: ((0.5f + (x - 0.5f) * 0.65f) to (0.5f + (y - 0.5f) * 0.65f))
        val targetX = mapped.first.coerceIn(0.015f, 0.985f)
        val targetY = mapped.second.coerceIn(0.015f, 0.985f)
        // Lower-confidence frames move the cursor more cautiously; reliable
        // frames retain the configured responsiveness.
        // One Euro filtering already adapts smoothing to gaze velocity and confidence.
        // Avoid stacking a second heavy low-pass filter, which would make the cursor lag.
        smoothedX = targetX
        smoothedY = targetY
        screenPoint = PointF(smoothedX, smoothedY)
        faceDetected = true
    }

    /** Discard all frames from the previous calibration target. */
    @Synchronized fun beginCalibrationPoint() { recent.clear(); temporalFilter.clear(); oneEuroX.clear(); oneEuroY.clear() }
    @Synchronized fun isGazeStable(): Boolean = stableAverage() != null

    @Synchronized private fun stableAverage(): PointF? {
        lastCalibrationFailure = null
        if (recent.size < MIN_STABILITY_SAMPLES) {
            lastCalibrationFailure = "Yeterli göz karesi alınamadı. Kameraya bakıp biraz daha bekle."
            return null
        }
        val values = recent.takeLast(minOf(STABILITY_WINDOW, recent.size))
        // Iris landmarks occasionally jump at extreme gaze angles. Use the
        // coordinate-wise median to reject isolated landmark spikes.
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
        return PointF(meanX, meanY)
    }

    @Synchronized fun resetCalibration(context: Context? = null) {
        samples.clear()
        recent.clear()
        temporalFilter.clear()
        oneEuroX.clear()
        oneEuroY.clear()
        coefficients = null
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
        samples.add(CalibrationSample(gaze.x, gaze.y, targetX, targetY))
        if (samples.size >= 9) {
            val fit = CalibrationSolver.fit(samples)
            if (fit != null) {
                coefficients = fit
                calibrated = true
            } else if (samples.size < 12) {
                // Keep valid captures and gather more geometry instead of
                // trapping the user on point 9 because one sample was noisy.
                lastCalibrationFailure = "Ölçüm modeli henüz oturmadı. Ek kalibrasyon noktalarına devam et."
            } else if (coefficients != null) {
                // Preserve the last valid fit if an additional point is noisy.
                lastCalibrationFailure = "Son ek nokta tutarsızdı; önceki güvenilir kalibrasyon korundu."
            } else {
                samples.removeAt(samples.lastIndex)
                lastCalibrationFailure = "12 nokta sonunda güvenilir model oluşmadı. Kalibrasyonu yeniden dene."
                return false
            }
        }
        return true
    }

    @Synchronized fun saveCalibration(context: Context) {
        val model = coefficients ?: return
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("calibrated", calibrated)
            .putInt("calibration_version", CALIBRATION_VERSION)
            .putFloat("smoothing", smoothing)
        for (i in 0 until 6) {
            editor.putFloat("x_$i", model.x[i].toFloat())
            editor.putFloat("y_$i", model.y[i].toFloat())
        }
        editor.apply()
    }

    @Synchronized fun calibrationCount() = samples.size
}
