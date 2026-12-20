package com.eyecontrol.app

/** Raw per-frame measurements. These are camera/eye measurements, not screen coordinates. */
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
    val fps: Float = 0f,
    val latencyMs: Float = 0f,
    val message: String = "Kamera henüz başlatılmadı."
)

object DiagnosticState {
    @Volatile var snapshot: DiagnosticSnapshot = DiagnosticSnapshot()
        private set

    fun publish(value: DiagnosticSnapshot) {
        snapshot = value
    }

    fun reset(message: String = "Kamera başlatılıyor.") {
        snapshot = DiagnosticSnapshot(message = message)
    }
}
