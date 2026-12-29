package com.manga.translate.theming

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.AttributeSet
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.graphics.ColorUtils
import com.manga.translate.R

/** A quiet ruled-paper backing shared by the library, reader and settings pages. */
class NotebookPaperLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : ConstraintLayout(context, attrs) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val colors = context.obtainStyledAttributes(
        R.styleable.NotebookPaperLayout
    ).let { values ->
        val resolved = intArrayOf(
            values.getColor(
                R.styleable.NotebookPaperLayout_android_colorBackground, 0xFFF4F0E8.toInt()
            ),
            values.getColor(
                R.styleable.NotebookPaperLayout_outlineColor, 0xFFDED6C8.toInt()
            ),
            values.getColor(
                R.styleable.NotebookPaperLayout_heroStartColor, 0xFFF1E3D8.toInt()
            )
        )
        values.recycle()
        resolved
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density * 0.75f
        color = ColorUtils.setAlphaComponent(colors[1], 0x24)
    }
    private var washShader: Shader? = null

    init {
        setWillNotDraw(false)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val washHeight = (h * 0.34f).coerceAtMost(300f * density).coerceAtLeast(1f)
        washShader = LinearGradient(
            0f,
            0f,
            0f,
            washHeight,
            ColorUtils.setAlphaComponent(colors[2], 0x40),
            ColorUtils.setAlphaComponent(colors[2], 0x00),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(colors[0])
        // 顶部极淡的暖色晕染，让纯色纸张带一点受光层次。
        washShader?.let { shader ->
            paint.shader = shader
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.shader = null
        }
        // 极淡的横线纸纹，只在卡片之间的空白处可见。
        val spacing = 28f * density
        var y = spacing
        while (y < height) {
            canvas.drawLine(0f, y, width.toFloat(), y, linePaint)
            y += spacing
        }
    }
}