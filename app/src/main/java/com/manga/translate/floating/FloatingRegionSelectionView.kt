package com.manga.translate.floating

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Transparent screen overlay. Coordinates are normalized to the full capture display. */
internal class FloatingRegionSelectionView(
    context: Context,
    private val screenWidth: Int,
    private val screenHeight: Int,
    initialSelection: RectF
) : View(context) {
    private val density = resources.displayMetrics.density
    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x990B0D12.toInt() }
    private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x246366F1 }
    private val outerStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * density
        color = 0xFFFFFFFF.toInt()
    }
    private val innerStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = 0xE66366F1.toInt()
    }
    private val handleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF6366F1.toInt()
    }
    private val handleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = 0xFFFFFFFF.toInt()
    }
    private val labelBackgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xE6171A22.toInt()
    }
    private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 12f * density * resources.configuration.fontScale
    }
    private val location = IntArray(2)
    private var selection = RectF(initialSelection)
    private var beforeDrag = RectF(selection)
    private var anchorX = 0f
    private var anchorY = 0f
    private var grabDx = 0f
    private var grabDy = 0f
    private var dragMode = DRAG_NONE
    var onSelectionChanged: ((Boolean) -> Unit)? = null

    private val touchSlop = 18f * density

    fun selectedRegion(): RectF = RectF(selection)

    fun selectFullScreen() {
        dragMode = DRAG_NONE
        selection.set(0f, 0f, 1f, 1f)
        onSelectionChanged?.invoke(true)
        invalidate()
    }

    fun clearSelection() {
        dragMode = DRAG_NONE
        selection.setEmpty()
        onSelectionChanged?.invoke(false)
        invalidate()
    }

    private fun isEmpty(): Boolean = selection.width() <= 0f || selection.height() <= 0f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        getLocationOnScreen(location)
        if (isEmpty()) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
            return
        }
        val rect = RectF(
            selection.left * screenWidth - location[0],
            selection.top * screenHeight - location[1],
            selection.right * screenWidth - location[0],
            selection.bottom * screenHeight - location[1]
        )
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawRect(0f, 0f, w, max(0f, rect.top), scrimPaint)
        canvas.drawRect(0f, min(h, rect.bottom), w, h, scrimPaint)
        canvas.drawRect(0f, rect.top, max(0f, rect.left), min(h, rect.bottom), scrimPaint)
        canvas.drawRect(min(w, rect.right), rect.top, w, min(h, rect.bottom), scrimPaint)

        canvas.drawRect(rect, tintPaint)
        canvas.drawRect(rect, outerStrokePaint)
        val inner = RectF(rect)
        inner.inset(3f * density, 3f * density)
        if (inner.width() > 0f && inner.height() > 0f) {
            canvas.drawRect(inner, innerStrokePaint)
        }
        val handleRadius = 4.5f * density
        for (cx in floatArrayOf(rect.left, rect.right)) {
            for (cy in floatArrayOf(rect.top, rect.bottom)) {
                canvas.drawCircle(cx, cy, handleRadius, handleFillPaint)
                canvas.drawCircle(cx, cy, handleRadius, handleStrokePaint)
            }
        }
        drawSizeLabel(canvas, rect, w, h)
    }

    private fun drawSizeLabel(canvas: Canvas, rect: RectF, viewWidth: Float, viewHeight: Float) {
        val text = "${(selection.width() * screenWidth).roundToInt()} × ${(selection.height() * screenHeight).roundToInt()}"
        val horizontalPadding = 11f * density
        val verticalPadding = 5f * density
        val textWidth = labelTextPaint.measureText(text)
        val fm = labelTextPaint.fontMetrics
        val textHeight = fm.descent - fm.ascent
        val labelWidth = textWidth + horizontalPadding * 2f
        val labelHeight = textHeight + verticalPadding * 2f
        var left = rect.left + 10f * density
        left = left.coerceIn(8f * density, max(8f * density, viewWidth - labelWidth - 8f * density))
        val bottomInsideTop = rect.bottom - labelHeight - 10f * density
        val actionBarReserve = 96f * density
        val top = when {
            rect.top < 8f * density -> 8f * density
            bottomInsideTop < viewHeight - actionBarReserve -> bottomInsideTop
            else -> 8f * density
        }.coerceIn(8f * density, max(8f * density, viewHeight - labelHeight - 8f * density))
        val labelRect = RectF(left, top, left + labelWidth, top + labelHeight)
        canvas.drawRoundRect(labelRect, labelHeight * 0.5f, labelHeight * 0.5f, labelBackgroundPaint)
        canvas.drawText(text, labelRect.centerX(), labelRect.centerY() - (fm.ascent + fm.descent) * 0.5f, labelTextPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = (event.rawX / screenWidth).coerceIn(0f, 1f)
        val y = (event.rawY / screenHeight).coerceIn(0f, 1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                beforeDrag = RectF(selection)
                val withinSelection = !isEmpty() &&
                    x >= selection.left - touchSlop / screenWidth &&
                    x <= selection.right + touchSlop / screenWidth &&
                    y >= selection.top - touchSlop / screenHeight &&
                    y <= selection.bottom + touchSlop / screenHeight
                if (withinSelection) {
                    dragMode = DRAG_MOVE
                    grabDx = x - selection.left
                    grabDy = y - selection.top
                } else {
                    dragMode = DRAG_DRAW
                    anchorX = x
                    anchorY = y
                    selection.set(x, y, x, y)
                    onSelectionChanged?.invoke(false)
                }
            }
            MotionEvent.ACTION_MOVE -> when (dragMode) {
                DRAG_DRAW -> {
                    selection.set(min(anchorX, x), min(anchorY, y), max(anchorX, x), max(anchorY, y))
                    onSelectionChanged?.invoke(false)
                }
                DRAG_MOVE -> {
                    val left = (x - grabDx).coerceIn(0f, max(0f, 1f - selection.width()))
                    val top = (y - grabDy).coerceIn(0f, max(0f, 1f - selection.height()))
                    selection.offsetTo(left, top)
                    onSelectionChanged?.invoke(true)
                }
            }
            MotionEvent.ACTION_UP -> {
                if (dragMode == DRAG_DRAW) {
                    selection.set(min(anchorX, x), min(anchorY, y), max(anchorX, x), max(anchorY, y))
                    // Match the existing inset limits; accidental taps keep the previous region.
                    if (selection.width() < 0.1f || selection.height() < 0.1f) selection.set(beforeDrag)
                    onSelectionChanged?.invoke(!isEmpty())
                    performClick()
                } else if (dragMode == DRAG_MOVE) {
                    val left = (x - grabDx).coerceIn(0f, max(0f, 1f - selection.width()))
                    val top = (y - grabDy).coerceIn(0f, max(0f, 1f - selection.height()))
                    selection.offsetTo(left, top)
                    onSelectionChanged?.invoke(true)
                    performClick()
                }
                dragMode = DRAG_NONE
            }
            MotionEvent.ACTION_CANCEL -> {
                selection.set(beforeDrag)
                dragMode = DRAG_NONE
                onSelectionChanged?.invoke(!isEmpty())
            }
        }
        invalidate()
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private companion object {
        const val DRAG_NONE = 0
        const val DRAG_DRAW = 1
        const val DRAG_MOVE = 2
    }
}