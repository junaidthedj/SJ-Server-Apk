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

    companion object {
        val STYLE_NAMES = arrayOf(
            "1. Spider-Web Burst",
            "2. Neon Ripple Pulse",
            "3. Star Spark Explosion",
            "4. Spider-Sense Zigzag",
            "5. Neon Diamond Shockwave",
            "6. Cyber HUD Matrix Ring"
        )
    }

    private data class Burst(val x: Float, val y: Float, val startMs: Long, val style: Int, val durMs: Long = 480L)
    private val bursts = mutableListOf<Burst>()

    var enabledFx: Boolean = true
    var animStyle: Int = 0
    var primaryColor: Int = Color.parseColor("#E50914")
    var accentColor: Int = Color.parseColor("#38BDF8")

    private val pMain = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val pGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val pFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    fun triggerAt(x: Float, y: Float) {
        if (!enabledFx) return
        bursts.add(Burst(x, y, System.currentTimeMillis(), animStyle))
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
            val maxR = 140f * ease
            val alpha = ((1f - t) * 235).toInt().coerceIn(0, 255)

            when (b.style) {
                0 -> drawSpiderWeb(canvas, b.x, b.y, maxR, t, alpha)
                1 -> drawNeonRipple(canvas, b.x, b.y, maxR, t, alpha)
                2 -> drawSparkExplosion(canvas, b.x, b.y, maxR, t, alpha)
                3 -> drawSpiderSenseZigzag(canvas, b.x, b.y, maxR, t, alpha)
                4 -> drawDiamondShockwave(canvas, b.x, b.y, maxR, t, alpha)
                else -> drawCyberHud(canvas, b.x, b.y, maxR, t, alpha)
            }
        }
        if (bursts.isNotEmpty()) postInvalidateOnAnimation()
    }

    private fun drawSpiderWeb(canvas: Canvas, x: Float, y: Float, maxR: Float, t: Float, alpha: Int) {
        pGlow.color = primaryColor; pGlow.alpha = (alpha * 0.65f).toInt(); pGlow.strokeWidth = 6f * (1f - t * 0.4f)
        pMain.color = Color.WHITE; pMain.alpha = alpha; pMain.strokeWidth = 2.6f
        for (i in 0 until 8) {
            val ang = (2.0 * Math.PI * i) / 8.0
            val ex = x + (cos(ang) * maxR).toFloat()
            val ey = y + (sin(ang) * maxR).toFloat()
            canvas.drawLine(x, y, ex, ey, pGlow)
            canvas.drawLine(x, y, ex, ey, pMain)
        }
        for (rf in floatArrayOf(0.35f, 0.7f, 0.98f)) {
            val rr = maxR * rf
            if (rr > 8f) {
                pMain.color = if (rf > 0.8f) accentColor else Color.WHITE
                pMain.alpha = (alpha * 0.85f).toInt()
                canvas.drawCircle(x, y, rr, pMain)
            }
        }
    }

    private fun drawNeonRipple(canvas: Canvas, x: Float, y: Float, maxR: Float, t: Float, alpha: Int) {
        pGlow.color = primaryColor; pGlow.alpha = alpha; pGlow.strokeWidth = 7f * (1f - t * 0.6f)
        canvas.drawCircle(x, y, maxR, pGlow)
        pMain.color = accentColor; pMain.alpha = alpha; pMain.strokeWidth = 3.5f
        canvas.drawCircle(x, y, maxR * 0.72f, pMain)
        pMain.color = Color.WHITE; pMain.alpha = (alpha * 0.8f).toInt(); pMain.strokeWidth = 2f
        canvas.drawCircle(x, y, maxR * 0.42f, pMain)
    }

    private fun drawSparkExplosion(canvas: Canvas, x: Float, y: Float, maxR: Float, t: Float, alpha: Int) {
        val count = 12
        for (i in 0 until count) {
            val ang = (2.0 * Math.PI * i) / count + t * 0.7
            val dist = maxR * (0.55f + 0.45f * ((i % 3) / 2f))
            val px = x + (cos(ang) * dist).toFloat()
            val py = y + (sin(ang) * dist).toFloat()
            pFill.color = when (i % 3) {
                0 -> primaryColor
                1 -> accentColor
                else -> Color.parseColor("#FACC15")
            }
            pFill.alpha = alpha
            canvas.drawCircle(px, py, 8f * (1f - t * 0.7f), pFill)
        }
    }

    private fun drawSpiderSenseZigzag(canvas: Canvas, x: Float, y: Float, maxR: Float, t: Float, alpha: Int) {
        pGlow.color = Color.parseColor("#FACC15"); pGlow.alpha = alpha; pGlow.strokeWidth = 4.5f
        pMain.color = primaryColor; pMain.alpha = alpha; pMain.strokeWidth = 2.6f
        for (i in 0 until 6) {
            val ang = (2.0 * Math.PI * i) / 6.0
            val p = Path()
            val r1 = maxR * 0.25f; val r2 = maxR * 0.55f; val r3 = maxR * 0.80f; val r4 = maxR
            val perp = ang + Math.PI / 2.0
            val j = 14f * (1f - t * 0.4f)
            p.moveTo(x + (cos(ang) * r1).toFloat(), y + (sin(ang) * r1).toFloat())
            p.lineTo(x + (cos(ang) * r2 + cos(perp) * j).toFloat(), y + (sin(ang) * r2 + sin(perp) * j).toFloat())
            p.lineTo(x + (cos(ang) * r3 - cos(perp) * j).toFloat(), y + (sin(ang) * r3 - sin(perp) * j).toFloat())
            p.lineTo(x + (cos(ang) * r4).toFloat(), y + (sin(ang) * r4).toFloat())
            canvas.drawPath(p, pGlow)
            canvas.drawPath(p, pMain)
        }
    }

    private fun drawDiamondShockwave(canvas: Canvas, x: Float, y: Float, maxR: Float, t: Float, alpha: Int) {
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(t * 75f)
        val p = Path()
        p.moveTo(0f, -maxR); p.lineTo(maxR, 0f); p.lineTo(0f, maxR); p.lineTo(-maxR, 0f); p.close()
        pGlow.color = primaryColor; pGlow.alpha = alpha; pGlow.strokeWidth = 5.5f
        canvas.drawPath(p, pGlow)
        val p2 = Path()
        val r2 = maxR * 0.62f
        p2.moveTo(0f, -r2); p2.lineTo(r2, 0f); p2.lineTo(0f, r2); p2.lineTo(-r2, 0f); p2.close()
        pMain.color = accentColor; pMain.alpha = alpha; pMain.strokeWidth = 3f
        canvas.drawPath(p2, pMain)
        canvas.restore()
    }

    private fun drawCyberHud(canvas: Canvas, x: Float, y: Float, maxR: Float, t: Float, alpha: Int) {
        val rect = RectF(x - maxR, y - maxR, x + maxR, y + maxR)
        pMain.color = accentColor; pMain.alpha = alpha; pMain.strokeWidth = 4.5f
        val rot = t * 140f
        for (a in 0 until 4) {
            canvas.drawArc(rect, rot + a * 90f, 52f, false, pMain)
        }
        val r2 = maxR * 0.65f
        val rect2 = RectF(x - r2, y - r2, x + r2, y + r2)
        pGlow.color = primaryColor; pGlow.alpha = alpha; pGlow.strokeWidth = 3.5f
        for (a in 0 until 4) {
            canvas.drawArc(rect2, -rot + a * 90f + 20f, 44f, false, pGlow)
        }
    }
}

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
        val w = width.toFloat(); val h = height.toFloat()
        val cx = w / 2f; val cy = h / 2f
        canvas.drawColor(bgColor)

        paint.style = Paint.Style.STROKE; paint.color = Color.WHITE; paint.alpha = 28; paint.strokeWidth = 2f
        for (i in 0 until 12) {
            val a = (2.0 * Math.PI * i) / 12.0
            canvas.drawLine(cx, cy, cx + (cos(a) * w).toFloat(), cy + (sin(a) * h).toFloat(), paint)
        }

        val silkT = (progress / 0.35f).coerceIn(0f, 1f)
        val swingAngle = sin(progress * 9.5) * (1f - progress) * 26.0
        val headY = cy - h * 0.08f
        val dropY = headY * silkT
        val swingX = cx + (sin(Math.toRadians(swingAngle)) * 90.0).toFloat()

        paint.color = Color.WHITE; paint.alpha = 225; paint.strokeWidth = 4f
        canvas.drawLine(cx, 0f, swingX, dropY, paint)

        if (progress > 0.22f) {
            val rt = ((progress - 0.22f) / 0.78f).coerceIn(0f, 1f)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 5f
            paint.color = primaryColor; paint.alpha = ((1f - rt) * 220).toInt()
            canvas.drawCircle(cx, headY, 80f + rt * w * 0.75f, paint)
            paint.color = accentColor; paint.alpha = ((1f - rt) * 180).toInt()
            canvas.drawCircle(cx, headY, 40f + rt * w * 0.55f, paint)
        }

        if (progress > 0.18f) {
            val et = ((progress - 0.18f) / 0.32f).coerceIn(0f, 1f)
            val blinkMul = if (progress in 0.56f..0.68f) {
                val bt = (progress - 0.56f) / 0.12f
                1f - 0.55f * sin(bt * Math.PI).toFloat()
            } else 1f
            val eyeScaleY = (0.06f + 0.94f * et) * blinkMul
            val eyeW = w * 0.26f; val eyeH = w * 0.145f * eyeScaleY; val gap = w * 0.045f

            for (side in intArrayOf(-1, 1)) {
                val pOuter = Path()
                pOuter.moveTo(swingX + side * (gap + eyeW), dropY - eyeH * 0.55f)
                pOuter.lineTo(swingX + side * gap, dropY + eyeH * 0.55f)
                pOuter.lineTo(swingX + side * (gap + eyeW * 0.55f), dropY + eyeH * 0.72f)
                pOuter.lineTo(swingX + side * (gap + eyeW * 1.06f), dropY + eyeH * 0.12f)
                pOuter.close()
                paint.style = Paint.Style.FILL; paint.color = Color.parseColor("#05070D"); paint.alpha = 255
                canvas.drawPath(pOuter, paint)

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

            val subY = txtY + w * 0.085f
            val pillW = w * 0.64f; val pillH = w * 0.082f
            paint.style = Paint.Style.FILL; paint.color = primaryColor; paint.alpha = (a * 0.35f).toInt()
            canvas.drawRoundRect(RectF(cx - pillW / 2, subY - pillH * 0.72f, cx + pillW / 2, subY + pillH * 0.35f), 40f, 40f, paint)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 2.5f
            paint.color = accentColor; paint.alpha = a
            canvas.drawRoundRect(RectF(cx - pillW / 2, subY - pillH * 0.72f, cx + pillW / 2, subY + pillH * 0.35f), 40f, 40f, paint)

            textPaint.textSize = w * 0.036f; textPaint.color = accentColor; textPaint.alpha = a
            canvas.drawText(AppConfig.POWERED_BY.uppercase(), cx, subY, textPaint)
        }
    }
}
