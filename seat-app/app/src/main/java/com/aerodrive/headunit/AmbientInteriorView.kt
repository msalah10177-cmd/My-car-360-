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
    private val splitBase by lazy { context.assets.open("ambient-base-split.png").use { BitmapFactory.decodeStream(it) } }
    private val mask = context.assets.open("ambient-mask.png").use { BitmapFactory.decodeStream(it) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var colors = intArrayOf(initialColor, initialColor)
    private var intensities = floatArrayOf(initialLevel.coerceIn(0, 10) / 10f, initialLevel.coerceIn(0, 10) / 10f)
    private var animator: ValueAnimator? = null
    private var warningAnimator: ValueAnimator? = null
    private var breathingAnimator: ValueAnimator? = null
    private var breathingFactor = 1f
    private var dayMode = false
    private var warningChannel: Int? = null
    var isSplitArtwork = false
        private set

    fun setSplitArtwork(split: Boolean) {
        if (isSplitArtwork == split) return
        isSplitArtwork = split
        invalidate()
    }

    fun setDayMode(day: Boolean) {
        if (dayMode == day) return
        dayMode = day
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

    fun setBreathing(enabled: Boolean) {
        breathingAnimator?.cancel()
        breathingAnimator = null
        breathingFactor = 1f
        if (enabled) {
            breathingAnimator = ValueAnimator.ofFloat(.15f, 1f).apply {
                duration = 1400
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                addUpdateListener {
                    breathingFactor = it.animatedValue as Float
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
        val base = if (isSplitArtwork) splitBase else nightBase
        val bounds = AmbientPreviewLayout.bounds(width, height, base.width, base.height, true)
        return RectF(bounds[0], bounds[1], bounds[2], bounds[3])
    }

    fun lightingBounds(): RectF {
        val bounds = imageBounds()
        if (!isSplitArtwork) return bounds
        val mapped = AmbientPreviewLayout.splitMaskBounds(bounds.left, bounds.top, bounds.right, bounds.bottom)
        return RectF(mapped[0], mapped[1], mapped[2], mapped[3])
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        val base = if (isSplitArtwork) splitBase else if (dayMode) dayBase else nightBase
        val bounds = imageBounds()
        drawInterior(canvas, base, mask, bounds, lightingBounds())
    }

    private fun drawInterior(canvas: Canvas, image: Bitmap, lightingMask: Bitmap, bounds: RectF, maskBounds: RectF) {
        paint.colorFilter = null
        paint.alpha = 255
        canvas.drawBitmap(image, null, bounds, paint)
        val floor = RectF(maskBounds.left + maskBounds.width() * .23f, maskBounds.top + maskBounds.height() * .52f,
            maskBounds.left + maskBounds.width() * .77f, maskBounds.bottom)
        for (zone in 0..1) {
            canvas.save()
            if (zone == 0) canvas.clipOutRect(floor) else canvas.clipRect(floor)
            paint.colorFilter = PorterDuffColorFilter(if (warningChannel != null) Color.rgb(255, 96, 0) else colors[zone] or Color.BLACK, PorterDuff.Mode.SRC_IN)
            paint.alpha = (warningChannel?.let { it * 0.5f } ?: (intensities[zone] * 255 * breathingFactor)).toInt().coerceIn(0, 255)
            canvas.drawBitmap(lightingMask, null, maskBounds, paint)
            canvas.restore()
        }
        paint.colorFilter = null
        paint.alpha = 255
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        breathingAnimator?.cancel()
        warningAnimator?.cancel()
        warningAnimator = null
        super.onDetachedFromWindow()
    }
}
