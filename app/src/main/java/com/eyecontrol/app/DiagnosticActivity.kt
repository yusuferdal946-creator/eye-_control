package com.eyecontrol.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/** Live diagnostic screen for raw camera/iris measurements. It does not run calibration or show a cursor. */
class DiagnosticActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var values: TextView
    private lateinit var status: TextView
    private val refreshTask = object : Runnable {
        override fun run() {
            renderSnapshot()
            handler.postDelayed(this, 250L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        DiagnosticState.reset()
        ensureCameraAndStart()
    }

    private fun buildUi() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(24))
            setBackgroundColor(0xFF101820.toInt())
        }
        val title = TextView(this).apply {
            text = "HAM GÖZ KOORDİNATI ANALİZİ"
            textSize = 21f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
        }
        status = TextView(this).apply {
            textSize = 15f
            setTextColor(0xFF55D6BE.toInt())
            setPadding(0, dp(14), 0, dp(12))
        }
        values = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFFE2E8F0.toInt())
            typeface = android.graphics.Typeface.MONOSPACE
            setPadding(0, dp(8), 0, dp(16))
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
        content.addView(values)
        content.addView(restart)
        content.addView(stop)
        content.addView(close)
        setContentView(ScrollView(this).apply { addView(content) })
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
        fun n(value: Float?) = value?.let { "%.4f".format(it) } ?: "—"
        values.text = buildString {
            appendLine("YÜZ / KAMERA")
            appendLine("Yüz: ${if (s.faceDetected) "BULUNDU" else "BULUNAMADI"}")
            appendLine("Landmark sayısı: ${s.landmarkCount}")
            appendLine("Görüntü: ${s.imageWidth} × ${s.imageHeight}")
            appendLine("FPS: %.1f".format(s.fps))
            appendLine("İşleme süresi: %.1f ms".format(s.latencyMs))
            appendLine()
            appendLine("SOL GÖZ")
            appendLine("İris kamera X/Y: ${n(s.leftIrisX)} / ${n(s.leftIrisY)}")
            appendLine("Göz içi X/Y: ${n(s.leftGazeX)} / ${n(s.leftGazeY)}")
            appendLine("Ölçüm kalitesi: %.3f".format(s.leftQuality))
            appendLine()
            appendLine("SAĞ GÖZ")
            appendLine("İris kamera X/Y: ${n(s.rightIrisX)} / ${n(s.rightIrisY)}")
            appendLine("Göz içi X/Y: ${n(s.rightGazeX)} / ${n(s.rightGazeY)}")
            appendLine("Ölçüm kalitesi: %.3f".format(s.rightQuality))
            appendLine()
            appendLine("BİRLEŞİK HAM BAKIŞ")
            appendLine("X/Y: ${n(s.rawGazeX)} / ${n(s.rawGazeY)}")
            appendLine("Güven: %.3f".format(s.rawConfidence))
            appendLine()
            appendLine("BAŞ POZU TAHMİNİ")
            appendLine("Yaw: ${n(s.headYaw)}")
            appendLine("Pitch: ${n(s.headPitch)}")
            appendLine()
            append("Not: Bu değerler ekran koordinatı değildir. Kalibrasyon bu ekranda çalıştırılmaz.")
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

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object { private const val CAMERA_REQUEST = 8104 }
}
