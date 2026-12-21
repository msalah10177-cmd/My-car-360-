package com.aerodrive.headunit

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.view.View

class AmbientInteriorView(context: Context, initialColor: Int, initialLevel: Int) : View(context) {
    private val base = context.assets.open("ambient-base.png").use { BitmapFactory.decodeStream(it) }
    private val mask = context.assets.open("ambient-mask.png").use { BitmapFactory.decodeStream(it) }
    private val backdropBase by lazy { Bitmap.createScaledBitmap(base, (base.width / 32).coerceAtLeast(1), (base.height / 32).coerceAtLeast(1), true) }
    private val backdropMask by lazy { Bitmap.createScaledBitmap(mask, backdropBase.width, backdropBase.height, true) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var color = initialColor
    private var intensity = initialLevel.coerceIn(0, 10) / 10f
    private var animator: ValueAnimator? = null
    private var previewTop = 0
    private var previewBottom = 0
    private var showBackdrop = false

    fun setPreviewInsets(top: Int, bottom: Int, fullScreen: Boolean) {
        if (previewTop == top && previewBottom == bottom && showBackdrop == fullScreen) return
        previewTop = top
        previewBottom = bottom
        showBackdrop = fullScreen
        invalidate()
    }

    fun setLighting(targetColor: Int, targetLevel: Int, isOn: Boolean) {
        animator?.cancel()
        val startColor = color
        val startIntensity = intensity
        val endIntensity = if (isOn) targetLevel.coerceIn(0, 10) / 10f else 0f
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 450
            addUpdateListener {
                val progress = it.animatedValue as Float
                if (startColor != targetColor && startIntensity > 0f && endIntensity > 0f) {
                    color = if (progress < .5f) startColor else targetColor
                    intensity = if (progress < .5f) startIntensity * (1f - 2f * progress)
                        else endIntensity * (2f * progress - 1f)
                } else {
                    color = targetColor
                    intensity = startIntensity + (endIntensity - startIntensity) * progress
                }
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val previewHeight = (height - previewTop - previewBottom).coerceAtLeast(1)
        val scale = minOf(width.toFloat() / base.width, previewHeight.toFloat() / base.height)
        val w = base.width * scale
        val h = base.height * scale
        val centerY = previewTop + previewHeight / 2f
        val bounds = RectF((width - w) / 2f, centerY - h / 2f, (width + w) / 2f, centerY + h / 2f)
        if (showBackdrop && w < width - 1f) {
            val backgroundScale = maxOf(width.toFloat() / base.width, height.toFloat() / base.height)
            val backgroundWidth = base.width * backgroundScale
            val backgroundHeight = base.height * backgroundScale
            val backgroundBounds = RectF(
                (width - backgroundWidth) / 2f, (height - backgroundHeight) / 2f,
                (width + backgroundWidth) / 2f, (height + backgroundHeight) / 2f
            )
            drawInterior(canvas, backdropBase, backdropMask, backgroundBounds)
        }
        drawInterior(canvas, base, mask, bounds)
    }

    private fun drawInterior(canvas: Canvas, image: Bitmap, lightingMask: Bitmap, bounds: RectF) {
        paint.colorFilter = null
        paint.alpha = 255
        canvas.drawBitmap(image, null, bounds, paint)
        paint.colorFilter = PorterDuffColorFilter(color or Color.BLACK, PorterDuff.Mode.SRC_IN)
        paint.alpha = (intensity * 255).toInt().coerceIn(0, 255)
        canvas.drawBitmap(lightingMask, null, bounds, paint)
        paint.colorFilter = null
        paint.alpha = 255
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
