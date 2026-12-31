package com.aerodrive.headunit

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.hardware.input.InputManager
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class AppWidgetPanel(private val activity: Activity) : FrameLayout(activity) {
    private val surface = SurfaceView(activity)
    private var display: VirtualDisplay? = null
    private var visibleSurface = false
    private var widthPixels = 0
    private var heightPixels = 0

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
                display?.surface = null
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

        val densityDpi = (resources.displayMetrics.densityDpi * 1.2f).toInt()
        val target = surface.holder.surface.takeIf { visibleSurface && it.isValid }
        try {
            val current = display
            if (current == null) {
                display = activity.getSystemService(DisplayManager::class.java).createVirtualDisplay(
                    "SEAT CarLink", width, height, densityDpi, target,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or FLAG_SUPPORTS_TOUCH
                )
                val created = display
                if (created == null) {
                    Log.e("AeroDrive", "Could not create the CarLink display")
                    return false
                }
                // The head unit otherwise shows freeform windows with a title bar.
                setWindowingMode(created.display.displayId, WINDOWING_MODE_FULLSCREEN)
            } else {
                current.resize(width, height, densityDpi)
            }
            widthPixels = width
            heightPixels = height
            return true
        } catch (error: SecurityException) {
            Log.e("AeroDrive", "CarLink display permission denied", error)
        } catch (error: IllegalArgumentException) {
            Log.e("AeroDrive", "Invalid CarLink display size", error)
        }
        return false
    }

    fun launch(packageName: String): Boolean {
        val displayId = display?.display?.displayId ?: return false
        val intent = activity.packageManager.getLaunchIntentForPackage(packageName)
        if (intent == null) {
            Log.e("AeroDrive", "App is not installed: $packageName")
            return false
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle()
        // The system server can throw its own exceptions (even NPE) back through this call.
        try {
            activity.startActivity(intent, options)
        } catch (error: RuntimeException) {
            Log.e("AeroDrive", "CarLink launch failed, retrying as a window", error)
            setWindowingMode(displayId, WINDOWING_MODE_FREEFORM)
            try {
                activity.startActivity(intent, options)
            } catch (retryError: RuntimeException) {
                Log.e("AeroDrive", "CarLink display launch failed", retryError)
                return false
            }
        }
        return true
    }

    @SuppressLint("PrivateApi")
    private fun setWindowingMode(displayId: Int, mode: Int) {
        try {
            val manager = Class.forName("android.view.WindowManagerGlobal")
                .getMethod("getWindowManagerService").invoke(null)
            Class.forName("android.view.IWindowManager")
                .getMethod("setWindowingMode", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                .invoke(manager, displayId, mode)
        } catch (error: ReflectiveOperationException) {
            Log.w("AeroDrive", "Could not set the CarLink window mode", error)
        } catch (error: SecurityException) {
            Log.w("AeroDrive", "CarLink window mode denied", error)
        }
    }

    fun release() {
        display?.release()
        display = null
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
        const val WINDOWING_MODE_FULLSCREEN = 1
        const val WINDOWING_MODE_FREEFORM = 5
    }
}
