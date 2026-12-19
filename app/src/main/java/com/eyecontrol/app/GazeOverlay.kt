package com.eyecontrol.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.PixelFormat
import android.graphics.PointF
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageView

/**
 * All Android View and WindowManager operations are serialized onto the main
 * thread. CameraX delivers frames on a worker thread, which must never create
 * or mutate the cursor view directly.
 */
class GazeOverlay(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val cursor = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        setImageResource(R.drawable.eye_cursor)
        elevation = dp(8).toFloat()
        contentDescription = "Göz bakış imleci"
    }
    private val params = WindowManager.LayoutParams(
        dp(CursorConfig.size(context)), dp(CursorConfig.size(context)),
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START }
    @Volatile private var added = false

    init {
        check(Looper.myLooper() == Looper.getMainLooper()) {
            "GazeOverlay must be constructed on the main thread"
        }
        refreshAppearance()
    }

    fun refreshAppearance() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { refreshAppearance() }
            return
        }
        val size = dp(CursorConfig.size(context))
        params.width = size
        params.height = size
        cursor.imageTintList = ColorStateList.valueOf(CursorConfig.color(context))
        if (added) {
            try {
                windowManager.updateViewLayout(cursor, params)
            } catch (e: Exception) {
                EyeTrackingState.lastError = "İmleç görünümü güncellenemedi: ${e.message ?: "WindowManager hatası"}"
            }
        }
    }

    fun show() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { show() }
            return
        }
        if (added) return
        refreshAppearance()
        try {
            windowManager.addView(cursor, params)
            added = true
            EyeTrackingState.lastError = null
        } catch (e: Exception) {
            EyeTrackingState.lastError = "İmleç ekrana eklenemedi: ${e.message ?: "WindowManager hatası"}"
        }
    }

    fun update(point: PointF) {
        val safePoint = PointF(point.x, point.y)
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { update(safePoint) }
            return
        }
        if (!added) return
        val metrics = context.resources.displayMetrics
        val size = params.width
        params.x = (safePoint.x * metrics.widthPixels - size / 2).toInt()
            .coerceIn(0, (metrics.widthPixels - size).coerceAtLeast(0))
        params.y = (safePoint.y * metrics.heightPixels - size / 2).toInt()
            .coerceIn(0, (metrics.heightPixels - size).coerceAtLeast(0))
        try {
            windowManager.updateViewLayout(cursor, params)
        } catch (e: Exception) {
            EyeTrackingState.lastError = "İmleç konumu güncellenemedi: ${e.message ?: "WindowManager hatası"}"
        }
    }

    fun hide() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { hide() }
            return
        }
        if (!added) return
        try {
            windowManager.removeView(cursor)
        } catch (e: Exception) {
            EyeTrackingState.lastError = "İmleç kaldırılamadı: ${e.message ?: "WindowManager hatası"}"
        } finally {
            added = false
        }
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
}