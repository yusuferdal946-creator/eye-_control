package com.eyecontrol.app

import java.util.ArrayDeque
import kotlin.math.sqrt

data class DiagnosticPoint(val x: Float, val y: Float)

/** Raw per-frame measurements. Coordinates are normalized to the rotated camera frame. */
data class DiagnosticSnapshot(
    val updatedAtMs: Long = 0L,
    val faceDetected: Boolean = false,
    val landmarkCount: Int = 0,
    val imageWidth: Int = 0,
    val imageHeight: Int = 0,
    val leftIrisX: Float? = null,
    val leftIrisY: Float? = null,
    val rightIrisX: Float? = null,
    val rightIrisY: Float? = null,
    val leftGazeX: Float? = null,
    val leftGazeY: Float? = null,
    val leftQuality: Float = 0f,
    val rightGazeX: Float? = null,
    val rightGazeY: Float? = null,
    val rightQuality: Float = 0f,
    val rawGazeX: Float? = null,
    val rawGazeY: Float? = null,
    val rawConfidence: Float = 0f,
    val headYaw: Float? = null,
    val headPitch: Float? = null,
    val headRoll: Float? = null,
    val leftEyeOpening: Float? = null,
    val rightEyeOpening: Float? = null,
    val fps: Float = 0f,
    val latencyMs: Float = 0f,
    val stabilityPercent: Float = 0f,
    val leftOuter: DiagnosticPoint? = null,
    val leftInner: DiagnosticPoint? = null,
    val leftUpper: DiagnosticPoint? = null,
    val leftLower: DiagnosticPoint? = null,
    val rightOuter: DiagnosticPoint? = null,
    val rightInner: DiagnosticPoint? = null,
    val rightUpper: DiagnosticPoint? = null,
    val rightLower: DiagnosticPoint? = null,
    val message: String = "Kamera henüz başlatılmadı."
)

object DiagnosticState {
    @Volatile var snapshot: DiagnosticSnapshot = DiagnosticSnapshot()
        private set

    private val recentGaze = ArrayDeque<Pair<Float, Float>>()

    @Synchronized
    fun publish(value: DiagnosticSnapshot) {
        snapshot = value
    }

    @Synchronized
    fun updateStability(x: Float?, y: Float?): Float {
        if (x == null || y == null || !x.isFinite() || !y.isFinite()) {
            recentGaze.clear()
            return 0f
        }
        recentGaze.addLast(x to y)
        while (recentGaze.size > 24) recentGaze.removeFirst()
        if (recentGaze.size < 5) return 0f
        val meanX = recentGaze.map { it.first }.average()
        val meanY = recentGaze.map { it.second }.average()
        val varianceX = recentGaze.map { (it.first - meanX) * (it.first - meanX) }.average()
        val varianceY = recentGaze.map { (it.second - meanY) * (it.second - meanY) }.average()
        val jitter = sqrt((varianceX + varianceY).toFloat())
        // A relative 0-100 stability indicator, not a clinical or calibrated accuracy score.
        return (100f * (1f - jitter * 4f)).coerceIn(0f, 100f)
    }

    @Synchronized
    fun reset(message: String = "Kamera başlatılıyor.") {
        recentGaze.clear()
        snapshot = DiagnosticSnapshot(message = message)
    }
}
