package com.sjserver.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.cos
import kotlin.math.sin

class SpideyFxOverlay @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private data class Burst(val x: Float, val y: Float, val startMs: Long, val durMs: Long = 460L)
    private val bursts = mutableListOf<Burst>()

    var primaryColor: Int = Color.parseColor("#E50914")
    var accentColor: Int = Color.parseColor("#38BDF8")

    private val webPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    fun triggerAt(x: Float, y: Float) {
        bursts.add(Burst(x, y, System.currentTimeMillis()))
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (bursts.isEmpty()) return
        val now = System.currentTimeMillis()
        val iter = bursts.iterator()
        while (iter.hasNext()) {
            val b = iter.next()
            val t = (now - b.startMs).toFloat() / b.durMs
            if (t >= 1f) { iter.remove(); continue }

            val ease = 1f - (1f - t) * (1f - t) * (1f - t)
            val maxR = 135f * ease
            val alpha = ((1f - t) * 230).toInt().coerceIn(0, 255)

            glowPaint.color = primaryColor
            glowPaint.alpha = (alpha * 0.65f).toInt()
            glowPaint.strokeWidth = 6f * (1f - t * 0.4f)

            webPaint.color = Color.WHITE
            webPaint.alpha = alpha
            webPaint.strokeWidth = 2.6f

            val spokes = 8
            for (i in 0 until spokes) {
                val ang = (2.0 * Math.PI * i) / spokes
                val ex = b.x + (cos(ang) * maxR).toFloat()
                val ey = b.y + (sin(ang) * maxR).toFloat()
                canvas.drawLine(b.x, b.y, ex, ey, glowPaint)
                canvas.drawLine(b.x, b.y, ex, ey, webPaint)
            }

            // Concentric silk web rings
            for (rf in floatArrayOf(0.35f, 0.7f, 0.98f)) {
                val rr = maxR * rf
                if (rr > 8f) {
                    webPaint.color = if (rf > 0.8f) accentColor else Color.WHITE
                    webPaint.alpha = (alpha * 0.85f).toInt()
                    canvas.drawCircle(b.x, b.y, rr, webPaint)
                }
            }
        }
        if (bursts.isNotEmpty()) postInvalidateOnAnimation()
    }
}

/**
 * Cool Animated Spider-Man Popup Intro:
 * 1) Silk web-line drops & swings down
 * 2) Iconic Spider-Man Mask Eyes open with dramatic blink
 * 3) "SJ's SERVER" + "POWERED BY JUNED" pops in & smoothly fades out!
 */
