package com.manga.translate.floating

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.min

/**
 * 悬浮球：品牌靛蓝渐变球体 + 「译」字，外圈显示识别/翻译状态。
 * BUSY 旋转弧、DONE 绿色环、EMPTY 琥珀色环、ERROR 红色环，终态短暂显示后回到 IDLE。
 */
open class FloatingBallView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    enum class State { IDLE, BUSY, DONE, EMPTY, ERROR }
    enum class SessionDisplay { NONE, TRANSLATION, ORIGINAL }

    companion object {
        const val VIEW_SIZE_DP = 60f
        private const val RESULT_RING_HOLD_MS = 900L
    }

    var state: State = State.IDLE
        set(value) {
            if (field == value) return
            removeCallbacks(resetRunnable)
            field = value
            if (value == State.BUSY) startBusy() else stopBusy()
            if (value == State.DONE || value == State.EMPTY || value == State.ERROR) {
                postDelayed(resetRunnable, RESULT_RING_HOLD_MS)
            }
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2BFFFFFF }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x38000000 }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    private val badgeFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val badgePupilPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val badgeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
    }
    private val badgeIconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val ringRect = RectF()
    private val badgeEyeRect = RectF()
    private var ringAngle = 0f
    private var pressScale = 1f
    private var busyAnimator: ValueAnimator? = null

    /** Reflects whether a finished result is currently showing the translation or the original. */
    var sessionDisplay: SessionDisplay = SessionDisplay.NONE
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private val resetRunnable = Runnable {
        if (state == State.DONE || state == State.EMPTY || state == State.ERROR) {
            state = State.IDLE
        }
    }

    fun setPressScale(scale: Float) {
        pressScale = scale
        invalidate()
    }

    private fun startBusy() {
        if (busyAnimator != null) return
        busyAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 900L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                ringAngle = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopBusy() {
        busyAnimator?.cancel()
        busyAnimator = null
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(resetRunnable)
        stopBusy()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w * 0.5f
        val cy = h * 0.5f
        val radius = (min(w, h) * 0.5f - 4.5f * density) * pressScale

        // 柔和投影
        canvas.drawCircle(cx, cy + 1.8f * density, radius + 1.8f * density, shadowPaint)

        // 渐变球体
        fillPaint.shader = LinearGradient(
            cx - radius, cy - radius, cx + radius, cy + radius,
            intArrayOf(0xFF7B84FF.toInt(), 0xFF585CE8.toInt(), 0xFF3F42B8.toInt()),
            null, Shader.TileMode.CLAMP
        )
        fillPaint.alpha = 0xFF
        canvas.drawCircle(cx, cy, radius, fillPaint)
        fillPaint.shader = null

        // 顶部高光
        canvas.drawCircle(cx - radius * 0.28f, cy - radius * 0.34f, radius * 0.46f, highlightPaint)

        // 「译」字
        textPaint.textSize = radius * 1.04f
        val fm = textPaint.fontMetrics
        canvas.drawText("译", cx, cy - (fm.ascent + fm.descent) * 0.5f, textPaint)

        // 状态环
        val ringRadius = radius + 3.4f * density
        ringRect.set(cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius)
        when (state) {
            State.BUSY -> {
                ringPaint.color = 0xF2FFFFFF.toInt()
                ringPaint.strokeWidth = 3.0f * density
                canvas.drawArc(ringRect, ringAngle, 260f, false, ringPaint)
            }
            State.DONE -> drawFullRing(canvas, 0xFF34D399.toInt())
            State.EMPTY -> drawFullRing(canvas, 0xFFFBBF24.toInt())
            State.ERROR -> drawFullRing(canvas, 0xFFF87171.toInt())
            State.IDLE -> when (sessionDisplay) {
                SessionDisplay.TRANSLATION -> drawFullRing(canvas, 0xFF10B981.toInt())
                SessionDisplay.ORIGINAL -> drawFullRing(canvas, 0xFF64748B.toInt())
                SessionDisplay.NONE -> {
                    ringPaint.color = 0x4DFFFFFF
                    ringPaint.strokeWidth = 1.8f * density
                    canvas.drawCircle(cx, cy, ringRadius, ringPaint)
                }
            }
        }

        if (sessionDisplay != SessionDisplay.NONE) {
            drawSessionBadge(canvas, cx, cy, radius)
        }
    }

    private fun drawSessionBadge(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val badgeRadius = min(width.toFloat(), height.toFloat()) * 0.16f
        val badgeCx = cx + radius * 0.66f
        val badgeCy = cy + radius * 0.66f
        badgeFillPaint.color = when (sessionDisplay) {
            SessionDisplay.TRANSLATION -> 0xFF10B981.toInt()
            else -> 0xFF64748B.toInt()
        }
        badgeStrokePaint.strokeWidth = 1.6f * density
        canvas.drawCircle(badgeCx, badgeCy, badgeRadius, badgeFillPaint)
        canvas.drawCircle(badgeCx, badgeCy, badgeRadius, badgeStrokePaint)

        val eyeHalfW = badgeRadius * 0.58f
        val eyeHalfH = badgeRadius * 0.36f
        badgeEyeRect.set(
            badgeCx - eyeHalfW,
            badgeCy - eyeHalfH,
            badgeCx + eyeHalfW,
            badgeCy + eyeHalfH
        )
        badgeIconPaint.strokeWidth = badgeRadius * 0.16f
        canvas.drawOval(badgeEyeRect, badgeIconPaint)
        canvas.drawCircle(badgeCx, badgeCy, badgeRadius * 0.19f, badgePupilPaint)
        if (sessionDisplay == SessionDisplay.ORIGINAL) {
            val slash = badgeRadius * 0.62f
            canvas.drawLine(
                badgeCx - slash,
                badgeCy + slash,
                badgeCx + slash,
                badgeCy - slash,
                badgeIconPaint
            )
        }
    }

    private fun drawFullRing(canvas: Canvas, color: Int) {
        ringPaint.color = color
        ringPaint.strokeWidth = 2.8f * density
        canvas.drawCircle(ringRect.centerX(), ringRect.centerY(), ringRect.width() * 0.5f, ringPaint)
    }
}