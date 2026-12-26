package com.aerodrive.headunit

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.view.View

class AmbientInteriorView(context: Context, initialColor: Int, initialLevel: Int) : View(context) {
    private val nightBase = context.assets.open("ambient-base.png").use { BitmapFactory.decodeStream(it) }
    private val dayBase by lazy { context.assets.open("ambient-base-day.png").use { BitmapFactory.decodeStream(it) } }
    private val splitBase by lazy { context.assets.open("ambient-interior-portrait.png").use { BitmapFactory.decodeStream(it) } }
    private val mask = context.assets.open("ambient-mask.png").use { BitmapFactory.decodeStream(it) }
    private val splitSource = Rect(0, 0, 984, 1598)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val doorLights = Path().apply {
        moveTo(100f, 750f); cubicTo(140f, 730f, 190f, 712f, 230f, 704f)
        moveTo(440f, 669f); cubicTo(520f, 670f, 630f, 670f, 710f, 668f)
        moveTo(754f, 704f); cubicTo(794f, 712f, 844f, 730f, 884f, 750f)
    }
    private val floorLights = Path().apply {
        moveTo(336f, 791f); cubicTo(365f, 797f, 398f, 798f, 430f, 793f)
        moveTo(554f, 793f); cubicTo(586f, 798f, 619f, 797f, 648f, 791f)
    }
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
        val bounds = if (isSplitArtwork) AmbientPreviewLayout.bounds(width, height, splitSource.width(), splitSource.height(), true)
            else AmbientPreviewLayout.bounds(width, height, nightBase.width, nightBase.height, true)
        return RectF(bounds[0], bounds[1], bounds[2], bounds[3])
    }

    fun lightingBounds(): RectF {
        return imageBounds()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        val bounds = imageBounds()
        val base = if (isSplitArtwork) splitBase else if (dayMode) dayBase else nightBase
        paint.alpha = 255
        canvas.drawBitmap(base, if (isSplitArtwork) splitSource else null, bounds, paint)
        if (!isSplitArtwork) {
            val floor = RectF(bounds.left + bounds.width() * .23f, bounds.top + bounds.height() * .52f,
                bounds.left + bounds.width() * .77f, bounds.bottom)
            for (zone in 0..1) {
                canvas.save()
                if (zone == 0) canvas.clipOutRect(floor) else canvas.clipRect(floor)
                paint.colorFilter = PorterDuffColorFilter(if (warningChannel != null) Color.rgb(255, 96, 0) else colors[zone] or Color.BLACK, PorterDuff.Mode.SRC_IN)
                paint.alpha = (warningChannel?.let { it * .5f } ?: (intensities[zone] * 255 * breathingFactor)).toInt().coerceIn(0, 255)
                canvas.drawBitmap(mask, null, bounds, paint)
                canvas.restore()
            }
            paint.colorFilter = null
            paint.alpha = 255
            return
        }
        canvas.save()
        canvas.translate(bounds.left, bounds.top)
        canvas.scale(bounds.width() / splitSource.width(), bounds.height() / splitSource.height())
        canvas.translate(-splitSource.left.toFloat(), -splitSource.top.toFloat())
        for (zone in 0..1) {
            val path = if (zone == 0) doorLights else floorLights
            val intensity = warningChannel?.let { it / 255f } ?: (intensities[zone] * breathingFactor)
            lightPaint.color = if (warningChannel != null) Color.rgb(255, 96, 0) else colors[zone] or Color.BLACK
            lightPaint.strokeWidth = 12f
            lightPaint.alpha = (intensity * 45).toInt().coerceIn(0, 255)
            canvas.drawPath(path, lightPaint)
            lightPaint.strokeWidth = 3f
            lightPaint.alpha = (intensity * 210).toInt().coerceIn(0, 255)
            canvas.drawPath(path, lightPaint)
        }
        canvas.restore()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        breathingAnimator?.cancel()
        warningAnimator?.cancel()
        warningAnimator = null
        super.onDetachedFromWindow()
    }
}
