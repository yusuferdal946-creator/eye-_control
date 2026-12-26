package com.eyecontrol.app

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/** Live camera diagnostics with user-triggered still-image sharing. */
class DiagnosticActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var values: TextView
    private lateinit var status: TextView
    private lateinit var previewView: PreviewView
    private lateinit var landmarkOverlay: DiagnosticOverlayView

    private val refreshTask = object : Runnable {
        override fun run() {
            renderSnapshot()
            handler.postDelayed(this, 120L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        EyeTrackingService.diagnosticPreviewSurfaceProvider = previewView.surfaceProvider
        DiagnosticState.reset()
        ensureCameraAndStart()
    }

    private fun buildUi() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(20))
            setBackgroundColor(0xFF101820.toInt())
        }
        val title = TextView(this).apply {
            text = "EYE LINK · CANLI KAMERA"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        status = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFF55D6BE.toInt())
            setPadding(0, dp(10), 0, dp(10))
        }

        previewView = PreviewView(this).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            setBackgroundColor(Color.BLACK)
        }
        landmarkOverlay = DiagnosticOverlayView(this)
        val previewFrame = FrameLayout(this).apply {
            addView(previewView, FrameLayout.LayoutParams(-1, -1))
            addView(landmarkOverlay, FrameLayout.LayoutParams(-1, -1))
        }

        values = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFFE2E8F0.toInt())
            typeface = android.graphics.Typeface.MONOSPACE
            setPadding(0, dp(12), 0, dp(12))
        }
        val share = Button(this).apply {
            text = "Anlık görüntüyü ChatGPT ile paylaş"
            setOnClickListener { shareCurrentFrame() }
        }
        val shareInfo = TextView(this).apply {
            text = "Görüntü telefonda kalır. Yalnızca bu düğmeye bastığında paylaşım menüsü açılır; ChatGPT'yi sen seçersin."
            textSize = 12f
            setTextColor(0xFFB8C4CE.toInt())
            setPadding(0, 0, 0, dp(8))
        }
        val restart = Button(this).apply {
            text = "Kamera analizini yeniden başlat"
            setOnClickListener { startDiagnosticService() }
        }
        val stop = Button(this).apply {
            text = "Kamerayı durdur"
            setOnClickListener {
                stopService(Intent(this@DiagnosticActivity, EyeTrackingService::class.java))
                DiagnosticState.reset("Kamera durduruldu.")
                renderSnapshot()
            }
        }
        val close = Button(this).apply {
            text = "Geri dön"
            setOnClickListener { finish() }
        }

        content.addView(title)
        content.addView(status)
        content.addView(previewFrame, LinearLayout.LayoutParams(-1, dp(270)))
        content.addView(values)
        content.addView(share)
        content.addView(shareInfo)
        content.addView(restart)
        content.addView(stop)
        content.addView(close)
        setContentView(ScrollView(this).apply { addView(content) })
    }

    private fun shareCurrentFrame() {
        val bitmap = previewView.bitmap
        if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) {
            status.text = "Henüz kamera karesi alınamadı. Önizleme göründükten sonra tekrar dene."
            Toast.makeText(this, "Kamera görüntüsü henüz hazır değil.", Toast.LENGTH_SHORT).show()
            return
        }

        // Stop the camera before opening another app; the captured bitmap remains available for sharing.
        stopService(Intent(this, EyeTrackingService::class.java))
        DiagnosticState.reset("Görüntü alındı. Kamera paylaşım sırasında kapatıldı.")
        try {
            val directory = File(cacheDir, "eye-link").apply { mkdirs() }
            val imageFile = File(directory, "eye-link-${System.currentTimeMillis()}.jpg")
            FileOutputStream(imageFile).use { output ->
                check(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, output)) {
                    "JPEG görüntüsü oluşturulamadı."
                }
            }
            val imageUri = FileProvider.getUriForFile(
                this,
                "$packageName.fileprovider",
                imageFile
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, imageUri)
                clipData = ClipData.newUri(contentResolver, "EYE LINK kamera görüntüsü", imageUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            status.text = "Görüntü hazır. Paylaşım menüsünden ChatGPT'yi seçebilirsin."
            startActivity(Intent.createChooser(sendIntent, "EYE LINK görüntüsünü paylaş"))
        } catch (error: Exception) {
            status.text = "Görüntü paylaşımı başarısız: ${error.localizedMessage ?: "bilinmeyen hata"}"
        }
    }

    private fun ensureCameraAndStart() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), CAMERA_REQUEST)
        } else startDiagnosticService()
    }

    private fun startDiagnosticService() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ensureCameraAndStart()
            return
        }
        DiagnosticState.reset("Kamera ve yüz modeli başlatılıyor.")
        val intent = Intent(this, EyeTrackingService::class.java)
            .putExtra(EyeTrackingService.EXTRA_DIAGNOSTIC_MODE, true)
        ContextCompat.startForegroundService(this, intent)
    }

    @Deprecated("Deprecated in Android API 33, retained for compatibility with minSdk 26")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_REQUEST) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startDiagnosticService()
            else status.text = "Kamera izni verilmedi. Ölçüm yapılamaz."
        }
    }

    private fun renderSnapshot() {
        if (!::values.isInitialized) return
        val s = DiagnosticState.snapshot
        status.text = s.message
        landmarkOverlay.render(s)
        fun n(value: Float?) = value?.let { "%.4f".format(it) } ?: "—"
        values.text = buildString {
            appendLine("YÜZ / KAMERA")
            appendLine("Yüz: ${if (s.faceDetected) "BULUNDU" else "BULUNAMADI"}")
            appendLine("Landmark sayısı: ${s.landmarkCount}")
            appendLine("Görüntü: ${s.imageWidth} × ${s.imageHeight}")
            appendLine("FPS: %.1f".format(s.fps))
            appendLine("İşleme süresi: %.1f ms".format(s.latencyMs))
            appendLine()
            appendLine("SOL GÖZ  |  kalite: %.3f".format(s.leftQuality))
            appendLine("İris kamera X/Y: ${n(s.leftIrisX)} / ${n(s.leftIrisY)}")
            appendLine("Göz içi X/Y: ${n(s.leftGazeX)} / ${n(s.leftGazeY)}")
            appendLine()
            appendLine("SAĞ GÖZ  |  kalite: %.3f".format(s.rightQuality))
            appendLine("İris kamera X/Y: ${n(s.rightIrisX)} / ${n(s.rightIrisY)}")
            appendLine("Göz içi X/Y: ${n(s.rightGazeX)} / ${n(s.rightGazeY)}")
            appendLine()
            appendLine("HAM BAKIŞ X/Y: ${n(s.rawGazeX)} / ${n(s.rawGazeY)}")
            appendLine("Ölçüm kararlılığı: %.0f / 100".format(s.stabilityPercent))
            appendLine("Göz açıklığı oranı sol/sağ: ${n(s.leftEyeOpening)} / ${n(s.rightEyeOpening)}")
            appendLine("Baş pozu yaw/pitch/roll: ${n(s.headYaw)} / ${n(s.headPitch)} / ${n(s.headRoll)}")
            appendLine()
            append("Not: Açıklık ve kararlılık ölçümleri kalite göstergesidir; tek başına bakış doğruluğu veya ekran koordinatı değildir.")
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(refreshTask)
    }

    override fun onPause() {
        handler.removeCallbacks(refreshTask)
        super.onPause()
    }

    override fun onDestroy() {
        stopService(Intent(this, EyeTrackingService::class.java))
        EyeTrackingService.diagnosticPreviewSurfaceProvider = null
        super.onDestroy()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object { private const val CAMERA_REQUEST = 8104 }
}
