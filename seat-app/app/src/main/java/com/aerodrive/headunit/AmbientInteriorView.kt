package com.aerodrive.headunit

import android.animation.ValueAnimator
import android.content.Context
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
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var color = initialColor
    private var intensity = initialLevel.coerceIn(0, 10) / 10f
    private var animator: ValueAnimator? = null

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
        val scale = maxOf(width.toFloat() / base.width, height.toFloat() / base.height)
        val w = base.width * scale
        val h = base.height * scale
        val bounds = RectF((width - w) / 2f, (height - h) / 2f, (width + w) / 2f, (height + h) / 2f)
        paint.colorFilter = null
        paint.alpha = 255
        canvas.drawBitmap(base, null, bounds, paint)
        paint.colorFilter = PorterDuffColorFilter(color or Color.BLACK, PorterDuff.Mode.SRC_IN)
        paint.alpha = (intensity * 255).toInt().coerceIn(0, 255)
        canvas.drawBitmap(mask, null, bounds, paint)
        paint.colorFilter = null
        paint.alpha = 255
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
