package com.aerodrive.headunit

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import android.view.GestureDetector
import android.view.MotionEvent

/**
 * UINavigationController manages all app modes and transitions:
 * - HOME: 100% GLB (default)
 * - CARPLAY: 30% GLB + 70% CarPlay (when phone connected)
 * - CAMERA: 30% GLB+Sensors + 70% Camera (when reverse triggered)
 * - AMBIENT: 30% GLB + 70% Ambient App (when ambient icon pressed)
 */
class UINavigationController(
    private val activity: Activity,
    private val mainContainer: ViewGroup
) {

    enum class AppMode {
        HOME,          // 100% GLB fullscreen
        CARPLAY,       // 30/70 split with CarPlay
        CAMERA,        // 30/70 split with camera
        AMBIENT        // 30/70 split with ambient app
    }

    private var currentMode = AppMode.HOME
    private var isCarPlayConnected = false
    private var isCameraActive = false

    // Controllers for different modes
    private var splitCameraController: SplitCameraController? = null
    private var carPlayViewController: CarPlayViewController? = null
    private var ambientViewController: AmbientViewController? = null

    // UI Elements
    private var navigationButtonsContainer: FrameLayout? = null
    private var homeButton: Button? = null
    private var carLinkButton: Button? = null

    // Broadcast receiver for CarPlay connection
    private val carPlayReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                "com.aerodrive.CARPLAY_CONNECTED" -> {
                    isCarPlayConnected = true
                    if (currentMode == AppMode.HOME) {
                        switchToMode(AppMode.CARPLAY)
                    }
                }
                "com.aerodrive.CARPLAY_DISCONNECTED" -> {
                    isCarPlayConnected = false
                    if (currentMode == AppMode.CARPLAY) {
                        switchToMode(AppMode.HOME)
                    }
                }
            }
        }
    }

    private val reverseReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                "com.aerodrive.REVERSE_TRIGGERED" -> {
                    if (!isCarPlayConnected && currentMode != AppMode.AMBIENT) {
                        switchToMode(AppMode.CAMERA)
                    }
                }
                "com.aerodrive.REVERSE_EXITED" -> {
                    if (currentMode == AppMode.CAMERA) {
                        switchToMode(AppMode.HOME)
                    }
                }
            }
        }
    }

    init {
        setupBroadcastReceivers()
    }

    private fun setupBroadcastReceivers() {
        val carPlayFilter = IntentFilter().apply {
            addAction("com.aerodrive.CARPLAY_CONNECTED")
            addAction("com.aerodrive.CARPLAY_DISCONNECTED")
        }
        ContextCompat.registerReceiver(
            activity,
            carPlayReceiver,
            carPlayFilter,
            ContextCompat.RECEIVER_EXPORTED
        )

        val reverseFilter = IntentFilter().apply {
            addAction("com.aerodrive.REVERSE_TRIGGERED")
            addAction("com.aerodrive.REVERSE_EXITED")
        }
        ContextCompat.registerReceiver(
            activity,
            reverseReceiver,
            reverseFilter,
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    fun switchToMode(newMode: AppMode) {
        if (currentMode == newMode) return

        // Clean up previous mode
        cleanupMode(currentMode)

        // Switch to new mode
        when (newMode) {
            AppMode.HOME -> showHomeMode()
            AppMode.CARPLAY -> showCarPlayMode()
            AppMode.CAMERA -> showCameraMode()
            AppMode.AMBIENT -> showAmbientMode()
        }

        currentMode = newMode
        updateNavigationButtons()
    }

    private fun cleanupMode(mode: AppMode) {
        when (mode) {
            AppMode.CAMERA -> {
                splitCameraController?.stopCamera()
                splitCameraController?.cleanup()
                splitCameraController = null
            }
            AppMode.CARPLAY -> {
                carPlayViewController?.pause()
            }
            AppMode.AMBIENT -> {
                ambientViewController?.pause()
            }
            AppMode.HOME -> {} // Nothing to clean
        }
    }

    // ============= MODE IMPLEMENTATIONS =============

    private fun showHomeMode() {
        // Clear main container
        mainContainer.removeAllViews()

        // Show only GLB (100% fullscreen)
        // The GLB view should already exist in MainActivity
        // Just make sure it's visible and fullscreen
        val glbView = activity.findViewById<View>(R.id.glb_view) ?: return
        glbView.visibility = View.VISIBLE
        
        if (glbView.parent == null) {
            mainContainer.addView(
                glbView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
    }

    private fun showCarPlayMode() {
        if (!isCarPlayConnected) return

        mainContainer.removeAllViews()

        // Create 30/70 split layout
        val screenWidth = mainContainer.width
        val screenHeight = mainContainer.height

        val appWidth = (screenWidth * 0.30).toInt()
        val carPlayWidth = screenWidth - appWidth

        // Left 30%: GLB + Car Info
        val leftContainer = FrameLayout(activity).apply {
            setBackgroundColor(0xFF1a1a1a.toInt())
        }
        mainContainer.addView(
            leftContainer,
            FrameLayout.LayoutParams(appWidth, screenHeight)
        )

        // Add GLB to left side
        val glbView = activity.findViewById<View>(R.id.glb_view)
        if (glbView?.parent != null) {
            (glbView.parent as? ViewGroup)?.removeView(glbView)
        }
        leftContainer.addView(glbView, FrameLayout.LayoutParams(appWidth, screenHeight))

        // Right 70%: CarPlay
        val rightContainer = FrameLayout(activity).apply {
            setBackgroundColor(0xFF000000.toInt())
        }

        val rightParams = FrameLayout.LayoutParams(carPlayWidth, screenHeight).apply {
            leftMargin = appWidth
        }
        mainContainer.addView(rightContainer, rightParams)

        // Initialize CarPlay view controller
        if (carPlayViewController == null) {
            carPlayViewController = CarPlayViewController(activity, rightContainer)
        }
        carPlayViewController?.resume()

        // Add navigation buttons
        addNavigationButtons(rightContainer, rightParams.width)
    }

    private fun showCameraMode() {
        mainContainer.removeAllViews()

        val screenWidth = mainContainer.width
        val screenHeight = mainContainer.height

        val appWidth = (screenWidth * 0.30).toInt()
        val cameraWidth = screenWidth - appWidth

        // Left 30%: GLB + Sensors
        val leftContainer = FrameLayout(activity).apply {
            setBackgroundColor(0xFF1a1a1a.toInt())
        }
        mainContainer.addView(
            leftContainer,
            FrameLayout.LayoutParams(appWidth, screenHeight)
        )

        // Add GLB to left side
        val glbView = activity.findViewById<View>(R.id.glb_view)
        if (glbView?.parent != null) {
            (glbView.parent as? ViewGroup)?.removeView(glbView)
        }
        leftContainer.addView(glbView, FrameLayout.LayoutParams(appWidth, screenHeight))

        // Right 70%: Camera
        val rightContainer = FrameLayout(activity).apply {
            setBackgroundColor(0xFF000000.toInt())
        }

        val rightParams = FrameLayout.LayoutParams(cameraWidth, screenHeight).apply {
            leftMargin = appWidth
        }
        mainContainer.addView(rightContainer, rightParams)

        // Initialize camera controller
        if (splitCameraController == null) {
            splitCameraController = SplitCameraController(activity, leftContainer, rightContainer)
        }
        splitCameraController?.resume()
        isCameraActive = true

        // Add navigation buttons
        addNavigationButtons(rightContainer, rightParams.width)
    }

    private fun showAmbientMode() {
        mainContainer.removeAllViews()

        val screenWidth = mainContainer.width
        val screenHeight = mainContainer.height

        val appWidth = (screenWidth * 0.30).toInt()
        val ambientWidth = screenWidth - appWidth

        // Left 30%: GLB
        val leftContainer = FrameLayout(activity).apply {
            setBackgroundColor(0xFF1a1a1a.toInt())
        }
        mainContainer.addView(
            leftContainer,
            FrameLayout.LayoutParams(appWidth, screenHeight)
        )

        // Add GLB to left side
        val glbView = activity.findViewById<View>(R.id.glb_view)
        if (glbView?.parent != null) {
            (glbView.parent as? ViewGroup)?.removeView(glbView)
        }
        leftContainer.addView(glbView, FrameLayout.LayoutParams(appWidth, screenHeight))

        // Right 70%: Ambient Light App
        val rightContainer = FrameLayout(activity).apply {
            setBackgroundColor(0xFF000000.toInt())
        }

        val rightParams = FrameLayout.LayoutParams(ambientWidth, screenHeight).apply {
            leftMargin = appWidth
        }
        mainContainer.addView(rightContainer, rightParams)

        // Initialize ambient view controller
        if (ambientViewController == null) {
            ambientViewController = AmbientViewController(activity, rightContainer)
        }
        ambientViewController?.resume()

        // Add navigation buttons
        addNavigationButtons(rightContainer, rightParams.width)
    }

    // ============= NAVIGATION BUTTONS =============

    private fun addNavigationButtons(container: ViewGroup, containerWidth: Int) {
        navigationButtonsContainer = FrameLayout(activity)

        // Home Button (bottom-left of right container)
        homeButton = Button(activity).apply {
            text = "🏠 Home"
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF333333.toInt())
            setOnClickListener {
                switchToMode(AppMode.HOME)
            }
        }

        val homeParams = FrameLayout.LayoutParams(120, 60).apply {
            bottomMargin = 20
            leftMargin = 20
            gravity = android.view.Gravity.BOTTOM or android.view.Gravity.LEFT
        }
        navigationButtonsContainer?.addView(homeButton, homeParams)

        // CarLink Button (top-right if in CarPlay mode)
        if (currentMode == AppMode.CARPLAY) {
            carLinkButton = Button(activity).apply {
                text = "🔗 CarLink"
                setTextColor(0xFFFFFFFF.toInt())
                setBackgroundColor(0xFF0066CC.toInt())
                setOnClickListener {
                    openCarLink()
                }
            }

            val carLinkParams = FrameLayout.LayoutParams(120, 60).apply {
                topMargin = 20
                rightMargin = 20
                gravity = android.view.Gravity.TOP or android.view.Gravity.RIGHT
            }
            navigationButtonsContainer?.addView(carLinkButton, carLinkParams)
        }

        container.addView(
            navigationButtonsContainer,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun updateNavigationButtons() {
        navigationButtonsContainer?.removeAllViews()
        navigationButtonsContainer = null

        val rightContainer = mainContainer.getChildAt(mainContainer.childCount - 1) as? ViewGroup
        rightContainer?.let {
            if (currentMode != AppMode.HOME) {
                addNavigationButtons(it, it.width)
            }
        }
    }

    private fun openCarLink() {
        // Open CarLink 2.0 application
        val intent = activity.packageManager.getLaunchIntentForPackage("com.carlink")
        if (intent != null) {
            activity.startActivity(intent)
        } else {
            // Show error or install prompt
            android.widget.Toast.makeText(
                activity,
                "CarLink not installed. Download from Play Store.",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    // ============= PUBLIC API =============

    fun onAmbientIconPressed() {
        switchToMode(AppMode.AMBIENT)
    }

    fun onReverseTriggered() {
        if (!isCarPlayConnected) {
            switchToMode(AppMode.CAMERA)
        }
    }

    fun onReverseExited() {
        if (currentMode == AppMode.CAMERA) {
            switchToMode(AppMode.HOME)
        }
    }

    fun onCarPlayConnected() {
        isCarPlayConnected = true
        if (currentMode == AppMode.HOME) {
            switchToMode(AppMode.CARPLAY)
        }
    }

    fun onCarPlayDisconnected() {
        isCarPlayConnected = false
        if (currentMode == AppMode.CARPLAY) {
            switchToMode(AppMode.HOME)
        }
    }

    fun getCurrentMode(): AppMode = currentMode

    fun destroy() {
        try {
            activity.unregisterReceiver(carPlayReceiver)
            activity.unregisterReceiver(reverseReceiver)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        cleanupMode(currentMode)
        mainContainer.removeAllViews()
    }
}


/**
 * Placeholder for CarPlay view controller
 * Integrate your actual CarPlay/CarLink implementation here
 */
class CarPlayViewController(val activity: Activity, val container: ViewGroup) {
    fun resume() {
        // Load CarPlay interface into container
        // For now, show placeholder
        val placeholderView = android.widget.TextView(activity).apply {
            text = "CarPlay Connected\nCarLink Ready\n\nPress CarLink button to open"
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF000000.toInt())
            gravity = android.view.Gravity.CENTER
        }
        container.addView(placeholderView, android.widget.FrameLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT
        ))
    }

    fun pause() {
        container.removeAllViews()
    }
}


/**
 * Placeholder for Ambient view controller
 * Integrate your actual ambient light app here
 */
class AmbientViewController(val activity: Activity, val container: ViewGroup) {
    fun resume() {
        // Load ambient interface into container
        // For now, show placeholder
        val placeholderView = android.widget.TextView(activity).apply {
            text = "Ambient Light Control\n\nColor: RGB(255, 100, 50)\nBrightness: 80%\n\nPress Home to exit"
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF1a1a1a.toInt())
            gravity = android.view.Gravity.CENTER
        }
        container.addView(placeholderView, android.widget.FrameLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT
        ))
    }

    fun pause() {
        container.removeAllViews()
    }
}
