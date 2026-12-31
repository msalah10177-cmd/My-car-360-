package com.aerodrive.headunit

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.ceil

class AmbientInteriorView(context: Context, initialColor: Int, initialLevel: Int) : View(context) {
    private val nightBase = context.assets.open("ambient-base.png").use { BitmapFactory.decodeStream(it) }
    private val dayBase by lazy { context.assets.open("ambient-base-day.png").use { BitmapFactory.decodeStream(it) } }
    // Upward extensions of the wallpapers for tall panes: 1024 px wide, 600 px above the base and 74 px over it.
    private val nightSky by lazy { context.assets.open("ambient-sky.webp").use { BitmapFactory.decodeStream(it) } }
    private val daySky by lazy { context.assets.open("ambient-sky-day.webp").use { BitmapFactory.decodeStream(it) } }
    private val floor by lazy { context.assets.open("ambient-floor.webp").use { BitmapFactory.decodeStream(it) } }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fadePaint = Paint().apply {
        shader = LinearGradient(0f, 0f, 0f, 1f, Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP)
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    private val topFill = Paint()
    private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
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
    private var wallpaper: Drawable? = null
    private var wallpaperColor = Color.BLACK

    // Seen through the windshield and side windows, which are transparent in the artwork.
    fun setWallpaper(image: Drawable?, color: Int) {
        wallpaper = image
        wallpaperColor = color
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

    fun lightingBounds(viewWidth: Int = width, viewHeight: Int = height): RectF {
        val bounds = AmbientPreviewLayout.bounds(viewWidth, viewHeight, nightBase.width, nightBase.height, false)
        return RectF(bounds[0], bounds[1], bounds[2], bounds[3])
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        val bounds = lightingBounds()
        val base = if (dayMode) dayBase else nightBase
        paint.alpha = 255
        val scale = bounds.width() / 1024f
        // With a thinner bar the extension's mirror would be off screen, so the original one stays.
        val extended = bounds.top > 120f * scale
        val skyTop = bounds.top - 600f * scale
        val glassTop = if (extended) skyTop + 390f * scale else bounds.top
        drawWallpaper(canvas, RectF(bounds.left, glassTop, bounds.right, bounds.top + bounds.height() * .34f))
        // Crossfade the top of the artwork into the extension, and hide the second mirror behind its glass.
        val layer = canvas.save()
        if (extended) {
            canvas.saveLayer(bounds, null)
            val unit = bounds.width() / base.width
            canvas.clipOutRect(bounds.left + 690f * unit, bounds.top,
                bounds.left + 1010f * unit, bounds.top + 115f * unit)
        }
        canvas.drawBitmap(base, null, bounds, paint)
        if (extended) {
            canvas.translate(bounds.left, bounds.top + 30f * scale)
            canvas.scale(bounds.width(), 44f * scale)
            canvas.drawRect(0f, -1f, 1f, 1f, fadePaint)
        }
        canvas.restoreToCount(layer)
        if (extended) {
            val sky = if (dayMode) daySky else nightSky
            if (skyTop > 0f) {
                topFill.color = sky.getPixel(sky.width / 2, 0)
                canvas.drawRect(bounds.left, 0f, bounds.right, skyTop + 1f, topFill)
            }
            canvas.drawBitmap(sky, null, RectF(bounds.left, skyTop, bounds.right, bounds.top + 74f * scale), paint)
        }
        // Seats and floor continue below the wallpaper in the split pane; same artwork day and night.
        if (height - bounds.bottom > 1f) {
            val floorTop = bounds.top + 526f * scale
            canvas.drawBitmap(floor, null, RectF(bounds.left, floorTop, bounds.right, floorTop + 300f * scale), paint)
        }
        canvas.save()
        canvas.translate(bounds.left, bounds.top)
        canvas.scale(bounds.width() / base.width, bounds.height() / base.height)
        for (zone in 0..1) {
            val intensity = warningChannel?.let { it * .5f / 255f } ?: (intensities[zone] * breathingFactor)
            val color = if (warningChannel != null) Color.rgb(255, 96, 0) else colors[zone] or Color.BLACK
            reflectionPaint.shader = floorReflection
            reflectionPaint.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
            val visibleIntensity = AmbientPreviewLayout.lightingIntensity(intensity, zone == 1)
            reflectionPaint.alpha = (visibleIntensity * 255).toInt().coerceIn(0, 255)
            if (zone == 0) {
                canvas.save()
                canvas.clipOutPath(fullSteeringWheel)
                drawStrip(canvas, fullLights, color, visibleIntensity)
                canvas.restore()
                // The wheel mask covers the opening too; expose only the small dashboard gap.
                canvas.save()
                canvas.clipPath(fullWheelGap)
                drawStrip(canvas, fullWheelGapLight, color, visibleIntensity)
                canvas.restore()
            } else {
                canvas.save()
                canvas.save()
                canvas.clipPath(fullConsoleRecess)
                canvas.clipOutPath(fullGearKnob)
                drawReflection(canvas, 857f, 545f, 75f, 40f)
                canvas.restore()
                canvas.clipOutPath(fullFootwellForeground)
                reflectionPaint.shader = footwellWash
                drawFootwellWash(canvas, 550f, 545f, 300f, 110f)
                drawFootwellWash(canvas, 1130f, 545f, 330f, 110f)
                canvas.restore()
            }
        }
        canvas.restore()
    }

    private fun drawWallpaper(canvas: Canvas, area: RectF) {
        canvas.save()
        canvas.clipRect(area)
        canvas.drawColor(wallpaperColor)
        wallpaper?.let { image ->
            val crop = AmbientPreviewLayout.bounds(area.width().toInt(), area.height().toInt(),
                image.intrinsicWidth, image.intrinsicHeight, true)
            image.setBounds((area.left + crop[0]).toInt(), (area.top + crop[1]).toInt(),
                ceil(area.left + crop[2]).toInt(), ceil(area.top + crop[3]).toInt())
            image.draw(canvas)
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
