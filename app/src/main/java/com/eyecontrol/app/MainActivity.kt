package com.eyecontrol.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    private lateinit var status: TextView
    private lateinit var calibrationButton: Button
    private lateinit var trackingButton: Button
    private lateinit var colorButton: Button
    private lateinit var target: View
    private lateinit var rootFrame: FrameLayout
    private var tracking = false
    private var calibrating = false
    private var calibrationIndex = 0
    private var validating = false
    private var validationIndex = 0
    private val validationTargets = listOf(
        0.50f to 0.50f, 0.18f to 0.22f, 0.82f to 0.22f,
        0.18f to 0.78f, 0.82f to 0.78f
    )
    private val targets = listOf(
        0.14f to 0.18f, 0.38f to 0.18f, 0.62f to 0.18f, 0.86f to 0.18f,
        0.14f to 0.50f, 0.38f to 0.50f, 0.62f to 0.50f, 0.86f to 0.50f,
        0.14f to 0.82f, 0.38f to 0.82f, 0.62f to 0.82f, 0.86f to 0.82f,
        0.50f to 0.50f, 0.50f to 0.50f, 0.50f to 0.50f, 0.50f to 0.50f,
        0.50f to 0.50f, 0.50f to 0.50f, 0.50f to 0.50f, 0.50f to 0.50f
    )

    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) requestOverlayPermission()
        else status.text = "Göz takibi için kamera izni gerekli."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        EyeTrackingState.initialize(this)
        buildUi()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun buildUi() {
        rootFrame = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF0B1220.toInt(), 0xFF111D30.toInt(), 0xFF101820.toInt())
            )
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(28))
        }
        fun card(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(0xFF19283A.toInt())
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), 0xFF2B4058.toInt())
            }
        }
        fun label(textValue: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                text = textValue
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
        fun actionButton(button: Button, primary: Boolean = false) {
            button.isAllCaps = false
            button.textSize = 14f
            button.setTextColor(Color.WHITE)
            button.minHeight = dp(50)
            button.background = GradientDrawable().apply {
                setColor(if (primary) 0xFF087F8C.toInt() else 0xFF263B52.toInt())
                cornerRadius = dp(14).toFloat()
                if (primary) setStroke(dp(1), 0xFF28C6C9.toInt())
            }
            button.setPadding(dp(14), dp(8), dp(14), dp(8))
        }

        content.addView(label("EYE CONTROL", 26f, Color.WHITE, true))
        content.addView(label("Akıllı bakış takibi", 14f, 0xFF83B8C9.toInt()).apply {
            setPadding(0, dp(3), 0, dp(16))
        })

        val statusCard = card()
        statusCard.addView(label("SİSTEM DURUMU", 11f, 0xFF83B8C9.toInt(), true))
        status = label(
            "Hazır. Kalibrasyonsuz yaklaşık takip yapabilir veya doğruluğu artırmak için kalibrasyon kullanabilirsin.",
            14f, 0xFFE6F0F7.toInt()
        ).apply { setPadding(0, dp(8), 0, 0) }
        statusCard.addView(status)
        content.addView(statusCard)

        val info = label(
            "Yüz, iki iris, göz açıklığı ve baş hareketi telefonda analiz edilir. Kalibrasyonsuz mod yaklaşık sonuç verir; kişisel ekran eşlemesi için kalibrasyon daha güvenilirdir.",
            13f, 0xFFB6C6D6.toInt()
        ).apply { setPadding(dp(2), dp(12), dp(2), dp(14)) }
        content.addView(info)

        val trackingCard = card()
        trackingCard.addView(label("TAKİP", 12f, 0xFF83B8C9.toInt(), true))
        calibrationButton = Button(this).apply {
            text = "İsteğe bağlı kalibrasyon · 20 adım"
            actionButton(this)
            setOnClickListener { beginCalibration() }
        }
        trackingButton = Button(this).apply {
            text = "Kalibrasyonsuz takibi başlat"
            actionButton(this, true)
            setOnClickListener { toggleTracking() }
        }
        val diagnosticButton = Button(this).apply {
            text = "Canlı kamera ve göz analizi"
            actionButton(this)
            setOnClickListener { startActivity(Intent(this@MainActivity, DiagnosticActivity::class.java)) }
        }
        val stopButton = Button(this).apply {
            text = "Takibi tamamen durdur"
            actionButton(this)
            setOnClickListener { stopTracking() }
        }
        trackingCard.addView(calibrationButton)
        trackingCard.addView(trackingButton)
        trackingCard.addView(diagnosticButton)
        trackingCard.addView(stopButton)
        content.addView(trackingCard)

        val settingsCard = card().apply {
            setPadding(dp(16), dp(14), dp(16), dp(12))
        }
        settingsCard.addView(label("İMLEÇ AYARLARI", 12f, 0xFF83B8C9.toInt(), true))
        val sizeLabel = label("İmleç boyutu", 13f, Color.WHITE).apply { setPadding(0, dp(12), 0, 0) }
        settingsCard.addView(sizeLabel)
        val sizeSeek = SeekBar(this).apply {
            max = 38
            progress = CursorConfig.size(this@MainActivity) - 14
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    CursorConfig.saveSize(this@MainActivity, progress + 14)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) { EyeTrackingService.refreshCursor(this@MainActivity) }
            })
        }
        settingsCard.addView(sizeSeek)
        colorButton = Button(this).apply {
            text = "İmleç rengini değiştir"
            actionButton(this)
            setOnClickListener {
                val color = CursorConfig.nextColor(this@MainActivity)
                setTextColor(color)
                EyeTrackingService.refreshCursor(this@MainActivity)
            }
        }
        settingsCard.addView(colorButton)
        settingsCard.addView(label("Hareket yumuşatma", 13f, Color.WHITE).apply {
            setPadding(0, dp(10), 0, 0)
        })
        val smoothingSeek = SeekBar(this).apply {
            max = 82
            progress = ((EyeTrackingState.getSmoothing() - 0.08f) * 100f).toInt().coerceIn(0, 82)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = 0.08f + progress / 100f
                    EyeTrackingState.setSmoothing(value)
                    getSharedPreferences("eye_control_private", MODE_PRIVATE).edit().putFloat("smoothing", value).apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        settingsCard.addView(smoothingSeek)
        content.addView(settingsCard)

        val footer = label("Görüntü analizi cihazda yapılır. Görüntü paylaşımı yalnızca sen başlattığında gerçekleşir.", 11f, 0xFF8497AA.toInt())
        footer.setPadding(dp(2), dp(14), dp(2), 0)
        content.addView(footer)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        }
        target = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFFFFD54F.toInt())
                setStroke(dp(3), Color.WHITE)
            }
            visibility = View.GONE
            elevation = dp(20).toFloat()
        }
        rootFrame.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        rootFrame.addView(target, FrameLayout.LayoutParams(dp(30), dp(30)))
        setContentView(rootFrame)
    }

    private fun beginCalibration() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            cameraPermission.launch(Manifest.permission.CAMERA)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            requestOverlayPermission()
            status.text = "Kalibrasyon için diğer uygulamaların üzerinde gösterme iznini açıp geri dön."
            return
        }
        EyeTrackingState.resetCalibration(this)
        if (!EyeTrackingServiceRunning.isRunning) startTrackingService()
        tracking = true
        trackingButton.text = "Takibi durdur"
        calibrationIndex = 0
        calibrating = true
        target.visibility = View.VISIBLE
        placeTarget()
        calibrationButton.text = "Bu noktayı kaydet (1/20)"
        calibrationButton.setOnClickListener { captureCalibrationPoint() }
        status.text = "İlk 12 hedefte gözlerinle noktayı takip et. Son 8 adımda gözlerini merkezde tutup başını hafifçe hareket ettireceksin."
    }

    private fun placeTarget() {
        if (!calibrating || calibrationIndex !in targets.indices) return
        if (calibrationIndex >= 12) {
            val prompts = listOf(
                "Gözlerini merkezdeki hedefte tut ve başını hafifçe sola çevir.",
                "Gözlerini merkezdeki hedefte tut ve başını hafifçe sağa çevir.",
                "Gözlerini merkezdeki hedefte tut ve başını hafifçe yukarı eğ.",
                "Gözlerini merkezdeki hedefte tut ve başını hafifçe aşağı eğ.",
                "Gözlerini merkezde tutarak başını tekrar hafifçe sola çevir.",
                "Gözlerini merkezde tutarak başını tekrar hafifçe sağa çevir.",
                "Gözlerini merkezde tutarak başını tekrar hafifçe yukarı eğ.",
                "Gözlerini merkezde tutarak başını tekrar hafifçe aşağı eğ."
            )
            status.text = prompts[calibrationIndex - 12] + " Başını zorlamadan doğal hareket ettir."
        }
        val (x, y) = targets[calibrationIndex]
        rootFrame.post {
            val size = dp(30)
            target.x = x * rootFrame.width - size / 2f
            target.y = y * rootFrame.height - size / 2f
            target.post { EyeTrackingState.beginCalibrationPoint() }
        }
    }

    private fun captureCalibrationPoint() {
        if (!EyeTrackingState.isGazeStable()) {
            status.text = EyeTrackingState.lastCalibrationFailure ?: "Göz verisi henüz sabit değil. Hedefe bakmaya devam et ve tekrar dene."
            return
        }
        // Measure in physical display coordinates, including system bars.
        val location = IntArray(2)
        target.getLocationOnScreen(location)
        val metrics = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as android.view.WindowManager)
            .defaultDisplay.getRealMetrics(metrics)
        val targetX = ((location[0] + target.width / 2f) / metrics.widthPixels)
            .coerceIn(0.015f, 0.985f)
        val targetY = ((location[1] + target.height / 2f) / metrics.heightPixels)
            .coerceIn(0.015f, 0.985f)
        if (!EyeTrackingState.addCalibrationPoint(targetX, targetY)) {
            status.text = EyeTrackingState.lastCalibrationFailure ?: "Ölçüm kararlı veya tutarlı değil. Telefonu sabit tutup hedefe tekrar bak."
            return
        }
        calibrationIndex++
        if (calibrationIndex >= targets.size) {
            calibrating = false
            // Keep the fitted model provisional until independent validation passes.
            if (EyeTrackingState.calibrated) {
                EyeTrackingState.resetValidation()
                validating = true
                validationIndex = 0
                target.visibility = View.VISIBLE
                placeValidationTarget()
                calibrationButton.text = "Doğrulama noktasını ölç (1/5)"
                calibrationButton.setOnClickListener { captureValidationPoint() }
                status.text = "Kalibrasyon modeli hazır. Şimdi modelin doğruluğunu ölçmek için beş ayrı hedefe sırayla bak."
            } else {
                target.visibility = View.GONE
                calibrationButton.text = "Kalibrasyonu yeniden yap"
                calibrationButton.setOnClickListener { beginCalibration() }
                status.text = "İki göz için güvenilir kalibrasyon modeli oluşturulamadı. Kalibrasyonu yeniden dene."
            }
        } else {
            calibrationButton.text = "Bu noktayı kaydet (${calibrationIndex + 1}/${targets.size})"
            status.text = "Nokta kaydedildi. Şimdi ${calibrationIndex + 1}/${targets.size} hedefine bak."
            placeTarget()
        }
    }

    private fun placeValidationTarget() {
        if (!validating || validationIndex !in validationTargets.indices) return
        val (x, y) = validationTargets[validationIndex]
        rootFrame.post {
            val size = dp(30)
            target.x = x * rootFrame.width - size / 2f
            target.y = y * rootFrame.height - size / 2f
            target.post { EyeTrackingState.beginCalibrationPoint() }
        }
    }

    private fun captureValidationPoint() {
        val location = IntArray(2)
        target.getLocationOnScreen(location)
        val metrics = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as android.view.WindowManager)
            .defaultDisplay.getRealMetrics(metrics)
        val targetX = ((location[0] + target.width / 2f) / metrics.widthPixels).coerceIn(0.015f, 0.985f)
        val targetY = ((location[1] + target.height / 2f) / metrics.heightPixels).coerceIn(0.015f, 0.985f)
        val error = EyeTrackingState.recordValidationPoint(targetX, targetY)
        if (error == null) {
            status.text = EyeTrackingState.lastCalibrationFailure
                ?: "Ölçüm henüz kararlı değil. Hedefe sabit bakıp tekrar dene."
            return
        }
        validationIndex++
        if (validationIndex >= validationTargets.size) {
            validating = false
            target.visibility = View.GONE
            val refined = EyeTrackingState.refineCalibrationFromValidation()
            val accurate = EyeTrackingState.isValidationAccurate()
            // Never persist a model that failed the independent five-point check.
            if (accurate) EyeTrackingState.saveCalibration(this)
            val average = EyeTrackingState.averageValidationError()
            calibrationButton.text = "Kalibrasyonu yeniden yap"
            calibrationButton.setOnClickListener { beginCalibration() }
            tracking = true
            trackingButton.text = "Takibi durdur"
            val maximum = EyeTrackingState.maximumValidationError()
            status.text = when {
                average == null || maximum == null ->
                    "Doğrulama ölçümü tamamlanamadı. Kalibrasyonu yeniden yap."
                accurate ->
                    (if (refined) "Kalibrasyon doğrulandı ve doğrulama verileriyle model iyileştirildi. " else "Kalibrasyon doğrulandı. ") +
                        "Ortalama hata: %.1f%%, en yüksek hata: %.1f%%. Göz takibi açık."
                            .format(average * 100f, maximum * 100f)
                else ->
                    (if (refined) "Doğrulama verileri modeli iyileştirdi ancak ölçülen hata hâlâ yüksek. " else "Kalibrasyon ölçüldü ancak doğruluk yetersiz. ") +
                        "Ortalama hata: %.1f%%, en yüksek hata: %.1f%%. Hatalı model kaydedilmedi; yeniden kalibre et."
                            .format(average * 100f, maximum * 100f)
            }
        } else {
            calibrationButton.text = "Doğrulama noktasını ölç (${validationIndex + 1}/5)"
            status.text = "Nokta ölçüldü. Şimdi ${validationIndex + 1}/5 doğrulama hedefine bak."
            placeValidationTarget()
        }
    }

    private fun toggleTracking() {
        if (tracking) { stopTracking(); return }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            cameraPermission.launch(Manifest.permission.CAMERA); return
        }
        if (!Settings.canDrawOverlays(this)) {
            requestOverlayPermission()
            status.text = "İmleç için diğer uygulamaların üzerinde gösterme izni gerekiyor."
            return
        }
        startTrackingService()
        tracking = true
        trackingButton.text = "Takibi durdur"
        status.text = if (EyeTrackingState.calibrated) "Göz takibi açık. Kalibre edilmiş ekran eşlemesi kullanılıyor." else "Yaklaşık takip açık. Kalibrasyon olmadığı için imleç baktığın gerçek noktayı doğru göstermeyebilir."
    }

    private fun startTrackingService() {
        ContextCompat.startForegroundService(this, Intent(this, EyeTrackingService::class.java))
        EyeTrackingServiceRunning.isRunning = true
    }

    private fun stopTracking() {
        stopService(Intent(this, EyeTrackingService::class.java))
        EyeTrackingServiceRunning.isRunning = false
        tracking = false
        calibrating = false
        validating = false
        target.visibility = View.GONE
        trackingButton.text = "Göz takibini başlat"
        status.text = "Göz takibi durduruldu. Kamera kapatıldı ve imleç kaldırıldı."
    }

    private fun requestOverlayPermission() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
    }

    private fun refreshStatus() {
        if (::status.isInitialized) {
            if (EyeTrackingState.lastError != null) status.text = EyeTrackingState.lastError
            else if (EyeTrackingState.faceDetected) status.text = "Yüz ve gözler algılanıyor."
            if (tracking && !EyeTrackingServiceRunning.isRunning) {
                tracking = false
                trackingButton.text = "Göz takibini başlat"
            } else if (tracking) trackingButton.text = "Takibi durdur"
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}