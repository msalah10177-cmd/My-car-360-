package com.aerodrive.headunit

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

class AmbientInteriorView(context: Context, initialColor: Int, initialLevel: Int) : View(context) {
    private val nightBase = context.assets.open("ambient-base.png").use { BitmapFactory.decodeStream(it) }
    private val dayBase by lazy { context.assets.open("ambient-base-day.png").use { BitmapFactory.decodeStream(it) } }
    private val splitBase by lazy { context.assets.open("ambient-split-interior.png").use { BitmapFactory.decodeStream(it) } }
    private val mask = context.assets.open("ambient-mask.png").use { BitmapFactory.decodeStream(it) }
    private val splitSource by lazy { Rect(0, 0, splitBase.width, splitBase.height) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val splitBackground by lazy { BitmapShader(splitBase, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR) }
    private val windshield = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        moveTo(133f, 351f); cubicTo(220f, 346f, 345f, 346f, 423f, 351f)
        lineTo(602f, 351f); cubicTo(705f, 346f, 815f, 347f, 891f, 351f)
        lineTo(813f, 501f); cubicTo(805f, 513f, 791f, 513f, 777f, 510f)
        cubicTo(590f, 498f, 430f, 498f, 245f, 510f)
        cubicTo(229f, 512f, 218f, 510f, 211f, 497f); close()
        addRoundRect(RectF(422f, 368f, 600f, 425f), 18f, 18f, Path.Direction.CW)
    }
    private val windshieldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val doorLights = Path().apply {
        moveTo(0f, 690f); cubicTo(55f, 670f, 105f, 645f, 144f, 634f)
        moveTo(612f, 653f); cubicTo(700f, 641f, 800f, 634f, 885f, 625f)
        moveTo(900f, 654f); cubicTo(943f, 670f, 990f, 691f, 1024f, 706f)
    }
    private val floorLights = Path().apply {
        moveTo(290f, 836f); cubicTo(330f, 844f, 390f, 846f, 440f, 838f)
        moveTo(600f, 838f); cubicTo(650f, 846f, 710f, 844f, 760f, 836f)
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
        val bounds = if (isSplitArtwork) AmbientPreviewLayout.bounds(width, height, splitSource.width(), splitSource.height(), false)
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
        if (isSplitArtwork) {
            val matrix = Matrix().apply {
                setScale(bounds.width() / splitSource.width(), bounds.height() / splitSource.height())
                postTranslate(bounds.left, bounds.top)
            }
            splitBackground.setLocalMatrix(matrix)
            paint.shader = splitBackground
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.shader = null
        }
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
        if (dayMode) canvas.drawPath(windshield, windshieldPaint)
        for (zone in 0..1) {
            val path = if (zone == 0) doorLights else floorLights
            if (zone == 0) {
                lightPaint.color = Color.BLACK
                lightPaint.strokeWidth = 9f
                lightPaint.alpha = 230
                canvas.drawPath(path, lightPaint)
            }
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
