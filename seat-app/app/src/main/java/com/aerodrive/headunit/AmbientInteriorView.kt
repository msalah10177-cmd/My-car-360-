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
    private val splitBase = context.assets.open("ambient-split-interior.png").use { BitmapFactory.decodeStream(it) }
    private val splitSource = Rect(0, 0, splitBase.width, splitBase.height)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val splitBackground by lazy { BitmapShader(splitBase, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR) }
    private val windshield = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        moveTo(157f, 81f); cubicTo(365f, 83f, 800f, 80f, 1024f, 77f)
        lineTo(1024f, 330f); cubicTo(800f, 325f, 485f, 325f, 282f, 335f)
        lineTo(220f, 226f); close()
        addRoundRect(RectF(606f, 124f, 868f, 194f), 24f, 24f, Path.Direction.CW)
    }
    private val windshieldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val doorLights = Path().apply {
        moveTo(0f, 618f); cubicTo(34f, 597f, 69f, 577f, 99f, 561f)
        moveTo(188f, 464f); lineTo(280f, 464f)
        moveTo(617f, 463f); lineTo(1024f, 461f)
    }
    private val fullLights = Path().apply {
        moveTo(0f, 450f); cubicTo(90f, 420f, 180f, 386f, 267f, 360f)
        moveTo(323f, 306f); lineTo(390f, 306f)
        moveTo(728f, 307f); cubicTo(940f, 307f, 1150f, 304f, 1345f, 302f)
        moveTo(1402f, 360f); cubicTo(1492f, 386f, 1582f, 420f, 1672f, 450f)
    }
    private val fullConsoleRecess = Path().apply {
        moveTo(777f, 523f); lineTo(937f, 523f); lineTo(934f, 578f)
        cubicTo(920f, 589f, 895f, 593f, 857f, 593f)
        cubicTo(820f, 593f, 795f, 589f, 780f, 578f); close()
    }
    private val fullGearKnob = Path().apply { addOval(RectF(838f, 526f, 884f, 612f), Path.Direction.CW) }
    private val fullSteeringWheel = Path().apply { addOval(RectF(370f, 195f, 730f, 550f), Path.Direction.CW) }
    private val fullWheelGap = Path().apply {
        moveTo(421f, 302f); lineTo(430f, 302f); lineTo(436f, 315f); lineTo(418f, 315f); close()
    }
    private val fullWheelGapLight = Path().apply { moveTo(422f, 307f); lineTo(434f, 307f) }
    private val fullFootwellForeground = Path().apply {
        addRect(0f, 650f, 1672f, 941f, Path.Direction.CW)
        addRect(755f, 505f, 955f, 941f, Path.Direction.CW)
        addPath(fullSteeringWheel)
    }
    // Floor glow is clipped out of these so it never washes over the wheel or gear knob (artwork pixels).
    private val splitSteeringWheel = Path().apply { addOval(RectF(240f, 337f, 625f, 728f), Path.Direction.CW) }
    private val splitWheelGap = Path().apply {
        addRect(303f, 461f, 307f, 467f, Path.Direction.CW)
    }
    private val splitWheelGapLight = Path().apply { moveTo(303f, 464f); lineTo(306f, 464f) }
    private val splitGearKnob = Path().apply { addOval(RectF(727f, 710f, 782f, 802f), Path.Direction.CW) }
    // Seats and console sit in front of the footwells, so the footwell wash is clipped behind them.
    private val footwellForeground = Path().apply {
        moveTo(60f, 1536f); lineTo(88f, 1040f); cubicTo(95f, 945f, 157f, 888f, 260f, 885f)
        lineTo(580f, 885f); cubicTo(650f, 890f, 670f, 935f, 680f, 1000f)
        lineTo(680f, 1536f); close()
        addRect(642f, 700f, 853f, 1536f, Path.Direction.CW)
    }
    private val neutralPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
    }
    private val floorReflection = RadialGradient(0f, 0f, 1f,
        intArrayOf(Color.WHITE, 0xC0FFFFFF.toInt(), Color.TRANSPARENT),
        floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP)
    private val footwellWash = RadialGradient(0f, 0f, 1f,
        intArrayOf(0x65FFFFFF, 0x4AFFFFFF, 0x18FFFFFF, Color.TRANSPARENT),
        floatArrayOf(0f, .3f, .72f, 1f), Shader.TileMode.CLAMP)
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
        canvas.drawBitmap(base, null, bounds, paint)
        canvas.save()
        canvas.translate(bounds.left, bounds.top)
        canvas.scale(bounds.width() / base.width, bounds.height() / base.height)
        if (isSplitArtwork && dayMode) canvas.drawPath(windshield, windshieldPaint)
        for (zone in 0..1) {
            val intensity = warningChannel?.let { it * .5f / 255f } ?: (intensities[zone] * breathingFactor)
            val color = if (warningChannel != null) Color.rgb(255, 96, 0) else colors[zone] or Color.BLACK
            reflectionPaint.shader = floorReflection
            reflectionPaint.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
            val visibleIntensity = AmbientPreviewLayout.lightingIntensity(intensity, zone == 1)
            reflectionPaint.alpha = (visibleIntensity * 255).toInt().coerceIn(0, 255)
            if (zone == 0) {
                canvas.save()
                canvas.clipOutPath(if (isSplitArtwork) splitSteeringWheel else fullSteeringWheel)
                drawStrip(canvas, if (isSplitArtwork) doorLights else fullLights, color, visibleIntensity)
                canvas.restore()
                // The wheel mask covers the opening too; expose only the small dashboard gap.
                canvas.save()
                canvas.clipPath(if (isSplitArtwork) splitWheelGap else fullWheelGap)
                drawStrip(canvas, if (isSplitArtwork) splitWheelGapLight else fullWheelGapLight, color, visibleIntensity,
                    if (isSplitArtwork) .4f else 1f)
                canvas.restore()
            } else {
                canvas.save()
                if (isSplitArtwork) {
                    canvas.clipOutPath(splitSteeringWheel)
                    canvas.clipOutPath(splitGearKnob)
                    drawReflection(canvas, 750f, 742f, 70f, 35f)
                    canvas.clipOutPath(footwellForeground)
                    reflectionPaint.shader = footwellWash
                    drawFootwellWash(canvas, 485f, 765f, 180f, 125f)
                    drawFootwellWash(canvas, 935f, 755f, 120f, 130f)
                } else {
                    canvas.save()
                    canvas.clipPath(fullConsoleRecess)
                    canvas.clipOutPath(fullGearKnob)
                    drawReflection(canvas, 857f, 545f, 75f, 40f)
                    canvas.restore()
                    canvas.clipOutPath(fullFootwellForeground)
                    reflectionPaint.shader = footwellWash
                    drawFootwellWash(canvas, 550f, 545f, 300f, 110f)
                    drawFootwellWash(canvas, 1130f, 545f, 330f, 110f)
                }
                canvas.restore()
            }
        }
        canvas.restore()
    }

    private fun drawStrip(canvas: Canvas, path: Path, color: Int, intensity: Float, widthScale: Float = 1f) {
        lightPaint.color = color
        lightPaint.strokeWidth = 24f * widthScale
        lightPaint.alpha = (intensity * 45).toInt().coerceIn(0, 255)
        canvas.drawPath(path, lightPaint)
        lightPaint.strokeWidth = 10f * widthScale
        lightPaint.alpha = (intensity * 135).toInt().coerceIn(0, 255)
        canvas.drawPath(path, lightPaint)
        lightPaint.strokeWidth = 5f * widthScale
        lightPaint.alpha = (intensity * 255).toInt().coerceIn(0, 255)
        canvas.drawPath(path, lightPaint)
    }

    // A short soft rise under the dash and a long fall toward the floor, so it never reads as a disc.
    private fun drawFootwellWash(canvas: Canvas, x: Float, y: Float, rx: Float, ry: Float) {
        val rise = 48f
        canvas.save()
        canvas.clipRect(x - rx, y - rise, x + rx, y)
        drawReflection(canvas, x, y, rx, rise)
        canvas.restore()
        canvas.save()
        canvas.clipRect(x - rx, y, x + rx, y + ry)
        drawReflection(canvas, x, y, rx, ry)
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
