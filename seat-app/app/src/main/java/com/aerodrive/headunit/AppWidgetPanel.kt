package com.aerodrive.headunit

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.hardware.input.InputManager
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Runs another app on a virtual display shown at the right side of SEAT. Launching and
 * touch forwarding need the signature permissions of a platform-signed build.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class AppWidgetPanel(
    private val activity: Activity,
    private val onPickApp: () -> Unit,
    private val onClose: () -> Unit,
    private val onResize: (fingerScreenX: Float) -> Unit
) : LinearLayout(activity) {

    private val density = resources.displayMetrics.density
    private val title = TextView(activity)
    private val surface = SurfaceView(activity)
    private var virtualDisplay: VirtualDisplay? = null
    private var appPackage: String? = null
    private var launchPending = false

    init {
        orientation = HORIZONTAL
        setBackgroundColor(Color.BLACK)
        val handle = FrameLayout(activity).apply {
            setBackgroundColor(Color.rgb(24, 24, 27))
            contentDescription = "Drag to resize app widget"
            addView(View(activity).apply { setBackgroundColor(Color.LTGRAY) },
                FrameLayout.LayoutParams(dp(4), dp(64), Gravity.CENTER))
            setOnTouchListener { view, event ->
                view.parent.requestDisallowInterceptTouchEvent(true)
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> view.alpha = .6f
                    MotionEvent.ACTION_UP -> {
                        view.alpha = 1f
                        // Resize once on release; reflowing the 3D dashboard on every move is too slow.
                        onResize(event.rawX)
                    }
                    MotionEvent.ACTION_CANCEL -> view.alpha = 1f
                }
                true
            }
        }
        addView(handle, LayoutParams(dp(28), LayoutParams.MATCH_PARENT))

        val content = LinearLayout(activity).apply { orientation = VERTICAL }
        val header = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.rgb(24, 24, 27))
        }
        title.setTextColor(Color.WHITE)
        title.maxLines = 1
        title.setPadding(dp(12), 0, dp(8), 0)
        header.addView(title, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        header.addView(button("◀", "Back") { sendBack() })
        header.addView(button("▦", "Choose app") { onPickApp() })
        header.addView(button("✕", "Close app widget") { onClose() })
        content.addView(header, LayoutParams(LayoutParams.MATCH_PARENT, dp(44)))
        content.addView(surface, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(content, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        surface.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) = Unit

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                attach(holder, width, height)
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                virtualDisplay?.surface = null
            }
        })
        surface.setOnTouchListener { view, event ->
            view.parent.requestDisallowInterceptTouchEvent(true)
            forwardTouch(event)
            true
        }
    }

    fun show(packageName: String, label: String) {
        title.text = label
        appPackage = packageName
        launchPending = true
        launchIfReady()
    }

    fun release() {
        virtualDisplay?.release()
        virtualDisplay = null
        appPackage = null
    }

    private fun attach(holder: SurfaceHolder, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        val dpi = resources.displayMetrics.densityDpi
        val display = virtualDisplay
        if (display == null) {
            virtualDisplay = activity.getSystemService(DisplayManager::class.java).createVirtualDisplay(
                "SEAT app widget", width, height, dpi, holder.surface,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or FLAG_SUPPORTS_TOUCH
            )
            launchPending = appPackage != null
        } else {
            display.resize(width, height, dpi)
            display.surface = holder.surface
        }
        launchIfReady()
    }

    private fun launchIfReady() {
        val packageName = appPackage ?: return
        val displayId = virtualDisplay?.display?.displayId ?: return
        if (!launchPending) return
        launchPending = false
        if (activity.checkSelfPermission("android.permission.INJECT_EVENTS") != PackageManager.PERMISSION_GRANTED) {
            fail("This head unit did not grant SEAT the widget permissions")
            return
        }
        val intent = activity.packageManager.getLaunchIntentForPackage(packageName)
        if (intent == null) {
            fail("The selected app cannot be opened")
            return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        try {
            activity.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle())
        } catch (error: RuntimeException) {
            Log.e("AeroDrive", "Could not open $packageName in the widget", error)
            fail("This app could not be opened in the widget")
        }
    }

    private fun forwardTouch(event: MotionEvent) {
        val count = event.pointerCount
        // Rebuilt from view-local positions: a plain copy would inject screen coordinates.
        val properties = Array(count) { MotionEvent.PointerProperties().also { p -> event.getPointerProperties(it, p) } }
        val coords = Array(count) {
            MotionEvent.PointerCoords().also { c ->
                event.getPointerCoords(it, c)
                c.x = event.getX(it)
                c.y = event.getY(it)
            }
        }
        val copy = MotionEvent.obtain(
            event.downTime, event.eventTime, event.action, count, properties, coords,
            event.metaState, event.buttonState, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        inject(copy)
        copy.recycle()
    }

    private fun sendBack() {
        val now = SystemClock.uptimeMillis()
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            inject(KeyEvent(now, now, action, KeyEvent.KEYCODE_BACK, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0,
                InputDevice.SOURCE_KEYBOARD))
        }
    }

    private fun inject(event: InputEvent) {
        val displayId = virtualDisplay?.display?.displayId ?: return
        try {
            event.javaClass.getMethod("setDisplayId", Int::class.javaPrimitiveType).invoke(event, displayId)
            val manager = InputManager::class.java.getMethod("getInstance").invoke(null)
            InputManager::class.java
                .getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
                .invoke(manager, event, 0)
        } catch (error: ReflectiveOperationException) {
            Log.e("AeroDrive", "Widget input could not be sent", error)
        } catch (error: SecurityException) {
            Log.e("AeroDrive", "Widget input was denied", error)
        }
    }

    private fun button(symbol: String, description: String, action: () -> Unit) = TextView(context).apply {
        text = symbol
        contentDescription = description
        textSize = 18f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setOnClickListener { action() }
        layoutParams = LayoutParams(dp(48), LayoutParams.MATCH_PARENT)
    }

    private fun fail(message: String) = Toast.makeText(activity, message, Toast.LENGTH_LONG).show()

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        // Hidden DisplayManager flag, available since Android 10.
        const val FLAG_SUPPORTS_TOUCH = 1 shl 6
    }
}
