package com.aerodrive.headunit

import android.content.Context
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.hardware.Camera
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.SurfaceTexture
import android.view.TextureView
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import kotlin.math.min

/**
 * Manages the 50/50 split view:
 * Left 50%: GLB 3D Model with Sensors Overlay
 * Right 50%: Camera Feed (Rear Camera)
 */
class SplitCameraController(
    private val context: Context,
    private val parentContainer: FrameLayout,
    private val onCameraClose: () -> Unit
) : TextureView.SurfaceTextureListener {

    private val tag = "SplitCamera"
    private val mainHandler = Handler(Looper.getMainLooper())
    private var camera: Camera? = null
    private var cameraId = 0

    // UI Components
    private var splitContainer: FrameLayout? = null
    private var glbContainer: FrameLayout? = null
    private var cameraContainer: FrameLayout? = null
    private var cameraTextureView: TextureView? = null
    private var sensorsOverlay: LinearLayout? = null
    private var closeCameraBtn: ImageButton? = null

    // Sensor value display
    private var speedView: TextView? = null
    private var gearView: TextView? = null
    private var tempView: TextView? = null
    private var pressureView: TextView? = null
    private var fuelView: TextView? = null
    private var oilView: TextView? = null
    private var coolantView: TextView? = null

    // Current sensor values
    private var currentSpeed = 0
    private var currentGear = "P"
    private var engineTemp = 85
    private var oilPressure = 2.1f
    private var fuelLevel = 65
    private var oilLevel = 92
    private var coolantTemp = 92

    fun initialize() {
        Log.d(tag, "Initializing split camera controller (30/70 layout)")
        
        val displayMetrics = context.resources.displayMetrics
        val screenWidth = displayMetrics.widthPixels
        val screenHeight = displayMetrics.heightPixels

        // Calculate split dimensions: 30% app / 70% CarPlay
        val appWidth = (screenWidth * 0.30).toInt()
        val carplayWidth = screenWidth - appWidth

        // Create main split container
        splitContainer = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.BLACK)
        }

        // Left 30%: GLB Container (AeroDrive App)
        glbContainer = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                appWidth,
                screenHeight
            )
            setBackgroundColor(Color.BLACK)
        }

        // Right 70%: Camera/CarPlay Container
        cameraContainer = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                carplayWidth,
                screenHeight
            ).apply {
                leftMargin = appWidth
            }
            setBackgroundColor(Color.BLACK)
        }

        Log.d(tag, "Layout: App=$appWidth (30%) | CarPlay=$carplayWidth (70%)")

        // Camera texture view
        cameraTextureView = TextureView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            surfaceTextureListener = this@SplitCameraController
        }
        cameraContainer?.addView(cameraTextureView)

        // Close button (top right of camera/CarPlay area)
        closeCameraBtn = ImageButton(context).apply {
            layoutParams = FrameLayout.LayoutParams(80, 80).apply {
                gravity = android.view.Gravity.TOP or android.view.Gravity.END
                topMargin = 12
                rightMargin = 12
            }
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setBackgroundColor(Color.TRANSPARENT)
            scaleType = ImageButton.ScaleType.CENTER_INSIDE
            setColorFilter(Color.rgb(255, 107, 107))  // Bright red
            setOnClickListener {
                closeCamera()
            }
        }
        cameraContainer?.addView(closeCameraBtn)

        // Create sensors overlay on left side
        createSensorsOverlay()

        // Add containers to split
        splitContainer?.addView(glbContainer)
        splitContainer?.addView(cameraContainer)

        // Add split container to parent
        parentContainer.addView(splitContainer)

        Log.d(tag, "Split camera initialized successfully")
    }

    private fun createSensorsOverlay() {
        // Main overlay container (vertical) - same style as ambient light
        sensorsOverlay = LinearLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.BOTTOM or android.view.Gravity.START
            setPadding(12, 12, 12, 12)
            setBackgroundColor(Color.BLACK)  // Ambient light style
        }

        // Speed Display (at bottom) - with ambient light styling
        val speedContainer = createSensorBox(
            label = "Speed",
            initialValue = "0 km/h",
            textColor = Color.GREEN,
            showBorder = true
        )
        speedView = speedContainer.second
        sensorsOverlay?.addView(speedContainer.first, 0)

        // Gear Display - with ambient light styling
        val gearContainer = createSensorBox(
            label = "Gear",
            initialValue = "P",
            textColor = Color.CYAN,
            showBorder = true
        )
        gearView = gearContainer.second
        sensorsOverlay?.addView(gearContainer.first, 1)

        // Grid of sensor readings (compact for 30% space)
        val gridLayout = GridLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 12
            }
            columnCount = 2
            rowCount = 3
        }

        // Temperature
        tempView = createGridSensorItem(gridLayout, "Temp", "85°C", Color.rgb(255, 170, 0))

        // Pressure
        pressureView = createGridSensorItem(gridLayout, "Pres", "2.1 B", Color.CYAN)

        // Fuel
        fuelView = createGridSensorItem(gridLayout, "Fuel", "65%", Color.rgb(255, 215, 0))

        // Oil
        oilView = createGridSensorItem(gridLayout, "Oil", "92%", Color.rgb(160, 82, 45))

        // Coolant
        coolantView = createGridSensorItem(gridLayout, "Cool", "92°C", Color.rgb(0, 206, 209))

        // Battery/Voltage
        createGridSensorItem(gridLayout, "Volt", "12.5V", Color.YELLOW)

        sensorsOverlay?.addView(gridLayout)
        glbContainer?.addView(sensorsOverlay)
        
        Log.d(tag, "Sensor overlay created with ambient light styling")
    }

    private fun createSensorBox(
        label: String,
        initialValue: String,
        textColor: Int,
        showBorder: Boolean = true
    ): Pair<LinearLayout, TextView> {
        val container = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 6
            }
            orientation = LinearLayout.HORIZONTAL
            setPadding(10, 10, 10, 10)
        }

        // Apply ambient light styling with border
        if (showBorder) {
            val gradientDrawable = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                setColor(Color.rgb(26, 26, 46))  // Dark background like ambient light
                setStroke(2, textColor)           // Colored border
                cornerRadius = 6f
            }
            container.background = gradientDrawable
        } else {
            container.setBackgroundColor(Color.rgb(26, 26, 46))
        }

        val labelView = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                rightMargin = 6
            }
            text = "$label:"
            setTextColor(textColor)
            textSize = 14f
        }

        val valueView = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            text = initialValue
            setTextColor(textColor)
            textSize = 14f
        }

        container.addView(labelView)
        container.addView(valueView)

        return Pair(container, valueView)
    }

    private fun createGridSensorItem(
        parent: GridLayout,
        label: String,
        initialValue: String,
        textColor: Int
    ): TextView {
        val itemContainer = LinearLayout(context).apply {
            layoutParams = GridLayout.LayoutParams().apply {
                width = 110  // Smaller for 30% space
                height = 90
                topMargin = 2
                leftMargin = 2
                rightMargin = 2
                bottomMargin = 2
            }
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setPadding(6, 6, 6, 6)
        }

        // Apply ambient light styling with border
        val gradientDrawable = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            setColor(Color.rgb(26, 26, 46))
            setStroke(1, textColor)
            cornerRadius = 4f
        }
        itemContainer.background = gradientDrawable

        val labelView = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 2
            }
            text = label
            setTextColor(textColor)
            textSize = 11f
        }

        val valueView = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            text = initialValue
            setTextColor(textColor)
            textSize = 12f
        }

        itemContainer.addView(labelView)
        itemContainer.addView(valueView)
        parent.addView(itemContainer)

        return valueView
    }

    fun updateSensorsFromCAN(jsonPayload: String) {
        try {
            val data = JSONObject(jsonPayload)
            val mainValues = data.getJSONObject("main")

            // Extract speed from main.0: actual_speed = raw_value * 2
            currentSpeed = mainValues.optInt("0", 0) * 2

            // Extract gear (reverse if active, otherwise 'D')
            currentGear = if (data.optBoolean("reverse", false)) "R" else "D"

            // Extract other sensor values (adjust indices based on your CAN mapping)
            engineTemp = mainValues.optInt("100", 85)
            oilPressure = mainValues.optInt("101", 21) / 10f
            fuelLevel = mainValues.optInt("102", 65)
            oilLevel = mainValues.optInt("103", 92)
            coolantTemp = mainValues.optInt("104", 92)

            Log.d(tag, "CAN Update: Speed=$currentSpeed km/h, Gear=$currentGear, Temp=$engineTemp°C")

            // Update UI on main thread
            mainHandler.post {
                updateSensorDisplay()
            }
        } catch (e: Exception) {
            Log.e(tag, "Failed to parse CAN data", e)
        }
    }

    private fun updateSensorDisplay() {
        try {
            // Update speed
            speedView?.text = "$currentSpeed km/h"
            speedView?.setTextColor(getSpeedColor(currentSpeed))

            // Update gear
            gearView?.text = currentGear
            gearView?.setTextColor(if (currentGear == "R") Color.RED else Color.CYAN)

            // Update temperature
            tempView?.text = "${engineTemp}°C"
            tempView?.setTextColor(getTempColor(engineTemp))

            // Update pressure
            pressureView?.text = "%.1f B".format(oilPressure)
            pressureView?.setTextColor(getPressureColor(oilPressure))

            // Update fuel
            fuelView?.text = "$fuelLevel%"
            fuelView?.setTextColor(getFuelColor(fuelLevel))

            // Update oil
            oilView?.text = "$oilLevel%"
            oilView?.setTextColor(Color.rgb(160, 82, 45))

            // Update coolant
            coolantView?.text = "${coolantTemp}°C"
            coolantView?.setTextColor(Color.rgb(0, 206, 209))

            Log.d(tag, "Sensor display updated")
        } catch (e: Exception) {
            Log.e(tag, "Failed to update sensor display", e)
        }
    }

    private fun getSpeedColor(speed: Int): Int {
        return when {
            speed > 60 -> Color.RED          // Too fast in reverse
            speed > 20 -> Color.rgb(255, 170, 0) // Orange - moderate
            else -> Color.GREEN              // Safe
        }
    }

    private fun getTempColor(temp: Int): Int {
        return when {
            temp > 110 -> Color.RED          // Overheating
            temp > 95 -> Color.rgb(255, 170, 0)  // Hot
            else -> Color.GREEN              // Normal
        }
    }

    private fun getPressureColor(pressure: Float): Int {
        return when {
            pressure < 1.5f -> Color.RED     // Low
            pressure > 3.0f -> Color.rgb(255, 170, 0)  // High
            else -> Color.CYAN               // Normal
        }
    }

    private fun getFuelColor(fuel: Int): Int {
        return when {
            fuel < 10 -> Color.RED           // Critical
            fuel < 25 -> Color.rgb(255, 170, 0)  // Low
            else -> Color.rgb(255, 215, 0)  // Normal
        }
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        Log.d(tag, "Surface texture available: ${width}x${height}")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // Try Camera2 API first
                initializeCamera2(surface)
            } else {
                // Fall back to Camera1 API
                initializeCamera1(surface)
            }
        } catch (e: Exception) {
            Log.e(tag, "Failed to initialize camera", e)
        }
    }

    private fun initializeCamera1(surface: SurfaceTexture) {
        try {
            camera = Camera.open(cameraId)
            val params = camera?.parameters
            
            // Set camera settings for rear view
            params?.setPreviewSize(1280, 720)
            params?.setPreviewFpsRange(15000, 30000)
            params?.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO
            
            camera?.parameters = params
            camera?.setPreviewTexture(surface)
            camera?.startPreview()
            
            Log.d(tag, "Camera1 initialized and preview started")
        } catch (e: Exception) {
            Log.e(tag, "Camera1 initialization failed", e)
            releaseCamera()
        }
    }

    private fun initializeCamera2(surface: SurfaceTexture) {
        // For Camera2, we would need CameraManager and proper setup
        // For now, fall back to Camera1
        initializeCamera1(surface)
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        Log.d(tag, "Surface texture size changed: ${width}x${height}")
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        Log.d(tag, "Surface texture destroyed")
        releaseCamera()
        return false
    }

    override fun onFrameAvailable(surface: SurfaceTexture) {
        // Frame is available from camera
    }

    fun show() {
        mainHandler.post {
            splitContainer?.visibility = android.view.View.VISIBLE
            Log.d(tag, "Split camera view shown")
        }
    }

    fun hide() {
        mainHandler.post {
            closeCamera()
            splitContainer?.visibility = android.view.View.GONE
            Log.d(tag, "Split camera view hidden")
        }
    }

    private fun closeCamera() {
        try {
            releaseCamera()
            mainHandler.post {
                onCameraClose()
            }
            Log.d(tag, "Camera closed")
        } catch (e: Exception) {
            Log.e(tag, "Error closing camera", e)
        }
    }

    private fun releaseCamera() {
        try {
            camera?.stopPreview()
            camera?.release()
            camera = null
            Log.d(tag, "Camera released")
        } catch (e: Exception) {
            Log.e(tag, "Error releasing camera", e)
        }
    }

    fun destroy() {
        try {
            releaseCamera()
            parentContainer.removeView(splitContainer)
            Log.d(tag, "Split camera controller destroyed")
        } catch (e: Exception) {
            Log.e(tag, "Error destroying split camera controller", e)
        }
    }
}
