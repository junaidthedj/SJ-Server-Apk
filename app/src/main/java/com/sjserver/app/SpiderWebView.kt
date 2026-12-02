package com.sjserver.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class SpiderWebView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val webPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(46, 255, 255, 255)
        strokeWidth = 2.2f
        style = Paint.Style.STROKE
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(90, 229, 9, 20)
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
    }
    private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(160, 56, 189, 248)
        style = Paint.Style.FILL
    }

    private var phase = 0f

    fun setThemeColors(primary: Int, accent: Int) {
        accentPaint.color = Color.argb(95, Color.red(primary), Color.green(primary), Color.blue(primary))
        sparkPaint.color = Color.argb(165, Color.red(accent), Color.green(accent), Color.blue(accent))
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // Top-Left Animated Corner Web
        drawCornerWeb(canvas, 0f, 0f, min(w, h) * 0.55f, 0f)
        // Bottom-Right Animated Corner Web
        drawCornerWeb(canvas, w, h, min(w, h) * 0.55f, PI.toFloat())

        // Floating glowing silk sparks
        for (i in 0 until 10) {
            val fx = ((i * 137.5f + phase * (18f + (i % 4) * 6f)) % w)
            val fy = ((i * 93.2f + sin((phase + i).toDouble()).toFloat() * 42f + h) % h)
            val r = 2.5f + (i % 3) * 1.4f
            canvas.drawCircle(fx, fy, r, if (i % 2 == 0) sparkPaint else accentPaint)
        }

        phase += 0.025f
        if (visibility == VISIBLE) {
            postInvalidateDelayed(33L)
        }
    }

    private fun drawCornerWeb(canvas: Canvas, ox: Float, oy: Float, maxR: Float, baseAngle: Float) {
        val spokes = 7
        val span = (PI / 2.0).toFloat()
        val pulse = 1f + 0.03f * sin(phase.toDouble()).toFloat()
        val rMax = maxR * pulse

        for (i in 0..spokes) {
            val a = baseAngle + (span * i / spokes)
            canvas.drawLine(ox, oy, ox + cos(a) * rMax, oy + sin(a) * rMax, webPaint)
        }
        val rings = floatArrayOf(0.22f, 0.44f, 0.68f, 0.92f)
        for (rf in rings) {
            val rr = rMax * rf
            val p = if (rf > 0.8f) accentPaint else webPaint
            for (i in 0 until spokes) {
                val a1 = baseAngle + (span * i / spokes)
                val a2 = baseAngle + (span * (i + 1) / spokes)
                canvas.drawLine(
                    ox + cos(a1) * rr, oy + sin(a1) * rr,
                    ox + cos(a2) * rr, oy + sin(a2) * rr, p
                )
            }
        }
    }
}
