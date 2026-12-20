package com.eyecontrol.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/** Draws the actual MediaPipe eye landmarks over the FIT_CENTER front-camera preview. */
class DiagnosticOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    @Volatile private var current = DiagnosticSnapshot()

    private val leftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF35D6FF.toInt()
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
    }
    private val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFC857.toInt()
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
    }
    private val irisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f)
    }

    fun render(snapshot: DiagnosticSnapshot) {
        current = snapshot
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val s = current
        if (!s.faceDetected || s.imageWidth <= 0 || s.imageHeight <= 0) return

        // PreviewView uses FIT_CENTER; use the same centered content rectangle.
        val frameAspect = s.imageWidth.toFloat() / s.imageHeight.toFloat()
        val contentWidth = min(width.toFloat(), height * frameAspect)
        val contentHeight = min(height.toFloat(), width / frameAspect)
        val left = (width - contentWidth) / 2f
        val top = (height - contentHeight) / 2f

        fun screen(point: DiagnosticPoint?): Pair<Float, Float>? {
            if (point == null) return null
            // Front-camera preview is mirrored; the analyzer coordinates are not.
            val x = left + (1f - point.x.coerceIn(0f, 1f)) * contentWidth
            val y = top + point.y.coerceIn(0f, 1f) * contentHeight
            return x to y
        }

        drawEye(canvas, screen(s.leftOuter), screen(s.leftInner), screen(s.leftUpper),
            screen(s.leftLower), s.leftIrisX, s.leftIrisY, s, leftPaint, 0xFF35D6FF.toInt())
        drawEye(canvas, screen(s.rightOuter), screen(s.rightInner), screen(s.rightUpper),
            screen(s.rightLower), s.rightIrisX, s.rightIrisY, s, rightPaint, 0xFFFFC857.toInt())
    }

    private fun drawEye(
        canvas: Canvas,
        outer: Pair<Float, Float>?,
        inner: Pair<Float, Float>?,
        upper: Pair<Float, Float>?,
        lower: Pair<Float, Float>?,
        irisX: Float?,
        irisY: Float?,
        snapshot: DiagnosticSnapshot,
        linePaint: Paint,
        irisColor: Int
    ) {
        if (outer == null || inner == null || upper == null || lower == null) return
        val path = Path().apply {
            moveTo(outer.first, outer.second)
            quadTo(upper.first, upper.second, inner.first, inner.second)
            quadTo(lower.first, lower.second, outer.first, outer.second)
        }
        canvas.drawPath(path, linePaint)
        canvas.drawLine(outer.first, outer.second, inner.first, inner.second, linePaint)

        if (irisX != null && irisY != null) {
            // Iris points are normalized to the same rotated image as the eye landmarks.
            val frameAspect = snapshot.imageWidth.toFloat() / snapshot.imageHeight.toFloat()
            val contentWidth = min(width.toFloat(), height * frameAspect)
            val contentHeight = min(height.toFloat(), width / frameAspect)
            val left = (width - contentWidth) / 2f
            val top = (height - contentHeight) / 2f
            val cx = left + (1f - irisX.coerceIn(0f, 1f)) * contentWidth
            val cy = top + irisY.coerceIn(0f, 1f) * contentHeight
            irisPaint.color = irisColor
            canvas.drawCircle(cx, cy, dp(7f), irisPaint)
            canvas.drawCircle(cx, cy, dp(11f), centerPaint)
            canvas.drawLine(cx - dp(15f), cy, cx + dp(15f), cy, centerPaint)
            canvas.drawLine(cx, cy - dp(15f), cx, cy + dp(15f), centerPaint)
        }
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density
}
