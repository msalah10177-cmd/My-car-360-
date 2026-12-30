package com.aerodrive.headunit

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.hardware.input.InputManager
import android.media.ImageReader
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout

// The head unit otherwise opens apps as freeform windows with a title bar.
internal fun fullscreenLaunchOptions(displayId: Int): Bundle =
    ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle().apply {
        putInt("android.activity.windowingMode", 1)
    }

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class AppWidgetPanel(private val activity: Activity) : FrameLayout(activity) {
    private val surface = SurfaceView(activity)
    private var display: VirtualDisplay? = null
    private var backgroundFrames: ImageReader? = null
    private var visibleSurface = false
    private var widthPixels = 0
    private var heightPixels = 0
    private val frameThread = HandlerThread("seat-carlink-frames").apply { start() }
    private val frameHandler = Handler(frameThread.looper)

    init {
        setBackgroundColor(android.graphics.Color.BLACK)
        addView(surface, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        surface.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                visibleSurface = true
                display?.surface = holder.surface
            }

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                visibleSurface = true
                display?.surface = holder.surface
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                visibleSurface = false
                display?.surface = backgroundFrames?.surface
            }
        })
        surface.setOnTouchListener { view, event ->
            view.parent.requestDisallowInterceptTouchEvent(true)
            forwardTouch(event)
            true
        }
    }

    fun prepare(width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0) return false
        if (display != null && widthPixels == width && heightPixels == height) return true

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({
            try {
                it.acquireLatestImage()?.close()
            } catch (error: IllegalStateException) {
                Log.d("AeroDrive", "CarLink background frame reader closed", error)
            }
        }, frameHandler)
        val densityDpi = (resources.displayMetrics.densityDpi * 1.2f).toInt()
        try {
            val current = display
            if (current == null) {
                display = activity.getSystemService(DisplayManager::class.java).createVirtualDisplay(
                    "SEAT CarLink", width, height, densityDpi, reader.surface,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or FLAG_SUPPORTS_TOUCH
                )
                if (display == null) {
                    Log.e("AeroDrive", "Could not create the CarLink display")
                    display?.surface = backgroundFrames?.surface
                    reader.close()
                    return false
                }
            } else {
                current.surface = reader.surface
                current.resize(width, height, densityDpi)
            }
            val oldReader = backgroundFrames
            backgroundFrames = reader
            widthPixels = width
            heightPixels = height
            if (visibleSurface && surface.holder.surface.isValid) display?.surface = surface.holder.surface
            oldReader?.close()
            return true
        } catch (error: SecurityException) {
            Log.e("AeroDrive", "CarLink display permission denied", error)
        } catch (error: IllegalArgumentException) {
            Log.e("AeroDrive", "Invalid CarLink display size", error)
        }
        reader.close()
        return false
    }

    fun launch(packageName: String) {
        val displayId = display?.display?.displayId ?: return
        val intent = activity.packageManager.getLaunchIntentForPackage(packageName)
        if (intent == null) {
            Log.e("AeroDrive", "CarLink is not installed: $packageName")
            return
        }
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activity.startActivity(intent, fullscreenLaunchOptions(displayId))
        } catch (error: ActivityNotFoundException) {
            Log.e("AeroDrive", "CarLink activity is unavailable", error)
        } catch (error: SecurityException) {
            Log.e("AeroDrive", "CarLink display launch denied", error)
        } catch (error: IllegalArgumentException) {
            Log.e("AeroDrive", "CarLink display launch failed", error)
        }
    }

    fun release() {
        display?.release()
        display = null
        backgroundFrames?.close()
        backgroundFrames = null
        frameThread.quitSafely()
    }

    private fun forwardTouch(event: MotionEvent) {
        val displayId = display?.display?.displayId ?: return
        val properties = Array(event.pointerCount) { MotionEvent.PointerProperties().also { p -> event.getPointerProperties(it, p) } }
        val coords = Array(event.pointerCount) { MotionEvent.PointerCoords().also { c -> event.getPointerCoords(it, c) } }
        val copy = MotionEvent.obtain(
            event.downTime, event.eventTime, event.action, event.pointerCount, properties, coords,
            event.metaState, event.buttonState, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        try {
            copy.javaClass.getMethod("setDisplayId", Int::class.javaPrimitiveType).invoke(copy, displayId)
            val manager = InputManager::class.java.getMethod("getInstance").invoke(null)
            val injected = InputManager::class.java
                .getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
                .invoke(manager, copy, 0)
            if (injected != true) Log.w("AeroDrive", "CarLink touch injection failed")
        } catch (error: ReflectiveOperationException) {
            Log.e("AeroDrive", "CarLink touch could not be sent", error)
        } catch (error: SecurityException) {
            Log.e("AeroDrive", "CarLink touch denied", error)
        } finally {
            copy.recycle()
        }
    }

    private companion object {
        const val FLAG_SUPPORTS_TOUCH = 1 shl 6
    }
}