class SpideyIntroView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var primaryColor: Int = Color.parseColor("#E50914")
    var secondaryColor: Int = Color.parseColor("#1D4ED8")
    var accentColor: Int = Color.parseColor("#38BDF8")
    var bgColor: Int = Color.parseColor("#070B14")

    private var progress = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    fun startIntroAnimation(onFinish: () -> Unit) {
        visibility = VISIBLE
        alpha = 1f
        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = 2300L
        anim.interpolator = DecelerateInterpolator()
        anim.addUpdateListener {
            progress = it.animatedValue as Float
            invalidate()
        }
        anim.start()
        postDelayed({
            animate().alpha(0f).scaleX(1.06f).scaleY(1.06f).setDuration(380L).withEndAction {
                visibility = GONE
                scaleX = 1f; scaleY = 1f; alpha = 1f
                onFinish()
            }.start()
        }, 2320L)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f

        // Background
        canvas.drawColor(bgColor)

        // Subtle Spider-Web background
        paint.style = Paint.Style.STROKE
        paint.color = Color.WHITE
        paint.alpha = 26
        paint.strokeWidth = 2f
        for (i in 0 until 12) {
            val a = (2.0 * Math.PI * i) / 12.0
            canvas.drawLine(cx, cy, cx + (cos(a) * w).toFloat(), cy + (sin(a) * h).toFloat(), paint)
        }

        // Phase 1 (0.0 - 0.35): Web swing silk thread dropping from top-center with gentle pendulum swing
        val silkT = (progress / 0.35f).coerceIn(0f, 1f)
        val swingAngle = sin(progress * 9.5) * (1f - progress) * 26.0
        val headY = cy - h * 0.08f
        val dropY = headY * silkT
        val swingX = cx + (sin(Math.toRadians(swingAngle)) * 90.0).toFloat()

        paint.color = Color.WHITE
        paint.alpha = 220
        paint.strokeWidth = 4f
        canvas.drawLine(cx, 0f, swingX, dropY, paint)

        // Expanding Spider-Sense Radar Rings
        if (progress > 0.22f) {
            val rt = ((progress - 0.22f) / 0.78f).coerceIn(0f, 1f)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 5f
            paint.color = primaryColor
            paint.alpha = ((1f - rt) * 220).toInt()
            canvas.drawCircle(cx, headY, 80f + rt * w * 0.75f, paint)

            paint.color = accentColor
            paint.alpha = ((1f - rt) * 180).toInt()
            canvas.drawCircle(cx, headY, 40f + rt * w * 0.55f, paint)
        }

        // Phase 2 (0.20 - 0.75): Spider-Man Mask Eyes Opening Animation!
        if (progress > 0.18f) {
            val et = ((progress - 0.18f) / 0.32f).coerceIn(0f, 1f)
            // Dramatic squint/blink at 0.55..0.68
            val blinkMul = if (progress in 0.56f..0.68f) {
                val bt = (progress - 0.56f) / 0.12f
                1f - 0.55f * sin(bt * Math.PI).toFloat()
            } else 1f
            val eyeScaleY = (0.06f + 0.94f * et) * blinkMul

            val eyeW = w * 0.26f
            val eyeH = w * 0.145f * eyeScaleY
            val gap = w * 0.045f

            // Draw Left & Right Spider-Man Mask Eyes
            for (side in intArrayOf(-1, 1)) {
                val pOuter = Path()
                pOuter.moveTo(swingX + side * (gap + eyeW), dropY - eyeH * 0.55f)
                pOuter.lineTo(swingX + side * gap, dropY + eyeH * 0.55f)
                pOuter.lineTo(swingX + side * (gap + eyeW * 0.55f), dropY + eyeH * 0.72f)
                pOuter.lineTo(swingX + side * (gap + eyeW * 1.06f), dropY + eyeH * 0.12f)
                pOuter.close()

                paint.style = Paint.Style.FILL
                paint.color = Color.parseColor("#05070D")
                paint.alpha = 255
                canvas.drawPath(pOuter, paint)

                // Inner Glowing White Lens
                val pInner = Path()
                pInner.moveTo(swingX + side * (gap + eyeW * 0.88f), dropY - eyeH * 0.32f)
                pInner.lineTo(swingX + side * (gap + eyeW * 0.15f), dropY + eyeH * 0.42f)
                pInner.lineTo(swingX + side * (gap + eyeW * 0.54f), dropY + eyeH * 0.52f)
                pInner.lineTo(swingX + side * (gap + eyeW * 0.92f), dropY + eyeH * 0.10f)
                pInner.close()

                paint.color = Color.WHITE
                canvas.drawPath(pInner, paint)
            }
        }

        // Phase 3 (0.38 - 1.0): "SJ's SERVER" + "POWERED BY JUNED" Popup Reveal
        if (progress > 0.36f) {
            val tt = ((progress - 0.36f) / 0.28f).coerceIn(0f, 1f)
            val txtY = headY + w * 0.24f + (1f - tt) * 40f
            val a = (tt * 255).toInt()

            textPaint.textSize = w * 0.095f
            textPaint.color = primaryColor; textPaint.alpha = a
            canvas.drawText(AppConfig.APP_NAME.uppercase(), cx - 5f, txtY + 4f, textPaint)
            textPaint.color = accentColor; textPaint.alpha = a
            canvas.drawText(AppConfig.APP_NAME.uppercase(), cx + 5f, txtY - 2f, textPaint)
            textPaint.color = Color.WHITE; textPaint.alpha = a
            canvas.drawText(AppConfig.APP_NAME.uppercase(), cx, txtY, textPaint)

            // Powered By Juned Pill
            val subY = txtY + w * 0.085f
            val pillW = w * 0.62f
            val pillH = w * 0.08f
            paint.style = Paint.Style.FILL
            paint.color = primaryColor; paint.alpha = (a * 0.32f).toInt()
            canvas.drawRoundRect(RectF(cx - pillW / 2, subY - pillH * 0.72f, cx + pillW / 2, subY + pillH * 0.35f), 40f, 40f, paint)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2.5f
            paint.color = accentColor; paint.alpha = a
            canvas.drawRoundRect(RectF(cx - pillW / 2, subY - pillH * 0.72f, cx + pillW / 2, subY + pillH * 0.35f), 40f, 40f, paint)

            textPaint.textSize = w * 0.036f
            textPaint.color = accentColor; textPaint.alpha = a
            canvas.drawText(AppConfig.POWERED_BY.uppercase(), cx, subY, textPaint)
        }
    }
}
