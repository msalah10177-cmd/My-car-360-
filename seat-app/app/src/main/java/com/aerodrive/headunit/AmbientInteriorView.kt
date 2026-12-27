package com.aerodrive.headunit

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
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
        moveTo(0f, 690f); cubicTo(35f, 675f, 75f, 659f, 104f, 650f)
        moveTo(145f, 606f); lineTo(193f, 606f)
        moveTo(434f, 600f); cubicTo(580f, 600f, 740f, 600f, 884f, 600f)
        moveTo(942f, 654f); cubicTo(970f, 666f, 998f, 681f, 1024f, 693f)
    }
    private val bakedLights = Path().apply {
        moveTo(0f, 690f); cubicTo(35f, 675f, 75f, 659f, 104f, 650f)
        moveTo(612f, 653f); cubicTo(700f, 641f, 800f, 634f, 885f, 625f)
        moveTo(942f, 654f); cubicTo(970f, 666f, 998f, 681f, 1024f, 693f)
    }
    private val neutralLightArea = Path().also {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 28f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }.getFillPath(bakedLights, it)
    }
    private val neutralSplitLightArea = Path().apply {
        moveTo(0f, 630f); lineTo(115f, 610f); lineTo(160f, 645f); lineTo(160f, 770f); lineTo(0f, 820f); close()
        moveTo(880f, 610f); lineTo(1024f, 635f); lineTo(1024f, 820f); lineTo(875f, 770f); lineTo(865f, 645f); close()
        moveTo(600f, 610f); lineTo(895f, 600f); lineTo(900f, 675f); lineTo(600f, 675f); close()
        addRect(140f, 585f, 185f, 635f, Path.Direction.CW)
    }
    private val neutralFullLightArea = Path().apply {
        moveTo(0f, 360f); lineTo(285f, 300f); lineTo(300f, 375f); lineTo(0f, 500f); close()
        moveTo(1387f, 300f); lineTo(1672f, 360f); lineTo(1672f, 500f); lineTo(1372f, 375f); close()
        addRect(310f, 292f, 370f, 345f, Path.Direction.CW)
        addRect(725f, 286f, 1360f, 324f, Path.Direction.CW)
        addRect(990f, 324f, 1360f, 355f, Path.Direction.CW)
    }
    private val neutralPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
    }
    private val doorReflection = RadialGradient(0f, 0f, 1f,
        intArrayOf(0xD8FFFFFF.toInt(), 0x80FFFFFF.toInt(), Color.TRANSPARENT),
        floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP)
    private val floorReflection = RadialGradient(0f, 0f, 1f,
        intArrayOf(Color.WHITE, 0xC0FFFFFF.toInt(), Color.TRANSPARENT),
        floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP)
    private val reflectionPaint = Paint(Paint.ANTI_ALIAS_FLAG)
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
            paint.colorFilter = neutralPaint.colorFilter
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.shader = null
            paint.colorFilter = null
        }
        canvas.drawBitmap(base, if (isSplitArtwork) splitSource else null, bounds, paint)
        if (!isSplitArtwork) {
            canvas.save()
            canvas.translate(bounds.left, bounds.top)
            canvas.scale(bounds.width() / 1672f, bounds.height() / 941f)
            canvas.clipPath(neutralFullLightArea)
            canvas.drawBitmap(base, null, RectF(0f, 0f, 1672f, 941f), neutralPaint)
            canvas.restore()
            val floor = RectF(bounds.left + bounds.width() * .23f, bounds.top + bounds.height() * .52f,
                bounds.left + bounds.width() * .77f, bounds.bottom)
            for (zone in 0..1) {
                canvas.save()
                if (zone == 0) {
                    canvas.clipOutRect(floor)
                    val pocketTop = bounds.top + bounds.height() * .60f
                    val pocketBottom = bounds.top + bounds.height() * .82f
                    canvas.clipOutRect(bounds.left, pocketTop, floor.left, pocketBottom)
                    canvas.clipOutRect(floor.right, pocketTop, bounds.right, pocketBottom)
                } else canvas.clipRect(floor)
                val color = if (warningChannel != null) Color.rgb(255, 96, 0) else colors[zone] or Color.BLACK
                val intensity = warningChannel?.let { it * .5f / 255f } ?: (intensities[zone] * breathingFactor)
                val visibleIntensity = AmbientPreviewLayout.lightingIntensity(intensity, zone == 1)
                paint.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
                paint.alpha = (visibleIntensity * 255).toInt().coerceIn(0, 255)
                canvas.drawBitmap(mask, null, bounds, paint)
                paint.alpha = (paint.alpha * (if (zone == 1) .65f else .35f)).toInt()
                canvas.drawBitmap(mask, null, bounds, paint)
                if (zone == 1) {
                    reflectionPaint.shader = floorReflection
                    reflectionPaint.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
                    reflectionPaint.alpha = (visibleIntensity * 255).toInt().coerceIn(0, 255)
                    drawReflection(canvas, bounds.left + bounds.width() * .35f, bounds.top + bounds.height() * .62f, bounds.width() * .095f, bounds.height() * .10f)
                    drawReflection(canvas, bounds.left + bounds.width() * .65f, bounds.top + bounds.height() * .62f, bounds.width() * .095f, bounds.height() * .10f)
                }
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
        canvas.save()
        canvas.clipPath(neutralLightArea)
        canvas.drawBitmap(splitBase, 0f, 0f, neutralPaint)
        canvas.restore()
        canvas.save()
        canvas.clipPath(neutralSplitLightArea)
        canvas.drawBitmap(splitBase, 0f, 0f, neutralPaint)
        canvas.restore()
        for (zone in 0..1) {
            val intensity = warningChannel?.let { it * .5f / 255f } ?: (intensities[zone] * breathingFactor)
            val color = if (warningChannel != null) Color.rgb(255, 96, 0) else colors[zone] or Color.BLACK
            reflectionPaint.shader = if (zone == 0) doorReflection else floorReflection
            reflectionPaint.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
            val visibleIntensity = AmbientPreviewLayout.lightingIntensity(intensity, zone == 1)
            reflectionPaint.alpha = (visibleIntensity * 255).toInt().coerceIn(0, 255)
            if (zone == 0) {
                lightPaint.color = color
                lightPaint.strokeWidth = 24f
                lightPaint.alpha = (visibleIntensity * 45).toInt().coerceIn(0, 255)
                canvas.drawPath(doorLights, lightPaint)
                lightPaint.strokeWidth = 10f
                lightPaint.alpha = (visibleIntensity * 135).toInt().coerceIn(0, 255)
                canvas.drawPath(doorLights, lightPaint)
                lightPaint.strokeWidth = 5f
                lightPaint.alpha = (visibleIntensity * 255).toInt().coerceIn(0, 255)
                canvas.drawPath(doorLights, lightPaint)
                drawReflection(canvas, 104f, 680f, 45f, 35f)
                drawReflection(canvas, 920f, 680f, 45f, 35f)
            } else {
                drawReflection(canvas, 355f, 817f, 100f, 60f)
                drawReflection(canvas, 690f, 817f, 100f, 60f)
                drawReflection(canvas, 514f, 792f, 65f, 72f)
            }
        }
        canvas.restore()
    }

    private fun drawReflection(canvas: Canvas, x: Float, y: Float, rx: Float, ry: Float) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(rx, ry)
        canvas.drawCircle(0f, 0f, 1f, reflectionPaint)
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
