package com.aerodrive.headunit

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject
import java.util.ArrayDeque
import java.util.Locale
import java.util.UUID

class MainActivity : ComponentActivity() {

    private data class LaunchableApp(val packageName: String, val label: String)
    private data class BleDeviceEntry(
        val device: BluetoothDevice,
        val name: String?,
        val rssi: Int,
        val advertisedServices: List<String>
    )

    private lateinit var webView: WebView
    private lateinit var canbusManager: FytCanbusManager
    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null
    private var isWebReady: Boolean = false
    private var floatingReturnButton: View? = null
    private val bleDevices = linkedMapOf<String, BleDeviceEntry>()
    private val bleMainHandler = Handler(Looper.getMainLooper())
    private var bleScanner: BluetoothLeScanner? = null
    private var bleScanCallback: ScanCallback? = null
    @Volatile
    private var activeGatt: BluetoothGatt? = null
    @Volatile
    private var ambientWriteCharacteristic: BluetoothGattCharacteristic? = null
    @Volatile
    private var ambientNotificationsReady = false
    @Volatile
    private var reverseCameraActive = false
    
    // Split camera 50/50 view
    private var splitCameraController: SplitCameraController? = null
    
    // OpenGL Surface for Phase 1 rendering
    private var glSurfaceView: AeroDriveGLSurfaceView? = null
    
    // UI Navigation Controller for multi-mode support
    private var uiNavigationController: UINavigationController? = null
    private var mainContainer: android.widget.FrameLayout? = null
    
    private var activeBleDeviceName: String? = null
    private var ambientLightDialog: AlertDialog? = null
    private var ambientDiagnosticView: TextView? = null
    private var ambientDiagnosticMessage = "Connected; waiting for a command."
    private val ambientCommandQueue = ArrayDeque<ByteArray>()
    private var ambientCommandWritePending = false

