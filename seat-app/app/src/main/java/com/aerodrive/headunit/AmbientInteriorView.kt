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
    private val nightBase = context.assets.open("ambient-base.png").use { BitmapFactory.decodeStream(it) }
    private val dayBase by lazy { context.assets.open("ambient-base-day.png").use { BitmapFactory.decodeStream(it) } }
    private val mask = context.assets.open("ambient-mask.png").use { BitmapFactory.decodeStream(it) }
    private val nightBackdrop by lazy { Bitmap.createScaledBitmap(nightBase, (nightBase.width / 32).coerceAtLeast(1), (nightBase.height / 32).coerceAtLeast(1), true) }
    private val dayBackdrop by lazy { Bitmap.createScaledBitmap(dayBase, nightBackdrop.width, nightBackdrop.height, true) }
    private val backdropMask by lazy { Bitmap.createScaledBitmap(mask, nightBackdrop.width, nightBackdrop.height, true) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var colors = intArrayOf(initialColor, initialColor)
    private var intensities = floatArrayOf(initialLevel.coerceIn(0, 10) / 10f, initialLevel.coerceIn(0, 10) / 10f)
    private var animator: ValueAnimator? = null
    private var warningAnimator: ValueAnimator? = null
    private var fullScreen = false
    private var dayMode = false
    private var contentHeight = 0
    private var warningChannel: Int? = null

    fun setFullScreen(fullScreen: Boolean) {
        if (this.fullScreen == fullScreen) return
        this.fullScreen = fullScreen
        invalidate()
    }

    fun setDayMode(day: Boolean) {
        if (dayMode == day) return
        dayMode = day
        invalidate()
    }

    fun setContentHeight(height: Int) {
        if (contentHeight == height) return
        contentHeight = height
        invalidate()
    }

    fun setWarningChannel(channel: Int?) {
        warningAnimator?.cancel()
        warningAnimator = null
        warningChannel = channel?.coerceIn(0, 255)
        if (channel != null) {
            val peak = channel.coerceIn(0, 255)
            warningAnimator = ValueAnimator.ofInt(0, peak).apply {
                duration = 1400
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                addUpdateListener {
                    warningChannel = it.animatedValue as Int
                    invalidate()
                }
                start()
            }
        }
        invalidate()
    }

    fun setLighting(targetColors: IntArray, targetLevels: IntArray, isOn: Boolean) {
        animator?.cancel()
        val startColors = colors.clone()
        val startIntensities = intensities.clone()
        val endIntensities = FloatArray(2) { if (isOn) targetLevels[it].coerceIn(0, 10) / 10f else 0f }
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 450
            addUpdateListener {
                val progress = it.animatedValue as Float
                for (zone in 0..1) {
                    if (startColors[zone] != targetColors[zone] && startIntensities[zone] > 0f && endIntensities[zone] > 0f) {
                        colors[zone] = if (progress < .5f) startColors[zone] else targetColors[zone]
                        intensities[zone] = if (progress < .5f) startIntensities[zone] * (1f - 2f * progress)
                            else endIntensities[zone] * (2f * progress - 1f)
                    } else {
                        colors[zone] = targetColors[zone]
                        intensities[zone] = startIntensities[zone] + (endIntensities[zone] - startIntensities[zone]) * progress
                    }
                }
                invalidate()
            }
            start()
        }
    }

    fun imageBounds(): RectF {
        val base = nightBase
        val targetHeight = if (fullScreen || contentHeight <= 0) height else contentHeight.coerceAtMost(height)
        val scale = if (fullScreen) maxOf(width.toFloat() / base.width, height.toFloat() / base.height)
            else minOf(width.toFloat() / base.width, targetHeight.toFloat() / base.height)
        val w = base.width * scale
        val h = base.height * scale
        return RectF((width - w) / 2f, (targetHeight - h) / 2f, (width + w) / 2f, (targetHeight + h) / 2f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        val base = if (dayMode) dayBase else nightBase
        val bounds = imageBounds()
        if (!fullScreen) {
            val backgroundScale = maxOf(width.toFloat() / base.width, height.toFloat() / base.height)
            val backgroundWidth = base.width * backgroundScale
            val backgroundHeight = base.height * backgroundScale
            val backgroundBounds = RectF(
                (width - backgroundWidth) / 2f, (height - backgroundHeight) / 2f,
                (width + backgroundWidth) / 2f, (height + backgroundHeight) / 2f
            )
            drawInterior(canvas, if (dayMode) dayBackdrop else nightBackdrop, backdropMask, backgroundBounds)
        }
        drawInterior(canvas, base, mask, bounds)
    }

    private fun drawInterior(canvas: Canvas, image: Bitmap, lightingMask: Bitmap, bounds: RectF) {
        paint.colorFilter = null
        paint.alpha = 255
        canvas.drawBitmap(image, null, bounds, paint)
        val floor = RectF(bounds.left + bounds.width() * .23f, bounds.top + bounds.height() * .52f,
            bounds.left + bounds.width() * .77f, bounds.bottom)
        for (zone in 0..1) {
            canvas.save()
            if (zone == 0) canvas.clipOutRect(floor) else canvas.clipRect(floor)
            paint.colorFilter = PorterDuffColorFilter(if (warningChannel != null) Color.rgb(255, 96, 0) else colors[zone] or Color.BLACK, PorterDuff.Mode.SRC_IN)
            paint.alpha = (warningChannel?.let { it * 0.5f } ?: (intensities[zone] * 255)).toInt().coerceIn(0, 255)
            canvas.drawBitmap(lightingMask, null, bounds, paint)
            canvas.restore()
        }
        paint.colorFilter = null
        paint.alpha = 255
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        warningAnimator?.cancel()
        warningAnimator = null
        super.onDetachedFromWindow()
    }
}
