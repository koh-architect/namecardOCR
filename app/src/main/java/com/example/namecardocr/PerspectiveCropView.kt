package com.example.namecardocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class PerspectiveCropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var bitmap: Bitmap? = null
    private var imageRect = RectF()
    private val cornerPoints = FloatArray(8)
    private var activeCornerIndex = -1

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(165, 0, 0, 0)
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 5f
        style = Paint.Style.STROKE
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 255, 255, 255)
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4DD0E1")
        style = Paint.Style.FILL
    }
    private val handleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 3f
        style = Paint.Style.STROKE
    }

    private val quadPath = Path()
    private val fullPath = Path()
    private val handleRadius = 22f * resources.displayMetrics.density
    private val hitRadius = 34f * resources.displayMetrics.density

    fun setBitmap(newBitmap: Bitmap) {
        bitmap = newBitmap
        requestLayout()
        invalidate()
    }

    fun resetCorners() {
        if (imageRect.isEmpty) return
        val insetX = imageRect.width() * 0.06f
        val insetY = imageRect.height() * 0.06f
        cornerPoints[0] = imageRect.left + insetX
        cornerPoints[1] = imageRect.top + insetY
        cornerPoints[2] = imageRect.right - insetX
        cornerPoints[3] = imageRect.top + insetY
        cornerPoints[4] = imageRect.right - insetX
        cornerPoints[5] = imageRect.bottom - insetY
        cornerPoints[6] = imageRect.left + insetX
        cornerPoints[7] = imageRect.bottom - insetY
        invalidate()
    }

    fun getCropPointsOnBitmap(): FloatArray? {
        val currentBitmap = bitmap ?: return null
        if (imageRect.width() <= 0f || imageRect.height() <= 0f) return null

        val scaleX = currentBitmap.width / imageRect.width()
        val scaleY = currentBitmap.height / imageRect.height()

        return floatArrayOf(
            (cornerPoints[0] - imageRect.left) * scaleX,
            (cornerPoints[1] - imageRect.top) * scaleY,
            (cornerPoints[2] - imageRect.left) * scaleX,
            (cornerPoints[3] - imageRect.top) * scaleY,
            (cornerPoints[4] - imageRect.left) * scaleX,
            (cornerPoints[5] - imageRect.top) * scaleY,
            (cornerPoints[6] - imageRect.left) * scaleX,
            (cornerPoints[7] - imageRect.top) * scaleY
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateImageRect()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val currentBitmap = bitmap ?: return

        canvas.drawColor(Color.parseColor("#101418"))
        canvas.drawBitmap(currentBitmap, null, imageRect, bitmapPaint)

        quadPath.reset()
        quadPath.moveTo(cornerPoints[0], cornerPoints[1])
        quadPath.lineTo(cornerPoints[2], cornerPoints[3])
        quadPath.lineTo(cornerPoints[4], cornerPoints[5])
        quadPath.lineTo(cornerPoints[6], cornerPoints[7])
        quadPath.close()

        fullPath.reset()
        fullPath.addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        fullPath.op(quadPath, Path.Op.DIFFERENCE)
        canvas.drawPath(fullPath, scrimPaint)

        canvas.drawPath(quadPath, borderPaint)
        drawGuides(canvas)
        drawHandles(canvas)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activeCornerIndex = findNearestCorner(event.x, event.y)
                return activeCornerIndex >= 0
            }

            MotionEvent.ACTION_MOVE -> {
                if (activeCornerIndex < 0) return false
                moveCorner(activeCornerIndex, event.x, event.y)
                return true
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                activeCornerIndex = -1
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun updateImageRect() {
        val currentBitmap = bitmap ?: return
        if (width == 0 || height == 0) return

        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()
        val bitmapAspect = currentBitmap.width.toFloat() / currentBitmap.height.toFloat()
        val viewAspect = viewWidth / viewHeight

        imageRect = if (bitmapAspect > viewAspect) {
            val scaledHeight = viewWidth / bitmapAspect
            val top = (viewHeight - scaledHeight) / 2f
            RectF(0f, top, viewWidth, top + scaledHeight)
        } else {
            val scaledWidth = viewHeight * bitmapAspect
            val left = (viewWidth - scaledWidth) / 2f
            RectF(left, 0f, left + scaledWidth, viewHeight)
        }

        resetCorners()
    }

    private fun drawGuides(canvas: Canvas) {
        val topLeftX = cornerPoints[0]
        val topLeftY = cornerPoints[1]
        val topRightX = cornerPoints[2]
        val topRightY = cornerPoints[3]
        val bottomRightX = cornerPoints[4]
        val bottomRightY = cornerPoints[5]
        val bottomLeftX = cornerPoints[6]
        val bottomLeftY = cornerPoints[7]

        val oneThirdTopX = lerp(topLeftX, topRightX, 1f / 3f)
        val oneThirdTopY = lerp(topLeftY, topRightY, 1f / 3f)
        val oneThirdBottomX = lerp(bottomLeftX, bottomRightX, 1f / 3f)
        val oneThirdBottomY = lerp(bottomLeftY, bottomRightY, 1f / 3f)
        val twoThirdTopX = lerp(topLeftX, topRightX, 2f / 3f)
        val twoThirdTopY = lerp(topLeftY, topRightY, 2f / 3f)
        val twoThirdBottomX = lerp(bottomLeftX, bottomRightX, 2f / 3f)
        val twoThirdBottomY = lerp(bottomLeftY, bottomRightY, 2f / 3f)

        canvas.drawLine(oneThirdTopX, oneThirdTopY, oneThirdBottomX, oneThirdBottomY, guidePaint)
        canvas.drawLine(twoThirdTopX, twoThirdTopY, twoThirdBottomX, twoThirdBottomY, guidePaint)

        val oneThirdLeftX = lerp(topLeftX, bottomLeftX, 1f / 3f)
        val oneThirdLeftY = lerp(topLeftY, bottomLeftY, 1f / 3f)
        val oneThirdRightX = lerp(topRightX, bottomRightX, 1f / 3f)
        val oneThirdRightY = lerp(topRightY, bottomRightY, 1f / 3f)
        val twoThirdLeftX = lerp(topLeftX, bottomLeftX, 2f / 3f)
        val twoThirdLeftY = lerp(topLeftY, bottomLeftY, 2f / 3f)
        val twoThirdRightX = lerp(topRightX, bottomRightX, 2f / 3f)
        val twoThirdRightY = lerp(topRightY, bottomRightY, 2f / 3f)

        canvas.drawLine(oneThirdLeftX, oneThirdLeftY, oneThirdRightX, oneThirdRightY, guidePaint)
        canvas.drawLine(twoThirdLeftX, twoThirdLeftY, twoThirdRightX, twoThirdRightY, guidePaint)
    }

    private fun drawHandles(canvas: Canvas) {
        for (i in 0 until 4) {
            val x = cornerPoints[i * 2]
            val y = cornerPoints[i * 2 + 1]
            canvas.drawCircle(x, y, handleRadius, handlePaint)
            canvas.drawCircle(x, y, handleRadius, handleStrokePaint)
        }
    }

    private fun findNearestCorner(x: Float, y: Float): Int {
        var nearest = -1
        var bestDistance = Float.MAX_VALUE
        for (i in 0 until 4) {
            val cornerX = cornerPoints[i * 2]
            val cornerY = cornerPoints[i * 2 + 1]
            val distance = hypot(x - cornerX, y - cornerY)
            if (distance < hitRadius && distance < bestDistance) {
                bestDistance = distance
                nearest = i
            }
        }
        return nearest
    }

    private fun moveCorner(cornerIndex: Int, x: Float, y: Float) {
        val constrainedX = min(max(x, imageRect.left), imageRect.right)
        val constrainedY = min(max(y, imageRect.top), imageRect.bottom)
        cornerPoints[cornerIndex * 2] = constrainedX
        cornerPoints[cornerIndex * 2 + 1] = constrainedY
        invalidate()
    }

    private fun lerp(start: Float, end: Float, fraction: Float): Float {
        return start + (end - start) * fraction
    }
}
