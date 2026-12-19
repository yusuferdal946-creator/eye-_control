package com.eyecontrol.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.PixelFormat
import android.graphics.PointF
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageView

class GazeOverlay(private val context: Context) {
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
    private var added = false

    init { refreshAppearance() }

    fun refreshAppearance() {
        val size = dp(CursorConfig.size(context))
        params.width = size
        params.height = size
        cursor.imageTintList = ColorStateList.valueOf(CursorConfig.color(context))
        if (added) try { windowManager.updateViewLayout(cursor, params) } catch (_: Exception) { }
    }

    fun show() {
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
        if (!added) return
        val metrics = context.resources.displayMetrics
        val size = params.width
        params.x = (point.x * metrics.widthPixels - size / 2).toInt().coerceIn(0, (metrics.widthPixels - size).coerceAtLeast(0))
        params.y = (point.y * metrics.heightPixels - size / 2).toInt().coerceIn(0, (metrics.heightPixels - size).coerceAtLeast(0))
        try { windowManager.updateViewLayout(cursor, params) } catch (_: Exception) { }
    }

    fun hide() {
        if (!added) return
        try { windowManager.removeView(cursor) } catch (_: Exception) { }
        added = false
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
}