    private val ambientServiceUuid = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
    private val ambientResponseUuid = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")
    private val ambientWriteUuid = UUID.fromString("0000ffe2-0000-1000-8000-00805f9b34fb")
    private val clientCharacteristicConfigUuid = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = fileUploadCallback
        fileUploadCallback = null
        if (callback == null) return@registerForActivityResult

        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val data = result.data
            val clipData = data?.clipData
            val uris = mutableListOf<Uri>()
            if (clipData != null) {
                for (i in 0 until clipData.itemCount) {
                    clipData.getItemAt(i)?.uri?.let { uris.add(it) }
                }
            } else {
                data?.data?.let { uris.add(it) }
            }
            callback.onReceiveValue(if (uris.isNotEmpty()) uris.toTypedArray() else null)
        } else {
            callback.onReceiveValue(null)
        }
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Permissions granted/denied — WebView Geolocation will automatically use result */ }

    private val blePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (requiredBlePermissions().all {
                ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
            }
        ) {
            startBleScan()
        } else {
            Toast.makeText(this, "Bluetooth permissions are required to scan for controllers", Toast.LENGTH_LONG).show()
        }
    }

    private val finishBleScan = Runnable {
        stopBleScan()
        showBleDevicePicker()
    }

    private val bleGattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                try {
                    if (!gatt.discoverServices()) {
                        showBleConnectionError("Could not request BLE service discovery")
                    }
                } catch (error: SecurityException) {
                    Log.e("AeroDrive", "BLE service discovery permission was denied", error)
                    showBleConnectionError("Bluetooth permission was revoked")
                }
                return
            }

            if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                clearAmbientLightSession(gatt)
                gatt.close()
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    showBleConnectionError("BLE connection failed (status $status)")
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                showBleConnectionError("BLE service discovery failed (status $status)")
                disconnectBleDevice()
                return
            }
            val characteristics = try {
                val service = gatt.getService(ambientServiceUuid)
                service?.getCharacteristic(ambientWriteUuid) to
                    service?.getCharacteristic(ambientResponseUuid)
            } catch (error: SecurityException) {
                Log.e("AeroDrive", "Unable to access discovered ambient-light service", error)
                showBleConnectionError("Bluetooth permission was revoked")
                disconnectBleDevice()
                return
            }
            val (writeCharacteristic, responseCharacteristic) = characteristics
            if (writeCharacteristic == null || responseCharacteristic == null) {
                showBleConnectionError("This device is not the Ambient Light controller (required GATT service was not found).")
                disconnectBleDevice()
                return
            }
            if (writeCharacteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE == 0) {
                showBleConnectionError("The Ambient Light controller does not support the expected BLE write mode.")
                disconnectBleDevice()
                return
            }
            if (responseCharacteristic.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY == 0) {
                showBleConnectionError("The Ambient Light controller does not support response notifications.")
                disconnectBleDevice()
                return
            }
            ambientWriteCharacteristic = writeCharacteristic
            ambientNotificationsReady = false
            val descriptor = responseCharacteristic.getDescriptor(clientCharacteristicConfigUuid)
            if (descriptor == null) {
                showBleConnectionError("The Ambient Light controller is missing its notification descriptor.")
                disconnectBleDevice()
                return
            }
            try {
                if (!gatt.setCharacteristicNotification(responseCharacteristic, true)) {
                    showBleConnectionError("Could not enable Ambient Light controller notifications.")
                    disconnectBleDevice()
                    return
                }
                val notificationStarted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeDescriptor(
                        descriptor,
                        BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    ) == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    run {
                        descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        gatt.writeDescriptor(descriptor)
                    }
                }
                if (!notificationStarted) {
                    showBleConnectionError("Could not configure Ambient Light controller notifications.")
                    disconnectBleDevice()
                }
            } catch (error: SecurityException) {
                Log.e("AeroDrive", "Unable to enable ambient-light notifications", error)
                showBleConnectionError("Bluetooth permission was revoked")
                disconnectBleDevice()
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            if (descriptor.uuid != clientCharacteristicConfigUuid || gatt !== activeGatt) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                showBleConnectionError("Could not enable controller notifications (status $status).")
                disconnectBleDevice()
                return
            }
            try {
                if (!gatt.requestMtu(255)) {
                    Log.w("AeroDrive", "Controller declined the BLE MTU request; short commands can still be sent")
                }
            } catch (error: SecurityException) {
                Log.w("AeroDrive", "Unable to request the ambient-light BLE MTU", error)
            }
            ambientNotificationsReady = true
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                showAmbientLightControls()
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (characteristic.uuid != ambientWriteUuid) return
            runOnUiThread {
                ambientCommandWritePending = false
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    Log.e("AeroDrive", "Ambient-light BLE write failed (status $status)")
                    updateAmbientDiagnostic("Write rejected (status $status)")
                    ambientCommandQueue.clear()
                    showBleConnectionError("The light controller rejected a command (status $status).")
                    return@runOnUiThread
                }
                updateAmbientDiagnostic("BLE write completed successfully.")
                writeNextAmbientCommand()
            }
        }

        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            recordAmbientNotification(characteristic.value ?: byteArrayOf())
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            recordAmbientNotification(value)
        }
    }

    inner class NativeJsBridge {
        @JavascriptInterface
        fun isNativeApk(): Boolean = true

        @JavascriptInterface
        fun isFytBound(): Boolean = canbusManager.isSyuBound

        @JavascriptInterface
        fun getCanbusJson(): String = canbusManager.buildJsonSnapshot()

        @JavascriptInterface
        fun exitApp() {
            runOnUiThread { finish() }
        }

        @JavascriptInterface
        fun openAppPicker() {
            runOnUiThread { openSavedAppOrPicker() }
        }

        @JavascriptInterface
        fun startBleDiscovery() {
            runOnUiThread { handleBleShortcut() }
        }

        @JavascriptInterface
        fun openAmbientLightMode() {
            runOnUiThread {
                showAmbientLightControls()
                // Trigger navigation to ambient mode
                uiNavigationController?.onAmbientIconPressed()
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        requestLocationPermissionsIfNeeded()

        canbusManager = FytCanbusManager(this) { jsonPayload, _ ->
            dispatchCanbusSnapshot(jsonPayload)
        }

        val assetLoader = WebViewAssetLoader.Builder()
            .setDomain("aerodrive.local")
            .addPathHandler("/") { path ->
                val clean = if (path.isEmpty() || path == "/") "index.html" else path.trimStart('/')
                try {
                    val stream = assets.open("www/$clean")
                    val headers = mapOf(
                        "Access-Control-Allow-Origin" to "*",
                        "Cache-Control" to "public, max-age=31536000"
                    )
                    WebResourceResponse(guessMimeType(clean), "UTF-8", 200, "OK", headers, stream)
                } catch (_: Exception) {
                    if (!clean.contains('.')) {
                        try {
                            WebResourceResponse("text/html", "UTF-8", assets.open("www/index.html"))
                        } catch (_: Exception) {
                            null
                        }
                    } else {
                        null
                    }
                }
            }
            .build()

        webView = WebView(this).apply {
            id = R.id.glb_view
            setBackgroundColor(Color.BLACK)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                allowFileAccess = true
                allowContentAccess = true
                setGeolocationEnabled(true)
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                cacheMode = WebSettings.LOAD_DEFAULT
                useWideViewPort = true
                loadWithOverviewMode = true
            }

            addJavascriptInterface(NativeJsBridge(), "AeroDriveNative")

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    if (request.url.host == "aerodrive.local") {
                        return assetLoader.shouldInterceptRequest(request.url)
                    }
                    return null
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    isWebReady = true
                    dispatchCanbusSnapshot(canbusManager.buildJsonSnapshot())
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onGeolocationPermissionsShowPrompt(
                    origin: String?,
                    callback: GeolocationPermissions.Callback?
                ) {
                    callback?.invoke(origin, true, false)
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    fileUploadCallback?.onReceiveValue(null)
                    fileUploadCallback = filePathCallback
                    val intent = (fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_OPEN_DOCUMENT)).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }
                    return try {
                        filePickerLauncher.launch(Intent.createChooser(intent, "Select 3D Vehicle (.glb)"))
                        true
                    } catch (error: ActivityNotFoundException) {
                        Log.w("AeroDrive", "WebView chooser unavailable; trying Android content picker", error)
                        val fallback = Intent(Intent.ACTION_GET_CONTENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                        }
                        try {
                            filePickerLauncher.launch(Intent.createChooser(fallback, "Select 3D Vehicle (.glb)"))
                            true
                        } catch (fallbackError: ActivityNotFoundException) {
                            Log.e("AeroDrive", "No file picker is available", fallbackError)
                            fileUploadCallback = null
                            filePathCallback?.onReceiveValue(null)
                            Toast.makeText(this@MainActivity, "No file picker is available", Toast.LENGTH_LONG).show()
                            true
                        }
                    }
                }
            }
        }

        // Create main container for multi-mode UI
        mainContainer = android.widget.FrameLayout(this).apply {
            id = R.id.main_container
            setBackgroundColor(Color.BLACK)
            
            // Add OpenGL Surface (Phase 1 - bottom layer)
            glSurfaceView = AeroDriveGLSurfaceView(this@MainActivity)
            addView(glSurfaceView, android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            ))
            
            // Add WebView on top
            addView(webView, android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            ))
        }
        
        setContentView(mainContainer)
        applyImmersiveFullscreen()
        
        // Initialize navigation controller
        uiNavigationController = UINavigationController(this, mainContainer!!)
        
        canbusManager.start()
        webView.loadUrl("https://aerodrive.local/index.html?v=${BuildConfig.VERSION_CODE}")
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveFullscreen()
    }

    override fun onResume() {
        super.onResume()
        removeFloatingReturnButton()
        applyImmersiveFullscreen()
        glSurfaceView?.onResume()
        webView.onResume()
        if (isWebReady) {
            dispatchCanbusSnapshot(canbusManager.buildJsonSnapshot())
        }
    }

    override fun onPause() {
        glSurfaceView?.onPause()
        webView.onPause()
        super.onPause()
    }
        bleMainHandler.removeCallbacks(finishBleScan)
        stopBleScan()
        disconnectBleDevice()
        removeFloatingReturnButton()
        canbusManager.stop()
        webView.destroy()
        uiNavigationController?.destroy()
        super.onDestroy()
    }

    private fun requestLocationPermissionsIfNeeded() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        if (fine != PackageManager.PERMISSION_GRANTED) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun requiredBlePermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    private fun requestBleDiscovery() {
        val missingPermissions = requiredBlePermissions().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missingPermissions.isNotEmpty()) {
            blePermissionLauncher.launch(missingPermissions.toTypedArray())
            return
        }
        startBleScan()
    }

    private fun handleBleShortcut() {
        if (ambientWriteCharacteristic != null) {
            showAmbientLightControls()
        } else if (activeGatt != null) {
            Toast.makeText(this, "Connecting to the light controller…", Toast.LENGTH_SHORT).show()
        } else {
            requestBleDiscovery()
        }
    }

    private fun showAmbientLightControls() {
        if (isFinishing || isDestroyed || ambientWriteCharacteristic == null || !ambientNotificationsReady) return
        if (ambientLightDialog?.isShowing == true) return

        val density = resources.displayMetrics.density
        val padding = (16 * density).toInt()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding, padding, padding)
            setBackgroundColor(Color.BLACK)
        }
        content.addView(TextView(this).apply {
            text = "Connected to ${activeBleDeviceName ?: "Ambient Light controller"}"
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(0, 0, 0, (12 * density).toInt())
        })
        ambientDiagnosticView = TextView(this).apply {
            text = ambientDiagnosticMessage
            setTextColor(Color.LTGRAY)
            textSize = 12f
            setPadding(0, 0, 0, (12 * density).toInt())
        }
        content.addView(ambientDiagnosticView)

        val powerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        powerRow.addView(Button(this).apply {
            text = "On"
            setOnClickListener { sendAmbientPower(true) }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        powerRow.addView(Button(this).apply {
            text = "Off"
            setOnClickListener { sendAmbientPower(false) }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(powerRow)

        val colorPresets = listOf(
            "Red" to Color.RED,
            "Green" to Color.GREEN,
            "Blue" to Color.BLUE,
            "Yellow" to Color.YELLOW,
            "Cyan" to Color.CYAN,
            "Purple" to Color.MAGENTA,
            "Warm white" to Color.rgb(255, 244, 214),
            "White" to Color.WHITE
        )
        colorPresets.chunked(4).forEach { rowPresets ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            rowPresets.forEach { (name, color) ->
                row.addView(Button(this).apply {
                    text = name
                    setBackgroundColor(color)
                    setTextColor(if (Color.luminance(color) < 0.55f) Color.WHITE else Color.BLACK)
                    setOnClickListener { sendAmbientColor(color) }
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            content.addView(row)
        }

        // Create a floating window that respects split-screen and full-screen modes
        ambientLightDialog = AlertDialog.Builder(this)
            .setTitle("Ambient Light Control")
            .setView(content)
            .setPositiveButton("Close", null)
            .setNegativeButton("Disconnect") { _, _ -> disconnectBleDevice() }
            .create()
            .also { dialog ->
                dialog.setOnDismissListener {
                    if (ambientLightDialog === dialog) {
                        ambientLightDialog = null
                        ambientDiagnosticView = null
                    }
                }
                // Detect current window size and adjust dialog accordingly
                val windowManager = getSystemService(WindowManager::class.java)
                val displayMetrics = resources.displayMetrics
                val screenWidth = displayMetrics.widthPixels
                val screenHeight = displayMetrics.heightPixels
                
                // Check if app is in split-screen mode (width is less than typical full-screen)
                val isInSplitScreen = screenWidth < 800 // Adjust threshold based on your devices
                
                if (isInSplitScreen) {
                    // Window mode: smaller dialog that doesn't take full screen
                    dialog.window?.apply {
                        setLayout(
                            (screenWidth * 0.95).toInt(),
                            (screenHeight * 0.6).toInt()
                        )
                        setGravity(Gravity.CENTER)
                        setBackgroundDrawable(GradientDrawable().apply {
                            setColor(Color.BLACK)
                            setStroke((2 * density).toInt(), Color.GRAY)
                            cornerRadius = (8 * density)
                        })
                    }
                } else {
                    // Full-screen mode: maximize the dialog
                    dialog.window?.apply {
                        setLayout(
                            (screenWidth * 0.98).toInt(),
                            (screenHeight * 0.95).toInt()
                        )
                        setGravity(Gravity.CENTER)
                    }
                }
                
                dialog.show()
            }
    }

    private fun updateAmbientDiagnostic(message: String) {
        ambientDiagnosticMessage = message
        runOnUiThread { ambientDiagnosticView?.text = message }
    }

    private fun recordAmbientNotification(value: ByteArray) {
        val bytes = value.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
        Log.i("AeroDrive", "Ambient-light notification: $bytes")
        updateAmbientDiagnostic("Controller response: ${bytes.ifEmpty { "(empty)" }}")
    }

    private fun sendAmbientPower(isOn: Boolean) {
        updateAmbientDiagnostic("Sending ${if (isOn) "ON" else "OFF"} command.")
        enqueueAmbientCommand(if (isOn) "2B01" else "2B00")
    }

    private fun sendAmbientColor(color: Int) {
        val command = "06" + listOf(
            Color.red(color),
            Color.green(color),
            Color.blue(color)
        ).joinToString("") {
            String.format(Locale.ROOT, "%02X", it)
        }
        updateAmbientDiagnostic("Sending color command: <$command>")
        enqueueAmbientCommand(command)
    }

    private fun enqueueAmbientCommand(hexCommand: String) {
        val framedCommand = "<$hexCommand>".toByteArray(Charsets.US_ASCII)
        runOnUiThread {
            if (activeGatt == null || ambientWriteCharacteristic == null || !ambientNotificationsReady) {
                showBleConnectionError("The light controller is disconnected")
                return@runOnUiThread
            }
            ambientCommandQueue.addLast(framedCommand)
            writeNextAmbientCommand()
        }
    }

    private fun ByteArray.toAmbientCommandString(): String =
        toString(Charsets.US_ASCII)

    private fun ByteArray.toHexString(): String =
        joinToString(" ") { "%02X".format(Locale.ROOT, it.toInt() and 0xFF) }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun writeNextAmbientCommand() {
        if (ambientCommandWritePending) return
        val gatt = activeGatt
        val characteristic = ambientWriteCharacteristic
        val command = ambientCommandQueue.pollFirst() ?: return
        if (gatt == null || characteristic == null) {
            ambientCommandQueue.clear()
            showBleConnectionError("The light controller is disconnected")
            return
        }

        try {
            val writeStarted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(
                    characteristic,
                    command,
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                ) == BluetoothStatusCodes.SUCCESS
            } else {
                characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                characteristic.value = command
                gatt.writeCharacteristic(characteristic)
            }
            if (!writeStarted) {
                updateAmbientDiagnostic("Android rejected the BLE write request.")
                showBleConnectionError("The light controller could not accept the command")
                writeNextAmbientCommand()
                return
            }
            ambientCommandWritePending = true
            Log.i(
                "AeroDrive",
                "Ambient-light BLE write submitted: ${command.toAmbientCommandString()} (${command.toHexString()})"
            )
            updateAmbientDiagnostic(
                "Write submitted: ${command.toAmbientCommandString()}; waiting for result."
            )
        } catch (error: SecurityException) {
            Log.e("AeroDrive", "Ambient-light BLE write permission was denied", error)
            ambientCommandQueue.clear()
            showBleConnectionError("Bluetooth connection permission was denied")
        }
    }

    private fun clearAmbientLightSession(gatt: BluetoothGatt) {
        if (activeGatt !== gatt) return
        activeGatt = null
        ambientWriteCharacteristic = null
        ambientNotificationsReady = false
        activeBleDeviceName = null
        runOnUiThread {
            ambientCommandQueue.clear()
            ambientCommandWritePending = false
            ambientLightDialog?.dismiss()
            ambientLightDialog = null
        }
    }

    @SuppressLint("MissingPermission")
    private fun startBleScan() {
        val bluetoothManager = getSystemService(BluetoothManager::class.java)
        val adapter = bluetoothManager?.adapter
        if (adapter == null) {
            Toast.makeText(this, "Bluetooth is not available on this device", Toast.LENGTH_LONG).show()
            return
        }
        if (!adapter.isEnabled) {
            Toast.makeText(this, "Turn on Bluetooth to scan for ambient light controllers", Toast.LENGTH_LONG).show()
            return
        }

        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            Toast.makeText(this, "BLE scanning is unavailable", Toast.LENGTH_LONG).show()
            return
        }

        bleMainHandler.removeCallbacks(finishBleScan)
        stopBleScan()
        bleDevices.clear()
        bleScanner = scanner
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val entry = BleDeviceEntry(
                    device = device,
                    name = result.scanRecord?.deviceName?.takeIf { it.isNotBlank() },
                    rssi = result.rssi,
                    advertisedServices = result.scanRecord?.serviceUuids
                        ?.map { it.uuid.toString() }
                        .orEmpty()
                )
                runOnUiThread { bleDevices[device.address] = entry }
            }

            override fun onScanFailed(errorCode: Int) {
                bleMainHandler.removeCallbacks(finishBleScan)
                runOnUiThread {
                    stopBleScan()
                    Toast.makeText(this@MainActivity, "BLE scan failed (error $errorCode)", Toast.LENGTH_LONG).show()
                }
            }
        }

        bleScanCallback = callback
        try {
            scanner.startScan(callback)
            Toast.makeText(this, "Scanning for BLE devices for 12 seconds…", Toast.LENGTH_SHORT).show()
            bleMainHandler.postDelayed(finishBleScan, BLE_SCAN_DURATION_MS)
        } catch (error: SecurityException) {
            bleScanCallback = null
            bleScanner = null
            Log.e("AeroDrive", "BLE scan permission was denied", error)
            Toast.makeText(this, "Bluetooth scan permission was denied", Toast.LENGTH_LONG).show()
        } catch (error: IllegalStateException) {
            bleScanCallback = null
            bleScanner = null
            Log.e("AeroDrive", "BLE scanning could not start", error)
            Toast.makeText(this, "BLE scanning could not start", Toast.LENGTH_LONG).show()
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopBleScan() {
        val callback = bleScanCallback ?: return
        val scanner = bleScanner
        bleScanCallback = null
        bleScanner = null
        if (scanner == null) return
        try {
            scanner.stopScan(callback)
        } catch (error: SecurityException) {
            Log.w("AeroDrive", "BLE scan permission was revoked before scanning stopped", error)
        }
    }

    private fun showBleDevicePicker() {
        val devices = bleDevices.values.sortedWith(
            compareByDescending<BleDeviceEntry> {
                it.advertisedServices.contains(ambientServiceUuid.toString())
            }.thenByDescending { it.rssi }
        )
        if (devices.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("No BLE devices found")
                .setMessage("No Bluetooth LE devices were detected. Make sure the light controller is powered on and nearby.")
                .setPositiveButton("Scan again") { _, _ -> requestBleDiscovery() }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
            return
        }

        val labels = devices.map { entry ->
            val name = entry.name ?: "Unnamed BLE device (${entry.device.address.takeLast(5)})"
            val advertised = entry.advertisedServices.firstOrNull()?.let { " · ${it.take(8)}…" }.orEmpty()
            "$name · ${entry.rssi} dBm$advertised"
        }
        AlertDialog.Builder(this)
            .setTitle("Nearby BLE devices")
            .setItems(labels.toTypedArray()) { _, index -> connectToBleDevice(devices[index]) }
            .setNeutralButton("Scan again") { _, _ -> requestBleDiscovery() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    @SuppressLint("MissingPermission")
    private fun connectToBleDevice(entry: BleDeviceEntry) {
        disconnectBleDevice()
        activeBleDeviceName = entry.name ?: "Unnamed BLE device"
        try {
            activeGatt = entry.device.connectGatt(
                this,
                false,
                bleGattCallback,
                BluetoothDevice.TRANSPORT_LE
            )
            if (activeGatt == null) {
                activeBleDeviceName = null
                Toast.makeText(this, "Could not start BLE connection", Toast.LENGTH_LONG).show()
                return
            }
            Toast.makeText(this, "Connecting to ${entry.name ?: "BLE device"}…", Toast.LENGTH_SHORT).show()
        } catch (error: SecurityException) {
            activeBleDeviceName = null
            Log.e("AeroDrive", "BLE connection permission was denied", error)
            Toast.makeText(this, "Bluetooth connection permission was denied", Toast.LENGTH_LONG).show()
        } catch (error: IllegalStateException) {
            activeBleDeviceName = null
            Log.e("AeroDrive", "BLE connection could not start", error)
            Toast.makeText(this, "BLE connection could not start", Toast.LENGTH_LONG).show()
        }
    }

    private fun formatGattServices(gatt: BluetoothGatt): String = try {
        val services = gatt.services
        if (services.isEmpty()) {
            "Connected, but the controller did not expose any GATT services."
        } else {
            buildString {
                appendLine("Services and characteristic properties:")
                services.forEach { service ->
                    appendLine(service.uuid.toString())
                    service.characteristics.forEach { characteristic ->
                        append("  ")
                        append(characteristic.uuid.toString())
                        append(" — ")
                        appendLine(characteristicProperties(characteristic.properties))
                    }
                }
            }.trim()
        }
    } catch (error: SecurityException) {
        Log.e("AeroDrive", "Unable to read discovered BLE services", error)
        "Connected, but Bluetooth permission was revoked before services could be read."
    }

    private fun characteristicProperties(properties: Int): String {
        val names = buildList {
            if (properties and BluetoothGattCharacteristic.PROPERTY_READ != 0) add("read")
            if (properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) add("write")
            if (properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) add("write-no-response")
            if (properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) add("notify")
            if (properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) add("indicate")
        }
        return names.ifEmpty { listOf("no common properties") }.joinToString()
    }

    private fun showBleConnectionError(message: String) {
        runOnUiThread {
            if (!isFinishing && !isDestroyed) {
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun disconnectBleDevice() {
        val gatt = activeGatt
        activeGatt = null
        ambientWriteCharacteristic = null
        ambientNotificationsReady = false
        activeBleDeviceName = null
        runOnUiThread {
            ambientCommandQueue.clear()
            ambientCommandWritePending = false
            ambientLightDialog?.dismiss()
            ambientLightDialog = null
        }
        if (gatt == null) return
        try {
            gatt.disconnect()
            gatt.close()
        } catch (error: SecurityException) {
            Log.w("AeroDrive", "BLE disconnect permission was denied", error)
            gatt.close()
        }
    }

    private fun dispatchCanbusSnapshot(jsonPayload: String) {
        if (!isWebReady) return
        val quoted = JSONObject.quote(jsonPayload)
        webView.evaluateJavascript(
            """
            (function(){
              try {
                var payload = JSON.parse($quoted);
                window.dispatchEvent(new CustomEvent('aerodrive:native-canbus', { detail: payload }));
                if (typeof window.setReverseCameraActive === 'function') {
                  window.setReverseCameraActive(Boolean(payload.reverse));
                }
                if (typeof window.setRenderingMode === 'function') {
                  window.setRenderingMode(payload.reverse ? 'camera-idle' : 'normal');
                }
              } catch (e) {}
            })();
            """.trimIndent(),
            null
        )
        
        // Update native reverse camera state
        val isReverse = try {
            JSONObject(jsonPayload).optBoolean("reverse", false)
        } catch (e: Exception) {
            false
        }
        
        // Update split camera sensor data if active
        if (reverseCameraActive && splitCameraController != null) {
            splitCameraController?.updateSensorsFromCAN(jsonPayload)
        }
        
        // Handle camera state transitions using navigation controller
        if (isReverse && !reverseCameraActive) {
            reverseCameraActive = true
            Handler(Looper.getMainLooper()).postDelayed({
                optimizeGpuForCamera()
                // Trigger camera mode via navigation controller
                uiNavigationController?.onReverseTriggered()
            }, 100)
        } else if (!isReverse && reverseCameraActive) {
            reverseCameraActive = false
            Handler(Looper.getMainLooper()).postDelayed({
                resumeNormalRendering()
                // Return to home mode via navigation controller
                uiNavigationController?.onReverseExited()
            }, 100)
        }
    }

    private fun showLaunchableApps() {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launcherIntent, 0)
            .asSequence()
            .mapNotNull { resolveInfo ->
                val info = resolveInfo.activityInfo ?: return@mapNotNull null
                if (info.packageName == packageName) return@mapNotNull null
                LaunchableApp(
                    packageName = info.packageName,
                    label = resolveInfo.loadLabel(packageManager).toString().ifBlank { info.packageName }
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
            .toList()

        if (apps.isEmpty()) {
            Toast.makeText(this, "No launchable apps were found", Toast.LENGTH_LONG).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Open app in floating window")
            .setItems(apps.map { it.label }.toTypedArray()) { _, index ->
                val app = apps[index]
                getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
                    .edit()
                    .putString(SELECTED_APP_PACKAGE, app.packageName)
                    .apply()
                launchAppInFreeformWindow(app)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun openSavedAppOrPicker() {
        val preferences = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
        val savedPackage = preferences.getString(SELECTED_APP_PACKAGE, null)
        if (savedPackage.isNullOrBlank()) {
            showLaunchableApps()
            return
        }

        val launchIntent = packageManager.getLaunchIntentForPackage(savedPackage)
        if (launchIntent == null) {
            preferences.edit().remove(SELECTED_APP_PACKAGE).apply()
            Toast.makeText(this, "Saved app is no longer available. Choose another app.", Toast.LENGTH_LONG).show()
            showLaunchableApps()
            return
        }

        val label = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(savedPackage, 0)).toString()
        } catch (error: PackageManager.NameNotFoundException) {
            Log.w("AeroDrive", "Saved app $savedPackage is no longer installed", error)
            preferences.edit().remove(SELECTED_APP_PACKAGE).apply()
            Toast.makeText(this, "Saved app is no longer installed. Choose another app.", Toast.LENGTH_LONG).show()
            showLaunchableApps()
            return
        }
        launchAppInFreeformWindow(LaunchableApp(savedPackage, label))
    }

    private fun launchAppInFreeformWindow(app: LaunchableApp) {
        val launchIntent = packageManager.getLaunchIntentForPackage(app.packageName)
        if (launchIntent == null) {
            Toast.makeText(this, "${app.label} cannot be launched", Toast.LENGTH_LONG).show()
            return
        }
        if (!ensureOverlayPermission() || !showFloatingReturnButton()) return

        val metrics = resources.displayMetrics
        val horizontalInset = metrics.widthPixels / 8
        val verticalInset = metrics.heightPixels / 8
        val bounds = Rect(
            horizontalInset,
            verticalInset,
            metrics.widthPixels - horizontalInset,
            metrics.heightPixels - verticalInset
        )
        val options = ActivityOptions.makeBasic().setLaunchBounds(bounds)
        try {
            startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options.toBundle())
        } catch (error: ActivityNotFoundException) {
            removeFloatingReturnButton()
            Log.w("AeroDrive", "Could not launch ${app.packageName} in a floating window", error)
            Toast.makeText(this, "Could not open ${app.label}", Toast.LENGTH_LONG).show()
        } catch (error: SecurityException) {
            removeFloatingReturnButton()
            Log.e("AeroDrive", "Not allowed to launch ${app.packageName}", error)
            Toast.makeText(this, "Could not open ${app.label}", Toast.LENGTH_LONG).show()
        }
    }

    private fun ensureOverlayPermission(): Boolean {
        if (Settings.canDrawOverlays(this)) return true

        AlertDialog.Builder(this)
            .setTitle("Allow floating return button")
            .setMessage("Allow SEAT to display a small return button over the app you open.")
            .setPositiveButton("Open settings") { _, _ ->
                try {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                } catch (error: ActivityNotFoundException) {
                    Log.e("AeroDrive", "Overlay permission settings are unavailable", error)
                    Toast.makeText(this, "Overlay permission settings are unavailable", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        return false
    }

    private fun showFloatingReturnButton(): Boolean {
        if (floatingReturnButton != null) return true
        if (!Settings.canDrawOverlays(this)) return false

        val density = resources.displayMetrics.density
        val button = TextView(this).apply {
            text = "←"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            contentDescription = "Return to SEAT"
            isClickable = true
            isFocusable = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(235, 24, 24, 27))
                setStroke((density * 1.5f).toInt(), Color.WHITE)
            }
            setOnClickListener {
                startActivity(
                    Intent(this@MainActivity, MainActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                )
            }
        }
        val params = WindowManager.LayoutParams(
            (56 * density).toInt(),
            (56 * density).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
            x = (12 * density).toInt()
        }

        return try {
            getSystemService(WindowManager::class.java).addView(button, params)
            floatingReturnButton = button
            true
        } catch (error: SecurityException) {
            Log.e("AeroDrive", "Unable to display the floating return button", error)
            Toast.makeText(this, "Could not display the return button", Toast.LENGTH_LONG).show()
            false
        } catch (error: WindowManager.BadTokenException) {
            Log.e("AeroDrive", "Unable to attach the floating return button", error)
            Toast.makeText(this, "Could not display the return button", Toast.LENGTH_LONG).show()
            false
        }
    }

    private fun removeFloatingReturnButton() {
        val button = floatingReturnButton ?: return
        floatingReturnButton = null
        try {
            getSystemService(WindowManager::class.java).removeView(button)
        } catch (error: IllegalArgumentException) {
            Log.w("AeroDrive", "Floating return button was already detached", error)
        }
    }

    @Suppress("DEPRECATION")
    private fun applyImmersiveFullscreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let { controller ->
                controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                controller.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                )
        }
    }

    private fun optimizeGpuForCamera() {
        if (!reverseCameraActive) return
        
        // Hide the WebView and show split camera view
        Handler(Looper.getMainLooper()).post {
            webView.visibility = android.view.View.GONE
            
            // Initialize split camera controller if not already done
            if (splitCameraController == null) {
                splitCameraController = SplitCameraController(
                    context = this@MainActivity,
                    parentContainer = window.decorView.findViewById(android.R.id.content),
                    onCameraClose = {
                        // Camera was closed via close button
                        reverseCameraActive = false
                        resumeNormalRendering()
                    }
                )
                splitCameraController?.initialize()
            }
            
            // Show split camera view
            splitCameraController?.show()
            
            Log.d("AeroDrive", "Split camera view activated - 50/50 mode")
        }
        
        webView.evaluateJavascript(
            """
            (function() {
              try {
                if (typeof window.unloadGLBModel === 'function') {
                  window.unloadGLBModel();
                }
                if (typeof window.setAppState === 'function') {
                  window.setAppState('camera-idle');
                }
                if (typeof window.cleanupGpuResources === 'function') {
                  window.cleanupGpuResources();
                }
                if (typeof window.hideModelScene === 'function') {
                  window.hideModelScene();
                }
              } catch (e) {
                console.error('Camera GPU optimization failed:', e);
              }
            })();
            """.trimIndent(),
            null
        )
    }

    private fun resumeNormalRendering() {
        if (reverseCameraActive) return
        
        // Hide and destroy split camera view
        Handler(Looper.getMainLooper()).post {
            splitCameraController?.hide()
            splitCameraController?.destroy()
            splitCameraController = null
            
            // Show the WebView again
            webView.visibility = android.view.View.VISIBLE
            
            Log.d("AeroDrive", "Split camera view deactivated - returning to full screen")
        }
        
        webView.evaluateJavascript(
            """
            (function() {
              try {
                if (typeof window.reloadGLBModel === 'function') {
                  window.reloadGLBModel();
                }
                if (typeof window.showModelScene === 'function') {
                  window.showModelScene();
                }
                if (typeof window.setAppState === 'function') {
                  window.setAppState('normal');
                }
                if (typeof window.dispatchEvent === 'function') {
                  window.dispatchEvent(new CustomEvent('aerodrive:camera-closed', { 
                    detail: { timestamp: Date.now() } 
                  }));
                }
              } catch (e) {
                console.error('Resume rendering failed:', e);
              }
            })();
            """.trimIndent(),
            null
        )
    }

    private companion object {
        const val APP_PREFERENCES = "aerodrive_preferences"
        const val SELECTED_APP_PACKAGE = "selected_app_package"
        const val BLE_SCAN_DURATION_MS = 12_000L
    }

    private fun guessMimeType(path: String): String {
        val lower = path.lowercase()
        return when {
            lower.endsWith(".html") -> "text/html"
            lower.endsWith(".js") || lower.endsWith(".mjs") -> "application/javascript"
            lower.endsWith(".css") -> "text/css"
            lower.endsWith(".wasm") -> "application/wasm"
            lower.endsWith(".json") -> "application/json"
            lower.endsWith(".svg") -> "image/svg+xml"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".glb") -> "model/gltf-binary"
            lower.endsWith(".gltf") -> "model/gltf+json"
            lower.endsWith(".ktx2") -> "image/ktx2"
            lower.endsWith(".woff2") -> "font/woff2"
            else -> "application/octet-stream"
        }
    }
}
