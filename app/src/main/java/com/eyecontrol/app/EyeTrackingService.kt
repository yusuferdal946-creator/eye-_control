package com.eyecontrol.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.IBinder
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import java.util.concurrent.Executors

class EyeTrackingService : LifecycleService() {
    private val executor = Executors.newSingleThreadExecutor()
    private var landmarker: FaceLandmarker? = null
    private var overlay: GazeOverlay? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private val headMotionTracker = HeadPoseMotionTracker()
    private var trackingStarted = false
    private var diagnosticMode = false
    private var fpsWindowStartNanos = System.nanoTime()
    private var framesInWindow = 0
    private var currentFps = 0f

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
        } else startForeground(NOTIFICATION_ID, notification)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        super.onStartCommand(intent, flags, startId)
        val requestedDiagnosticMode = intent?.getBooleanExtra(EXTRA_DIAGNOSTIC_MODE, false) == true
        if (trackingStarted && requestedDiagnosticMode != diagnosticMode) {
            cameraProvider?.unbindAll()
            landmarker?.close()
            landmarker = null
            trackingStarted = false
        }
        diagnosticMode = requestedDiagnosticMode
        if (diagnosticMode) {
            overlay?.hide()
            overlay = null
            activeOverlay = null
            DiagnosticState.reset("Ham ölçüm modu: kamera başlatılıyor.")
        } else if (overlay == null && android.provider.Settings.canDrawOverlays(this)) {
            // Wait for the first valid gaze estimate before showing the cursor.
            // This avoids a misleading cursor flash at the screen center on startup.
            overlay = GazeOverlay(this)
            activeOverlay = overlay
        }
        if (!trackingStarted) {
            trackingStarted = true
            startFaceTracking()
        }
        return START_NOT_STICKY
    }

    private fun startFaceTracking() {
        try {
            val options = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("face_landmarker.task").build())
                .setRunningMode(RunningMode.VIDEO)
                .setNumFaces(1)
                .build()
            landmarker = FaceLandmarker.createFromOptions(this, options)
        } catch (e: Exception) {
            val error = "Yüz modeli yüklenemedi: ${e.message ?: "bilinmeyen hata"}"
            if (diagnosticMode) DiagnosticState.reset(error) else EyeTrackingState.lastError = error
            stopSelf()
            return
        }

        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                cameraProvider = provider
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                val preview = if (diagnosticMode) {
                    Preview.Builder().build().also { useCase ->
                        diagnosticPreviewSurfaceProvider?.let { useCase.setSurfaceProvider(it) }
                    }
                } else null
                analysis.setAnalyzer(executor) { image ->
                    try {
                        processFrame(image)
                    } catch (e: Exception) {
                        val error = "Görüntü işlenemedi: ${e.message ?: "bilinmeyen hata"}"
                        if (diagnosticMode) DiagnosticState.reset(error) else EyeTrackingState.lastError = error
                    } finally {
                        image.close()
                    }
                }
                provider.unbindAll()
                if (preview != null) {
                    provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
                } else {
                    provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
                }
            } catch (e: Exception) {
                val error = "Ön kamera açılamadı: ${e.message ?: "bilinmeyen hata"}"
                if (diagnosticMode) DiagnosticState.reset(error) else EyeTrackingState.lastError = error
                stopSelf()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun processFrame(image: ImageProxy) {
        val frameStartNanos = System.nanoTime()
        framesInWindow++
        val fpsElapsed = frameStartNanos - fpsWindowStartNanos
        if (fpsElapsed >= 1_000_000_000L) {
            currentFps = framesInWindow * 1_000_000_000f / fpsElapsed
            framesInWindow = 0
            fpsWindowStartNanos = frameStartNanos
        }
        val bitmap = rgbaToBitmap(image)
        val rotated = if (image.imageInfo.rotationDegrees != 0) {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height,
                Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }, true)
        } else bitmap
        try {
            val result = landmarker?.detectForVideo(
                BitmapImageBuilder(rotated).build(),
                image.imageInfo.timestamp / 1_000_000
            )
            val points = result?.faceLandmarks()?.firstOrNull()
            if (points != null && points.size >= 478) {
                fun p(index: Int) = GazePoint3D(points[index].x(), points[index].y(), points[index].z())
                val left = EyeLandmarks3D(p(468), p(33), p(133), p(159), p(145))
                // The right eye's image-space outer/inner corner order is reversed.
                // Keep both eyes' horizontal axes aligned left-to-right.
                val right = EyeLandmarks3D(p(473), p(362), p(263), p(386), p(374))
                val estimate = GazeEstimator.estimate(left, right)
                val headPose = HeadPoseEstimator.estimate(
                    nose = p(1), forehead = p(10), chin = p(152),
                    leftEye = p(33), rightEye = p(263),
                    leftMouth = p(61), rightMouth = p(291)
                )
                val poseConfidence = headPose?.let { headMotionTracker.confidence(it) } ?: 0.65f
                val leftOpening = EyeOpeningAnalyzer.measure(p(33), p(133), p(159), p(145))
                val rightOpening = EyeOpeningAnalyzer.measure(p(362), p(263), p(386), p(374))
                DiagnosticState.publish(
                    DiagnosticSnapshot(
                        updatedAtMs = System.currentTimeMillis(),
                        faceDetected = true,
                        landmarkCount = points.size,
                        imageWidth = rotated.width,
                        imageHeight = rotated.height,
                        leftIrisX = points[468].x(),
                        leftIrisY = points[468].y(),
                        rightIrisX = points[473].x(),
                        rightIrisY = points[473].y(),
                        leftGazeX = estimate?.leftX,
                        leftGazeY = estimate?.leftY,
                        leftQuality = estimate?.leftConfidence ?: 0f,
                        rightGazeX = estimate?.rightX,
                        rightGazeY = estimate?.rightY,
                        rightQuality = estimate?.rightConfidence ?: 0f,
                        rawGazeX = estimate?.x,
                        rawGazeY = estimate?.y,
                        rawConfidence = estimate?.confidence ?: 0f,
                        headYaw = headPose?.yaw,
                        headPitch = headPose?.pitch,
                        headRoll = headPose?.roll,
                        leftEyeOpening = leftOpening?.apertureRatio,
                        rightEyeOpening = rightOpening?.apertureRatio,
                        fps = currentFps,
                        latencyMs = (System.nanoTime() - frameStartNanos) / 1_000_000f,
                        stabilityPercent = DiagnosticState.updateStability(estimate?.x, estimate?.y),
                        leftOuter = DiagnosticPoint(points[33].x(), points[33].y()),
                        leftInner = DiagnosticPoint(points[133].x(), points[133].y()),
                        leftUpper = DiagnosticPoint(points[159].x(), points[159].y()),
                        leftLower = DiagnosticPoint(points[145].x(), points[145].y()),
                        rightOuter = DiagnosticPoint(points[362].x(), points[362].y()),
                        rightInner = DiagnosticPoint(points[263].x(), points[263].y()),
                        rightUpper = DiagnosticPoint(points[386].x(), points[386].y()),
                        rightLower = DiagnosticPoint(points[374].x(), points[374].y()),
                        message = when {
                            estimate == null -> "Yüz bulundu; iki gözden de geçerli ölçüm alınamadı."
                            (estimate.leftConfidence < 0.30f || estimate.rightConfidence < 0.30f) -> "Göz ölçüm kalitesi düşük. Göz kapağı kapanması veya gözlük yansıması ölçümü etkiliyor olabilir."
                            estimate.leftConfidence <= 0f && estimate.rightConfidence > 0f -> "Sol göz ölçümü alınamadı; sağ göz izleniyor."
                            estimate.rightConfidence <= 0f && estimate.leftConfidence > 0f -> "Sağ göz ölçümü alınamadı; sol göz izleniyor."
                            else -> "Yüz ve iki göz bulundu. Canlı landmark takibi açık."
                        }
                    )
                )
                // Diagnostic mode is read-only: never feed its samples into calibration,
                // smoothing, or the system cursor state.
                if (!diagnosticMode) {
                    val combinedConfidence = (estimate?.confidence ?: 0f) * poseConfidence
                    if (estimate != null && combinedConfidence >= 0.16f) {
                        EyeTrackingState.update(estimate, headPose, poseConfidence)
                        overlay?.show()
                        overlay?.update(EyeTrackingState.screenPoint)
                    } else {
                        // Hide the last cursor position instead of leaving a stale marker.
                        EyeTrackingState.faceDetected = false
                        overlay?.hide()
                    }
                }
            } else {
                // Keep face detection separate from gaze-estimation validity.
                if (!diagnosticMode) {
                    EyeTrackingState.faceDetected = false
                    // The face is gone: remove the cursor until tracking is valid again.
                    overlay?.hide()
                }
                DiagnosticState.publish(
                    DiagnosticSnapshot(
                        updatedAtMs = System.currentTimeMillis(),
                        faceDetected = false,
                        imageWidth = rotated.width,
                        imageHeight = rotated.height,
                        fps = currentFps,
                        latencyMs = (System.nanoTime() - frameStartNanos) / 1_000_000f,
                        stabilityPercent = 0f,
                        message = "Yüz bulunamadı. Telefonu sabitle, yüzünü kameraya dön ve ışığı artır."
                    )
                )
            }
        } finally {
            if (rotated !== bitmap) rotated.recycle()
            bitmap.recycle()
        }
    }

    private fun rgbaToBitmap(image: ImageProxy): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer.duplicate()
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val width = image.width
        val height = image.height
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val rowStart = y * rowStride
            for (x in 0 until width) {
                val index = rowStart + x * pixelStride
                if (index + 3 < bytes.size) {
                    val r = bytes[index].toInt() and 0xFF
                    val g = bytes[index + 1].toInt() and 0xFF
                    val b = bytes[index + 2].toInt() and 0xFF
                    val a = bytes[index + 3].toInt() and 0xFF
                    pixels[y * width + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    private fun eyeRatio(
        points: List<com.google.mediapipe.tasks.components.containers.NormalizedLandmark>,
        iris: Int, outer: Int, inner: Int, upper: Int, lower: Int
    ): Pair<Float, Float> {
        val p = points[iris]
        val a = points[outer]
        val b = points[inner]
        val u = points[upper]
        val l = points[lower]
        val minX = minOf(a.x(), b.x())
        val maxX = maxOf(a.x(), b.x())
        val minY = minOf(u.y(), l.y())
        val maxY = maxOf(u.y(), l.y())
        val x = ((p.x() - minX) / (maxX - minX).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
        val y = ((p.y() - minY) / (maxY - minY).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
        return x to y
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "EYE CONTROL göz takibi", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val stopPending = PendingIntent.getService(this, 1,
            Intent(this, EyeTrackingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val openPending = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("EYE CONTROL açık")
            .setContentText("Ön kamera göz takibi yapıyor. Durdurmak için bildirimi kullan.")
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Takibi durdur", stopPending)
            .build()
    }

    override fun onDestroy() {
        overlay?.hide()
        try { cameraProvider?.unbindAll() } catch (_: Exception) { }
        landmarker?.close()
        executor.shutdown()
        activeOverlay = null
        headMotionTracker.reset()
        EyeTrackingServiceRunning.isRunning = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.eyecontrol.app.STOP_TRACKING"
        const val EXTRA_DIAGNOSTIC_MODE = "com.eyecontrol.app.EXTRA_DIAGNOSTIC_MODE"
        @Volatile var diagnosticPreviewSurfaceProvider: Preview.SurfaceProvider? = null
        private const val CHANNEL_ID = "eye_tracking"
        private const val NOTIFICATION_ID = 7401
        @Volatile private var activeOverlay: GazeOverlay? = null
        fun refreshCursor(context: android.content.Context) { activeOverlay?.refreshAppearance() }
    }
}

object EyeTrackingServiceRunning {
    @Volatile var isRunning = false
}