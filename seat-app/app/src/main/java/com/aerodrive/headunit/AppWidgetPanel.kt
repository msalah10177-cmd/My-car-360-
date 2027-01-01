package com.aerodrive.headunit

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class AppWidgetPanel(private val activity: Activity) : FrameLayout(activity) {
    private val surface = SurfaceView(activity)
    private var display: VirtualDisplay? = null
    private var visibleSurface = false
    private var widthPixels = 0
    private var heightPixels = 0
    private val handler = Handler(Looper.getMainLooper())
    private val statusWorker = Executors.newSingleThreadExecutor()
    private val linkStatus = CarLinkStatus()
    private var monitoring = false
    private var monitorGeneration = 0
    private val waitingScreen = FrameLayout(activity)
    private val waitingWallpaper = ImageView(activity)
    private val checkLink = object : Runnable {
        override fun run() {
            if (!monitoring) return
            val generation = monitorGeneration
            statusWorker.execute {
                val type = readLinkType()
                handler.post {
                    if (monitoring && generation == monitorGeneration) {
                        waitingScreen.visibility = if (linkStatus.showWallpaper(type)) View.VISIBLE else View.GONE
                        handler.postDelayed(this, STATUS_INTERVAL_MS)
                    }
                }
            }
        }
    }

    init {
        setBackgroundColor(android.graphics.Color.BLACK)
        addView(surface, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        waitingScreen.visibility = View.GONE
        waitingScreen.addView(waitingWallpaper, LayoutParams(-1, -1))
        waitingWallpaper.scaleType = ImageView.ScaleType.CENTER_CROP
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0x55000000)
        }
        fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
        content.addView(ImageView(activity).apply {
            setImageResource(R.drawable.carlink_seat_logo)
            contentDescription = "SEAT"
        }, LinearLayout.LayoutParams(dp(90), dp(76)))
        content.addView(TextView(activity).apply {
            text = "Connect your phone"
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, dp(52)))
        content.addView(Button(activity).apply {
            text = "Open CarLink settings"
            setOnClickListener {
                linkStatus.reveal()
                waitingScreen.visibility = View.GONE
            }
        })
        waitingScreen.addView(content, LayoutParams(-1, -1))
        addView(waitingScreen, LayoutParams(-1, -1))
        surface.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                visibleSurface = true
                display?.surface = holder.surface
            }

            fun setWallpaper(color: Int, wallpaper: Drawable?) {
                waitingScreen.setBackgroundColor(color)
                waitingWallpaper.setImageDrawable(wallpaper)
            }

            fun monitorCarLink(enabled: Boolean) {
                if (monitoring == enabled) return
                monitoring = enabled
                monitorGeneration++
                handler.removeCallbacks(checkLink)
                if (enabled) handler.post(checkLink) else waitingScreen.visibility = View.GONE
            }

            private fun readLinkType(): Int {
                return try {
                    val process = ProcessBuilder("/system/bin/getprop", "sys.carlink.type").start()
                    if (!process.waitFor(2, TimeUnit.SECONDS)) {
                        process.destroy()
                        Log.w("AeroDrive", "CarLink status command timed out")
                        -1
                    } else {
                        val value = process.inputStream.bufferedReader().use { it.readText().trim() }
                        val type = value.toIntOrNull()
                        if (process.exitValue() != 0 || type == null || type !in 0..2) {
                            Log.w("AeroDrive", "CarLink status unavailable: $value")
                            -1
                        } else {
                            type
                        }
                    }
                } catch (error: java.io.IOException) {
                    Log.w("AeroDrive", "Cannot read CarLink status", error)
                    -1
                } catch (error: InterruptedException) {
                    Thread.currentThread().interrupt()
                    Log.w("AeroDrive", "CarLink status check interrupted", error)
                    -1
                } catch (error: SecurityException) {
                    Log.w("AeroDrive", "CarLink status access denied", error)
                    -1
                }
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
        monitorCarLink(false)
        statusWorker.shutdownNow()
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
        const val STATUS_INTERVAL_MS = 2_000L
    }
}
