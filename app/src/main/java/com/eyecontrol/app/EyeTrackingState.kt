package com.eyecontrol.app

import android.content.Context
import android.graphics.PointF

object EyeTrackingState {
    @Volatile var rawGaze: PointF? = null
    @Volatile var screenPoint: PointF = PointF(0.5f, 0.5f)
    @Volatile var faceDetected: Boolean = false
    @Volatile var lastError: String? = null
    @Volatile var calibrated: Boolean = false
        private set

    private val recent = ArrayDeque<PointF>()
    private val samples = mutableListOf<CalibrationSample>()
    private var coefficients: CalibrationCoefficients? = null
    @Volatile private var smoothing = 0.28f
    @Volatile private var smoothedX = 0.5f
    @Volatile private var smoothedY = 0.5f
    private const val PREFS = "eye_control_private"
    private const val MAX_RECENT = 45

    @Synchronized fun initialize(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        smoothing = prefs.getFloat("smoothing", 0.28f).coerceIn(0.08f, 0.9f)
        if (prefs.getBoolean("calibrated", false)) {
            val x = DoubleArray(6) { prefs.getFloat("x_$it", 0f).toDouble() }
            val y = DoubleArray(6) { prefs.getFloat("y_$it", 0f).toDouble() }
            coefficients = CalibrationCoefficients(x, y)
            calibrated = true
        }
    }

    @Synchronized fun setSmoothing(value: Float) { smoothing = value.coerceIn(0.08f, 0.9f) }
    @Synchronized fun getSmoothing(): Float = smoothing

    @Synchronized fun update(rawX: Float, rawY: Float) {
        if (!rawX.isFinite() || !rawY.isFinite()) return
        val x = rawX.coerceIn(0f, 1f)
        val y = rawY.coerceIn(0f, 1f)
        rawGaze = PointF(x, y)
        recent.addLast(PointF(x, y))
        while (recent.size > MAX_RECENT) recent.removeFirst()
        val mapped = coefficients?.map(x, y)
            ?: ((0.5f + (x - 0.5f) * 0.65f) to (0.5f + (y - 0.5f) * 0.65f))
        val targetX = mapped.first.coerceIn(0.015f, 0.985f)
        val targetY = mapped.second.coerceIn(0.015f, 0.985f)
        smoothedX += (targetX - smoothedX) * smoothing
        smoothedY += (targetY - smoothedY) * smoothing
        screenPoint = PointF(smoothedX, smoothedY)
        faceDetected = true
        lastError = null
    }

    @Synchronized fun recentAverage(minSamples: Int = 8): PointF? {
        if (recent.size < minSamples) return null
        val values = recent.takeLast(minOf(24, recent.size))
        return PointF(values.map { it.x }.average().toFloat(), values.map { it.y }.average().toFloat())
    }

    @Synchronized fun resetCalibration(context: Context? = null) {
        samples.clear()
        recent.clear()
        coefficients = null
        calibrated = false
        context?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putBoolean("calibrated", false)?.apply()
    }

    @Synchronized fun addCalibrationPoint(targetX: Float, targetY: Float): Boolean {
        val gaze = recentAverage() ?: return false
        samples.add(CalibrationSample(gaze.x, gaze.y, targetX, targetY))
        if (samples.size >= 9) {
            val fit = CalibrationSolver.fit(samples) ?: return false
            coefficients = fit
            calibrated = true
        }
        return true
    }

    @Synchronized fun saveCalibration(context: Context) {
        val model = coefficients ?: return
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("calibrated", calibrated)
            .putFloat("smoothing", smoothing)
        for (i in 0 until 6) {
            editor.putFloat("x_$i", model.x[i].toFloat())
            editor.putFloat("y_$i", model.y[i].toFloat())
        }
        editor.apply()
    }

    @Synchronized fun calibrationCount() = samples.size
}