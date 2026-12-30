package com.aerodrive.headunit

import android.Manifest
import android.annotation.SuppressLint
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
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
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.Display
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
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.widget.ToggleButton
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject
import java.util.ArrayDeque
import java.util.Calendar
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
    private lateinit var appLayout: FrameLayout
    private lateinit var canbusManager: FytCanbusManager
    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null
    private var isWebReady: Boolean = false
    private var sceneActive = false
    private var activityStarted = false
    private var reverseActive = false
    private var floatingReturnButton: View? = null
    private var appWidget: AppWidgetPanel? = null
    private val bleDevices = linkedMapOf<String, BleDeviceEntry>()
    private val bleMainHandler = Handler(Looper.getMainLooper())
    private val screenWakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF, FYT_ACC_OFF -> {
                    screenWasOff = true
                    cancelWakeCheck()
                }
                Intent.ACTION_SCREEN_ON, FYT_ACC_ON -> {
                    if (activityStarted) recoverFromWake()
                    scheduleAmbientRestore()
                }
            }
        }
    }
    private var screenWasOff = false
    private val wakeHandler = Handler(Looper.getMainLooper())
    private var wakeRecoveryStep = 0
    @Volatile
    private var wakeFramePending = false
    private val hideBarsAfterWake = Runnable {
        applyImmersiveFullscreen()
        webView.requestLayout()
        webView.invalidate()
    }
    // After sleep the window can keep showing a stale frame while touches still work. Leaving the
    // app and coming back fixes it, so do the same here: drop the window surface and build a new one.
    private val dropSurfaceAfterWake = Runnable {
        if (!activityStarted || !getSystemService(PowerManager::class.java).isInteractive) return@Runnable
        setSceneActive(false)
        webView.onPause()
        window.decorView.visibility = View.INVISIBLE
        scheduleWakeSurfaceRestore()
    }
    private val restoreSurfaceAfterWake: Runnable = Runnable {
        window.decorView.visibility = View.VISIBLE
        webView.onResume()
        applyImmersiveFullscreen()
        if (activityStarted) {
            setSceneActive(true)
            recoverVisibleWebView()
            scheduleWakeProbe()
        }
    }
    private val probeWakeFrame = Runnable {
        wakeFramePending = true
        webView.evaluateJavascript("requestAnimationFrame(() => window.AeroDriveNative.onRendererFrame());", null)
        scheduleWakeCheck()
    }
    // Reload, then recreate, at most once each per wake so recovery can never loop.
    private val checkWakeFrame: Runnable = Runnable {
        if (!wakeFramePending || !activityStarted || !getSystemService(PowerManager::class.java).isInteractive) return@Runnable
        Log.w("AeroDrive", "No frame after wake; recovery step $wakeRecoveryStep")
        if (wakeRecoveryStep++ == 0) {
            webView.reload()
            wakeHandler.postDelayed(probeWakeFrame, WAKE_FRAME_TIMEOUT_MS)
        } else {
            recreate()
        }
    }

    private fun cancelWakeCheck() {
        wakeFramePending = false
        wakeHandler.removeCallbacks(probeWakeFrame)
        wakeHandler.removeCallbacks(checkWakeFrame)
        wakeHandler.removeCallbacks(dropSurfaceAfterWake)
        wakeHandler.removeCallbacks(restoreSurfaceAfterWake)
        if (window.decorView.visibility != View.VISIBLE) {
            window.decorView.visibility = View.VISIBLE
            if (::webView.isInitialized) webView.onResume()
        }
    }

    private fun scheduleWakeSurfaceRestore() = wakeHandler.postDelayed(restoreSurfaceAfterWake, WAKE_SURFACE_GAP_MS)
    private fun scheduleWakeProbe() = wakeHandler.postDelayed(probeWakeFrame, WAKE_PROBE_DELAY_MS)
    private fun scheduleWakeCheck() = wakeHandler.postDelayed(checkWakeFrame, WAKE_FRAME_TIMEOUT_MS)

    @Suppress("DEPRECATION")
    private fun recoverFromWake() {
        if (!::webView.isInitialized) return
        screenWasOff = false
        cancelWakeCheck()
        wakeRecoveryStep = 0
        // Showing and re-hiding the system bars forces the same window re-layout as opening the toolbar.
        if (isFullScreenWindow() != false) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.insetsController?.show(WindowInsets.Type.systemBars())
            } else {
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            }
            wakeHandler.removeCallbacks(hideBarsAfterWake)
            wakeHandler.postDelayed(hideBarsAfterWake, WAKE_BARS_VISIBLE_MS)
        }
        setSceneActive(true)
        recoverVisibleWebView()
        // Delayed and re-armed so several wake signals rebuild the surface only once.
        wakeHandler.removeCallbacks(dropSurfaceAfterWake)
        wakeHandler.postDelayed(dropSurfaceAfterWake, WAKE_SURFACE_DELAY_MS)
    }

    private val applyAmbientRestore = Runnable { restoreAmbientState() }
    private val applyAmbientRestoreAgain = Runnable { restoreAmbientState() }
    private var ambientWarningRestoreAttempts = 0

    // A controller that lost power comes back dark, so send the saved state twice while it boots.
    private fun scheduleAmbientRestore() {
        bleMainHandler.removeCallbacks(applyAmbientRestore)
        bleMainHandler.removeCallbacks(applyAmbientRestoreAgain)
        bleMainHandler.postDelayed(applyAmbientRestore, AMBIENT_RESTORE_DELAY_MS)
        bleMainHandler.postDelayed(applyAmbientRestoreAgain, AMBIENT_RESTORE_REPEAT_MS)
    }

    private fun restoreAmbientState() {
        if (activeGatt == null || ambientWriteCharacteristic == null || !ambientNotificationsReady) return
        val preferences = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
        if (preferences.getBoolean(AMBIENT_WARNING_RESTORE, false)) {
            restoreAmbientAfterWarning()
            return
        }
        if (ambientWarningRunning || ambientWarningRestoring || ambientSliderEditing) return
        val power = preferences.getBoolean(AMBIENT_USER_POWER, true)
        preferences.edit().putBoolean(AMBIENT_PREVIEW_POWER, power).apply()
        sendAmbientPower(power)
        if (!power) return
        val fallbackColor = preferences.getInt(SELECTED_BLE_COLOR, Color.WHITE)
        enqueueAmbientColor(preferences.getInt(AMBIENT_ZONE1_COLOR, fallbackColor), "10")
        enqueueAmbientColor(preferences.getInt(AMBIENT_ZONE2_COLOR, fallbackColor), "09")
        if (preferences.getBoolean(AMBIENT_AUTO_BRIGHTNESS, true)) {
            lastAutoBrightnessPeriod = defaultAmbientBrightness() == 10
            sendAmbientBrightness(defaultAmbientBrightness())
        } else {
            for (zone in 0..1) {
                val saved = preferences.getInt(if (zone == 0) AMBIENT_ZONE1_LEVEL else AMBIENT_ZONE2_LEVEL, 0)
                sendAmbientZoneBrightness(if (saved > 0) saved else defaultAmbientBrightness(), zone, false)
            }
        }
        val generation = ambientControllerGeneration
        if (generation == null) {
            enqueueAmbientCommand("0A01")
        } else {
            val mode = if (preferences.getBoolean(AMBIENT_BREATHING, false)) AmbientControllerStatus.breathingMode(generation) else 0
            enqueueAmbientCommand(AmbientControllerStatus.modeCommand(generation, mode))
        }
    }

    // Gives up after a few tries so an unconfirmed alarm restore cannot block the lights forever.
    private fun retryAmbientWarningRestore() {
        if (++ambientWarningRestoreAttempts < AMBIENT_WARNING_RESTORE_ATTEMPTS) {
            bleMainHandler.postDelayed(ambientRestoreRetry, 3_000L)
            return
        }
        ambientWarningRestoreAttempts = 0
        getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE).edit()
            .remove(AMBIENT_WARNING_RESTORE).remove(AMBIENT_WARNING_STATUS).apply()
        scheduleAmbientRestore()
    }
    private var bleScanner: BluetoothLeScanner? = null
    private var bleScanCallback: ScanCallback? = null
    @Volatile
    private var activeGatt: BluetoothGatt? = null
    @Volatile
    private var ambientWriteCharacteristic: BluetoothGattCharacteristic? = null
    @Volatile
    private var ambientNotificationsReady = false
    private var activeBleDeviceName: String? = null
    private var ambientPanel: View? = null
    private var ambientQuickMenu: PopupWindow? = null
    private val ambientColorPresets = listOf(
        "Red" to Color.RED, "Green" to Color.GREEN, "Blue" to Color.BLUE,
        "Orange" to Color.rgb(255, 96, 0), "Yellow" to Color.YELLOW, "Cyan" to Color.CYAN,
        "Purple" to Color.MAGENTA, "Pink" to Color.rgb(255, 70, 145), "White" to Color.WHITE,
        "Lime" to Color.rgb(160, 255, 0), "Teal" to Color.rgb(0, 170, 140),
        "Sky blue" to Color.rgb(40, 140, 255), "Violet" to Color.rgb(130, 60, 255)
    )
    private var ambientPreview: AmbientInteriorView? = null
    private var ambientDayMode = false
    private var ambientWarningChannel: Int? = null
    private var ambientPanelCleanup: (() -> Unit)? = null
    private var ambientTransitionAnimator: ValueAnimator? = null
    private var ambientClosing = false
    private val ambientBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            closeAmbientControls()
        }
    }
    private var ambientDiagnosticView: TextView? = null
    private var ambientDiagnosticMessage = "Connected; waiting for a command."
    private val ambientCommandQueue = ArrayDeque<ByteArray>()
    private var ambientCommandWritePending = false
    private val ambientWarningGate = AmbientWarningGate()
    private var ambientWarningRunning = false
    private var ambientWarningRestoring = false
    private var ambientRestoreVerifying = false
    private var ambientControllerGeneration: Int? = null
    private val ambientRestoreRetry = Runnable {
        if (ambientNotificationsReady && activeGatt != null) restoreAmbientAfterWarning()
    }
    private val ambientRestoreTimeout = Runnable {
        if (ambientRestoreVerifying) {
            ambientRestoreVerifying = false
            ambientWarningRestoring = false
            Log.w("AeroDrive", "Controller did not confirm ambient warning restoration")
            retryAmbientWarningRestore()
        }
    }
    private var ambientStatusPending = false
    private var ambientStatusRevision = 0
    private var ambientPreviewStatusPending = false
    private var ambientEditRevision = 0
    private var ambientSliderEditing = false
    private var lastAmbientCommandAt: Long? = null
    private var ambientPreviewStatusRevision = 0
    private val ambientPreviewStatusTimeout = Runnable {
        if (ambientPreviewStatusPending) {
            ambientPreviewStatusPending = false
            Log.w("AeroDrive", "Controller preview status request timed out")
            maybeStartAmbientWarning()
        }
    }
    private val ambientPreviewRefresh = object : Runnable {
        override fun run() {
            if (ambientPanel == null) return
            val prefs = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
            if (sceneActive && activeGatt != null && ambientNotificationsReady && !ambientSliderEditing && !ambientStatusPending &&
                !ambientPreviewStatusPending && !ambientWarningRunning && !ambientWarningRestoring &&
                !prefs.getBoolean(AMBIENT_WARNING_RESTORE, false) &&
                (lastAmbientCommandAt?.let { SystemClock.elapsedRealtime() - it >= 5000L } != false) &&
                !ambientCommandWritePending && ambientCommandQueue.isEmpty()) {
                ambientPreviewStatusPending = true
                ambientPreviewStatusRevision = ambientEditRevision
                enqueueAmbientCommand("0A01")
                bleMainHandler.postDelayed(ambientPreviewStatusTimeout, 4000L)
            }
            bleMainHandler.postDelayed(this, 5000L)
        }
    }
    private val ambientNotificationBuffer = StringBuilder()
    private val ambientStatusTimeout = Runnable {
        if (ambientStatusPending) {
            ambientStatusPending = false
            ambientWarningGate.markHandled()
            Log.w("AeroDrive", "Controller status unavailable; ambient warning skipped")
            Toast.makeText(this, "Light status unavailable; warning skipped", Toast.LENGTH_LONG).show()
        }
    }
    private val ambientWarningTick = object : Runnable {
        override fun run() {
            if (!ambientWarningRunning) return
            if (!sceneActive || reverseActive || !ambientWarningGate.hasAlarm() ||
                activeGatt == null || !ambientNotificationsReady) {
                stopAmbientWarning()
                return
            }
            bleMainHandler.postDelayed(this, 400L)
        }
    }
    private var openAmbientControlsWhenReady = false
    private var lastAutoBrightnessPeriod: Boolean? = null
    private val ambientSchedule = object : Runnable {
        override fun run() {
            applyAutomaticAmbientBrightness()
            bleMainHandler.postDelayed(this, 60_000L)
        }
    }
    private val ambientConnectionTimeout = Runnable {
        if (activeGatt != null && !ambientNotificationsReady) {
            Log.w("AeroDrive", "Ambient-light connection timed out")
            disconnectBleDevice()
        }
    }
    private val retryAmbientConnection = object : Runnable {
        override fun run() {
            reconnectSavedAmbientDevice()
            bleMainHandler.postDelayed(this, BLE_RETRY_INTERVAL_MS)
        }
    }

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
            if (gatt !== activeGatt) {
                gatt.close()
                return
            }
            if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                try {
                    if (!gatt.discoverServices()) {
                        showBleConnectionError("Could not request BLE service discovery")
                        disconnectBleDevice()
                    }
                } catch (error: SecurityException) {
                    Log.e("AeroDrive", "BLE service discovery permission was denied", error)
                    showBleConnectionError("Bluetooth permission was revoked")
                    disconnectBleDevice()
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
            if (gatt !== activeGatt) return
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
                    finishAmbientSetup(gatt)
                }
            } catch (error: SecurityException) {
                Log.w("AeroDrive", "Unable to request the ambient-light BLE MTU", error)
                finishAmbientSetup(gatt)
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.w("AeroDrive", "Ambient-light MTU negotiation failed (status $status)")
            }
            finishAmbientSetup(gatt)
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (gatt !== activeGatt || characteristic.uuid != ambientWriteUuid) return
            runOnUiThread {
                if (gatt !== activeGatt) return@runOnUiThread
                ambientCommandWritePending = false
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    Log.e("AeroDrive", "Ambient-light BLE write failed (status $status)")
                    updateAmbientDiagnostic("Write rejected (status $status)")
                    ambientCommandQueue.clear()
                    if (ambientWarningRunning) ambientWarningGate.markHandled()
                    ambientWarningRunning = false
                    updateAmbientWarningPreview(null)
                    ambientWarningRestoring = false
                    bleMainHandler.removeCallbacks(ambientWarningTick)
                    showBleConnectionError("The light controller rejected a command (status $status).")
                    disconnectBleDevice()
                    return@runOnUiThread
                }
                updateAmbientDiagnostic("BLE write completed successfully.")
                if (ambientWarningRestoring && !ambientRestoreVerifying && ambientCommandQueue.isEmpty()) {
                    ambientRestoreVerifying = true
                    bleMainHandler.postDelayed({
                        if (ambientRestoreVerifying && ambientNotificationsReady) {
                            ambientNotificationBuffer.clear()
                            enqueueAmbientCommand("0A01")
                            bleMainHandler.postDelayed(ambientRestoreTimeout, 4000L)
                        }
                    }, 300L)
                }
                writeNextAmbientCommand()
                if (!ambientCommandWritePending && ambientCommandQueue.isEmpty()) maybeStartAmbientWarning()
            }
        }

        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (gatt === activeGatt) recordAmbientNotification(gatt, characteristic.value ?: byteArrayOf())
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            if (gatt === activeGatt) recordAmbientNotification(gatt, value)
        }
    }

    @SuppressLint("MissingPermission")
    private fun finishAmbientSetup(gatt: BluetoothGatt) {
        runOnUiThread {
            if (isFinishing || isDestroyed || gatt !== activeGatt || ambientNotificationsReady) return@runOnUiThread
            ambientNotificationsReady = true
            bleMainHandler.removeCallbacks(ambientConnectionTimeout)
            getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE).edit()
                .putString(SELECTED_BLE_ADDRESS, gatt.device.address)
                .putString(SELECTED_BLE_NAME, activeBleDeviceName)
                .apply()
            lastAutoBrightnessPeriod = null
            if (getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE).getBoolean(AMBIENT_WARNING_RESTORE, false)) {
                restoreAmbientAfterWarning()
            }
            applyAutomaticAmbientBrightness()
            if (openAmbientControlsWhenReady) {
                openAmbientControlsWhenReady = false
                showAmbientLightControls()
            }
            maybeStartAmbientWarning()
            scheduleAmbientRestore()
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
        fun sendVolumeCommand(action: String): Boolean = canbusManager.sendVolumeCommand(action)

        @JavascriptInterface
        fun onRendererFrame() {
            wakeFramePending = false
        }

        @JavascriptInterface
        fun updateAmbientWarningAlarms(mask: Int) {
            runOnUiThread {
                ambientWarningGate.alarms(mask and 7)
                if (!ambientWarningGate.hasAlarm()) stopAmbientWarning()
                else maybeStartAmbientWarning()
            }
        }

        @JavascriptInterface
        fun openHomeScreen() {
            runOnUiThread {
                try {
                    val homeIntent = Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(homeIntent)
                } catch (error: ActivityNotFoundException) {
                    Log.e("AeroDrive", "No home screen is available", error)
                    Toast.makeText(this@MainActivity, "Home screen unavailable", Toast.LENGTH_LONG).show()
                } catch (error: SecurityException) {
                    Log.e("AeroDrive", "Not allowed to open the home screen", error)
                    Toast.makeText(this@MainActivity, "Could not open home screen", Toast.LENGTH_LONG).show()
                }
            }
        }

        @JavascriptInterface
        fun activateWindowShortcut() {
            runOnUiThread {
                when (isFullScreenWindow()) {
                    true -> openAbLauncher()
                    false -> launchSeatFromAndroidLauncher()
                    null -> Toast.makeText(this@MainActivity, "Screen size unavailable; try again", Toast.LENGTH_LONG).show()
                }
            }
        }

        @JavascriptInterface
        fun updateAmbientDayMode(day: Boolean) {
            runOnUiThread {
                ambientDayMode = day
                ambientPreview?.setDayMode(day)
            }
        }

        @JavascriptInterface
        fun openAppPicker() {
            runOnUiThread { openSavedAppOrPicker() }
        }

        @JavascriptInterface
        fun openAppWidget() {
            runOnUiThread { this@MainActivity.openAppWidget() }
        }

        private fun launchSeatFromAndroidLauncher() {
            val intent = packageManager.getLaunchIntentForPackage(packageName)
            if (intent == null) {
                Log.e("AeroDrive", "SEAT launcher activity is unavailable")
                Toast.makeText(this@MainActivity, "SEAT launcher unavailable", Toast.LENGTH_LONG).show()
                return
            }
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                val options = ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY)
                startActivity(intent, options.toBundle())
                appLayout.postDelayed({
                    if (!isFinishing && !isDestroyed && hasWindowFocus() && isFullScreenWindow() == false) {
                        Log.w("AeroDrive", "SEAT is still in a split window after the main display launch")
                        Toast.makeText(this@MainActivity, "SEAT could not open full screen; use the factory app drawer", Toast.LENGTH_LONG).show()
                    }
                }, 2500L)
            } catch (error: ActivityNotFoundException) {
                Log.e("AeroDrive", "SEAT launcher activity is unavailable", error)
                Toast.makeText(this@MainActivity, "SEAT launcher unavailable", Toast.LENGTH_LONG).show()
            } catch (error: SecurityException) {
                Log.e("AeroDrive", "SEAT main display launch denied", error)
                Toast.makeText(this@MainActivity, "Could not open SEAT on the main display", Toast.LENGTH_LONG).show()
            } catch (error: IllegalArgumentException) {
                Log.e("AeroDrive", "SEAT main display launch unavailable", error)
                Toast.makeText(this@MainActivity, "Main display unavailable", Toast.LENGTH_LONG).show()
            }
        }

        private fun openAbLauncher() {
            val intent = packageManager.getLaunchIntentForPackage("com.aibox.launcher")
            if (intent == null) {
                Toast.makeText(this@MainActivity, "AB Launcher is unavailable", Toast.LENGTH_LONG).show()
                return
            }
            try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (error: ActivityNotFoundException) {
                Log.w("AeroDrive", "AB Launcher activity unavailable", error)
                Toast.makeText(this@MainActivity, "Could not open AB Launcher", Toast.LENGTH_LONG).show()
            } catch (error: SecurityException) {
                Log.w("AeroDrive", "AB Launcher launch denied", error)
                Toast.makeText(this@MainActivity, "Could not open AB Launcher", Toast.LENGTH_LONG).show()
            }
        }

        @JavascriptInterface
        fun startBleDiscovery() {
            runOnUiThread { handleBleShortcut() }
        }

        @JavascriptInterface
        fun showAmbientQuickColors() {
            runOnUiThread { showAmbientQuickColorsMenu() }
        }

    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        requestLocationPermissionsIfNeeded()

        canbusManager = FytCanbusManager(
            this,
            { jsonPayload -> dispatchCanbusSnapshot(jsonPayload) },
            { active ->
                reverseActive = active
                if (active) stopAmbientWarning() else maybeStartAmbientWarning()
                dispatchSceneActive()
            }
        )

        val assetLoader = WebViewAssetLoader.Builder()
            .setDomain("aerodrive.local")
            .addPathHandler("/") { path ->
                val clean = if (path.isEmpty() || path == "/") "index.html" else path.trimStart('/')
                try {
                    val stream = assets.open("www/$clean")
                    val headers = mapOf(
                        "Access-Control-Allow-Origin" to "*",
                        "Cache-Control" to if (clean == "index.html" || clean == "assets/hud.css" || clean == "assets/index-seat-v160.js") "no-store" else "public, max-age=31536000"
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
            setBackgroundColor(Color.BLACK)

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
                    dispatchSceneActive()
                    dispatchWindowMode()
                    dispatchCanbusSnapshot(canbusManager.buildJsonSnapshot())
                    dispatchAmbientWallpaper()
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

        appLayout = FrameLayout(this).apply {
            addView(webView, FrameLayout.LayoutParams(-1, -1))
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> dispatchWindowMode() }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isFullScreenWindow() == true) return
                isEnabled = false
                try {
                    onBackPressedDispatcher.onBackPressed()
                } finally {
                    isEnabled = true
                }
            }
        })
        onBackPressedDispatcher.addCallback(this, ambientBackCallback)
        setContentView(appLayout)
        if (getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE).getBoolean(APP_WIDGET_OPEN, false)) {
            showSavedAppInWidget()
        }
        val wakeFilter = IntentFilter()
        listOf(Intent.ACTION_SCREEN_OFF, Intent.ACTION_SCREEN_ON, FYT_ACC_OFF, FYT_ACC_ON).forEach(wakeFilter::addAction)
        ContextCompat.registerReceiver(this, screenWakeReceiver, wakeFilter, ContextCompat.RECEIVER_EXPORTED)
        applyImmersiveFullscreen()
        canbusManager.start()
        webView.loadUrl("https://aerodrive.local/index.html?v=${BuildConfig.VERSION_CODE}")
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveFullscreen()
            dispatchWindowMode()
            if (activityStarted && sceneActive && isWebReady) recoverVisibleWebView()
        }
    }

    override fun onStart() {
        super.onStart()
        activityStarted = true
        setSceneActive(true)
    }

    override fun onResume() {
        super.onResume()
        setSceneActive(true)
        bleMainHandler.removeCallbacks(ambientSchedule)
        bleMainHandler.post(ambientSchedule)
        bleMainHandler.removeCallbacks(retryAmbientConnection)
        bleMainHandler.post(retryAmbientConnection)
        removeFloatingReturnButton()
        applyImmersiveFullscreen()
        if (screenWasOff) recoverFromWake() else recoverVisibleWebView()
        scheduleAmbientRestore()
        if (isWebReady) {
            dispatchCanbusSnapshot(canbusManager.buildJsonSnapshot())
        }
    }

    override fun onPause() {
        setSceneActive(isInMultiWindowMode || windowWidthFraction(appLayout.width) < 0.6f)
        super.onPause()
    }

    override fun onStop() {
        ambientQuickMenu?.dismiss()
        activityStarted = false
        cancelWakeCheck()
        setSceneActive(false)
        super.onStop()
    }

    private fun setSceneActive(active: Boolean) {
        if (sceneActive == active) return
        sceneActive = active
        if (!active) stopAmbientWarning() else maybeStartAmbientWarning()
        dispatchSceneActive()
    }

    private fun dispatchSceneActive() {
        if (!isWebReady) return
        webView.evaluateJavascript(
            "window.__aeroSceneActive = $sceneActive; window.__aeroReverseActive = $reverseActive; window.dispatchEvent(new Event('aerodrive:scene-activity'));",
            null
        )
    }

    private fun recoverVisibleWebView() {
        if (!::webView.isInitialized || !sceneActive) return
        webView.onResume()
        webView.invalidate()
        if (isWebReady) {
            dispatchSceneActive()
            dispatchWindowMode()
            dispatchAmbientWallpaper()
            webView.evaluateJavascript("window.dispatchEvent(new Event('aerodrive:screen-wake'));", null)
        }
    }

    private fun windowWidthFraction(width: Int): Float {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        getSystemService(WindowManager::class.java).defaultDisplay.getRealMetrics(metrics)
        return if (metrics.widthPixels > 0) width.toFloat() / metrics.widthPixels else 1f
    }

    private fun isFullScreenWindow(): Boolean? {
        if (!::appLayout.isInitialized) return null
        if (appLayout.width <= 0 || appLayout.height <= 0) return null
        if (appLayout.width <= appLayout.height || isInMultiWindowMode) return false
        val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        display.getRealMetrics(metrics)
        if (metrics.widthPixels <= 0 || metrics.heightPixels <= 0 || appLayout.width <= 0 || appLayout.height <= 0) return null
        return AmbientPreviewLayout.isFullScreen(appLayout.width, appLayout.height, metrics.widthPixels, metrics.heightPixels, isInMultiWindowMode)
    }

    private fun dispatchWindowMode() {
        val full = isFullScreenWindow()
        if (full != false) ambientQuickMenu?.dismiss()
        if (full != null) ambientPreview?.setSplitArtwork(!full)
        appLayout.post { layoutAppWidget() }
        if (!isWebReady) return
        webView.evaluateJavascript(
            "window.__aeroFullScreen = $full; document.documentElement.dataset.aeroFullScreen = String($full); window.dispatchEvent(new Event('aerodrive:window-mode'));",
            null
        )
    }

    override fun onDestroy() {
        unregisterReceiver(screenWakeReceiver)
        cancelWakeCheck()
        appWidget?.release()
        wakeHandler.removeCallbacks(hideBarsAfterWake)
        bleMainHandler.removeCallbacks(applyAmbientRestore)
        bleMainHandler.removeCallbacks(applyAmbientRestoreAgain)
        closeAmbientControls(animate = false)
        bleMainHandler.removeCallbacks(ambientPreviewRefresh)
        bleMainHandler.removeCallbacks(ambientPreviewStatusTimeout)
        ambientPreviewStatusPending = false
        bleMainHandler.removeCallbacks(ambientSchedule)
        bleMainHandler.removeCallbacks(retryAmbientConnection)
        bleMainHandler.removeCallbacks(finishBleScan)
        stopBleScan()
        disconnectBleDevice()
        removeFloatingReturnButton()
        canbusManager.stop()
        webView.destroy()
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
        if (getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE).getBoolean(AMBIENT_WARNING_RESTORE, false)) {
            Toast.makeText(this, "Reconnect the previous controller to restore its lights first", Toast.LENGTH_LONG).show()
            reconnectSavedAmbientDevice()
            return
        }
        startBleScan()
    }

    private fun handleBleShortcut() {
        if (requiredBlePermissions().any {
                ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
            }) {
            requestBleDiscovery()
            return
        }
        if (ambientWriteCharacteristic != null && ambientNotificationsReady) {
            showAmbientLightControls()
        } else if (activeGatt != null) {
            openAmbientControlsWhenReady = true
            Toast.makeText(this, "Connecting to ambient lights…", Toast.LENGTH_SHORT).show()
        } else {
            val savedAddress = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
                .getString(SELECTED_BLE_ADDRESS, null)
            if (savedAddress == null) {
                requestBleDiscovery()
            } else if (getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled != true) {
                Toast.makeText(this, "Turn on Bluetooth to connect the ambient lights", Toast.LENGTH_LONG).show()
            } else {
                openAmbientControlsWhenReady = true
                Toast.makeText(this, "Connecting to ambient lights…", Toast.LENGTH_SHORT).show()
                reconnectSavedAmbientDevice()
            }
        }
    }

    private fun showAmbientQuickColorsMenu() {
        if (isFinishing || isDestroyed || isFullScreenWindow() != false || ambientPanel != null) return
        if (ambientWriteCharacteristic == null || !ambientNotificationsReady) {
            handleBleShortcut()
            return
        }
        ambientQuickMenu?.dismiss()
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        if (appLayout.width <= dp(16)) {
            Toast.makeText(this, "Color menu unavailable; try again", Toast.LENGTH_SHORT).show()
            return
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = GradientDrawable().apply {
                setColor(0xF0222932.toInt())
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), 0x88FFFFFF.toInt())
            }
        }
        val menu = PopupWindow(content, minOf(dp(296), appLayout.width - dp(16)), WindowManager.LayoutParams.WRAP_CONTENT, true).apply {
            setBackgroundDrawable(GradientDrawable().apply { setColor(Color.TRANSPARENT) })
            isOutsideTouchable = true
            elevation = dp(8).toFloat()
        }
        ambientQuickMenu = menu
        menu.setOnDismissListener { if (ambientQuickMenu === menu) ambientQuickMenu = null }
        ambientColorPresets.chunked(7).forEach { row ->
            val swatches = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.forEach { (name, color) ->
                val cell = FrameLayout(this).apply {
                    contentDescription = name
                    isFocusable = true
                    setOnClickListener {
                        if (ambientWriteCharacteristic == null || !ambientNotificationsReady) {
                            Toast.makeText(this@MainActivity, "Connect using Ambient Light first", Toast.LENGTH_SHORT).show()
                        } else if (ambientModeReady()) {
                            val preferences = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
                            val zone = preferences.getInt(AMBIENT_SELECTED_ZONE, 0).coerceIn(0, 1)
                            sendAmbientColor(color, zone, preferences.getBoolean(AMBIENT_MATCH_ZONES, true))
                            menu.dismiss()
                        }
                    }
                }
                cell.addView(View(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(color)
                        setStroke(dp(1), Color.WHITE)
                    }
                }, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
                swatches.addView(cell, LinearLayout.LayoutParams(0, dp(40), 1f))
            }
            repeat(7 - row.size) { swatches.addView(View(this), LinearLayout.LayoutParams(0, dp(40), 1f)) }
            content.addView(swatches)
        }
        menu.showAtLocation(appLayout, Gravity.TOP or Gravity.END, dp(8), dp(80))
    }

    private fun showAmbientLightControls() {
        if (isFinishing || isDestroyed || ambientWriteCharacteristic == null || !ambientNotificationsReady) return
        if (ambientPanel != null) return

        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val preferences = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
        var previewPowerOn = preferences.getBoolean(AMBIENT_PREVIEW_POWER, true)
        val colors = intArrayOf(
            preferences.getInt(AMBIENT_ZONE1_COLOR, preferences.getInt(SELECTED_BLE_COLOR, Color.WHITE)),
            preferences.getInt(AMBIENT_ZONE2_COLOR, preferences.getInt(SELECTED_BLE_COLOR, Color.WHITE))
        )
        val levels = intArrayOf(
            preferences.getInt(AMBIENT_ZONE1_LEVEL, preferences.getInt(AMBIENT_BRIGHTNESS, defaultAmbientBrightness())),
            preferences.getInt(AMBIENT_ZONE2_LEVEL, preferences.getInt(AMBIENT_BRIGHTNESS, defaultAmbientBrightness()))
        )
        var selectedZone = preferences.getInt(AMBIENT_SELECTED_ZONE, 0).coerceIn(0, 1)
        var matchZones = preferences.getBoolean(AMBIENT_MATCH_ZONES, true)
        val root = FrameLayout(this).apply {
            isClickable = true
            setBackgroundColor(Color.BLACK)
        }
        fun glassBackground(cornerRadiusDp: Int) = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0x66576578, 0x66121D2B)
        ).apply {
            cornerRadius = dp(cornerRadiusDp).toFloat()
            setStroke(dp(1), 0x66FFFFFF)
        }
        fun styleGlassButton(button: Button) {
            button.backgroundTintList = null
            button.background = glassBackground(18)
            button.setTextColor(Color.WHITE)
            button.isAllCaps = false
            button.minWidth = 0
            button.minimumWidth = 0
            button.minHeight = dp(40)
            button.minimumHeight = dp(40)
            button.setPadding(dp(6), 0, dp(6), 0)
        }
        fun iconToggle(icon: Int, description: String, checked: Boolean) = ToggleButton(this).apply {
            textOn = ""
            textOff = ""
            text = ""
            isChecked = checked
            contentDescription = description
            tooltipText = description
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(9), dp(9), dp(9), dp(9))
            gravity = Gravity.CENTER
            foreground = ContextCompat.getDrawable(this@MainActivity, icon)?.mutate()?.apply { setTint(Color.WHITE) }
            foregroundGravity = Gravity.CENTER
            backgroundTintList = null
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_checked), GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(0xBB187850.toInt())
                    setStroke(dp(1), Color.WHITE)
                })
                addState(intArrayOf(), glassBackground(12))
            }
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        fun column() = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val colorsColumn = column()
        val slidersColumn = column()
        val actionsColumn = column()
        val title = TextView(this).apply {
            text = "Ambient Lights"
            setTextColor(Color.WHITE)
            textSize = 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        controls.addView(title)
        val columns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        controls.addView(columns, LinearLayout.LayoutParams(-1, -2))
        columns.addView(colorsColumn, LinearLayout.LayoutParams(0, -2, 1f))
        val settingsColumn = column()
        columns.addView(settingsColumn, LinearLayout.LayoutParams(0, -2, 1f))
        settingsColumn.addView(slidersColumn, LinearLayout.LayoutParams(-1, -2))
        controls.addView(actionsColumn, LinearLayout.LayoutParams(-1, -2))
        val preview = AmbientInteriorView(this, colors[0], if (previewPowerOn) levels[0] else 0)
        ambientPreview = preview
        preview.setDayMode(ambientDayMode)
        preview.setWarningChannel(ambientWarningChannel)
        preview.setBreathing(preferences.getBoolean(AMBIENT_BREATHING, false))
        fun updatePreview() = preview.setLighting(colors.clone(), levels.clone(), previewPowerOn)
        fun syncPreviewFromPreferences() {
            val oldColor = preferences.getInt(SELECTED_BLE_COLOR, Color.WHITE)
            val oldLevel = preferences.getInt(AMBIENT_BRIGHTNESS, defaultAmbientBrightness())
            colors[0] = preferences.getInt(AMBIENT_ZONE1_COLOR, oldColor)
            colors[1] = preferences.getInt(AMBIENT_ZONE2_COLOR, oldColor)
            levels[0] = preferences.getInt(AMBIENT_ZONE1_LEVEL, oldLevel)
            levels[1] = preferences.getInt(AMBIENT_ZONE2_LEVEL, oldLevel)
            previewPowerOn = preferences.getBoolean(AMBIENT_PREVIEW_POWER, true)
            updatePreview()
        }
        updatePreview()
        root.addView(preview, FrameLayout.LayoutParams(-1, -1))
        val colorTrack = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED)
            ).apply {
                cornerRadius = dp(4).toFloat()
                setSize(0, dp(6))
            }
        val colorSlider = SeekBar(this).apply {
            max = 63
            progressDrawable = colorTrack
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            contentDescription = "Choose one of 64 colors"
        }
        fun syncColorSlider() {
            val hsv = FloatArray(3)
            Color.colorToHSV(colors[selectedZone], hsv)
            colorSlider.progress = (hsv[0] * 64f / 360f).toInt().coerceIn(0, 63)
        }
        syncColorSlider()
        slidersColumn.addView(TextView(this).apply {
            text = "64 colors"
            setTextColor(Color.WHITE)
            textSize = 12f
        })
        slidersColumn.addView(colorSlider, LinearLayout.LayoutParams(-1, dp(24)))
        val colorPresets = ambientColorPresets
        val swatchRows = mutableListOf<LinearLayout>()
        val swatchDots = mutableListOf<View>()
        colorPresets.chunked(7).forEach { row ->
            val swatches = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            swatchRows.add(swatches)
            row.forEach { (name, color) ->
            val cell = FrameLayout(this).apply {
                contentDescription = name
                isFocusable = true
                setOnClickListener {
                    if (!ambientModeReady()) return@setOnClickListener
                    colors[selectedZone] = color
                    if (matchZones) colors[1 - selectedZone] = color
                    updatePreview()
                    sendAmbientColor(color, selectedZone, matchZones)
                }
            }
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    setColor(color)
                    shape = GradientDrawable.OVAL
                    setStroke(dp(1), 0x99FFFFFF.toInt())
                }
            }
            swatchDots.add(dot)
            cell.addView(dot, FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
            swatches.addView(cell, LinearLayout.LayoutParams(0, dp(28), 1f))
            }
            repeat(7 - row.size) { swatches.addView(View(this), LinearLayout.LayoutParams(0, dp(28), 1f)) }
            colorsColumn.addView(swatches)
        }
        colorSlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (!fromUser) return
                colors[selectedZone] = Color.HSVToColor(floatArrayOf(value * 360f / 64f, 1f, 1f))
                if (matchZones) colors[1 - selectedZone] = colors[selectedZone]
                updatePreview()
            }
            override fun onStartTrackingTouch(bar: SeekBar) { ambientSliderEditing = true; ambientEditRevision++ }
            override fun onStopTrackingTouch(bar: SeekBar) {
                ambientSliderEditing = false
                if (ambientModeReady()) sendAmbientColor(colors[selectedZone], selectedZone, matchZones)
                else {
                    syncPreviewFromPreferences()
                    syncColorSlider()
                }
                maybeStartAmbientWarning()
            }
        })
        val brightnessLabel = TextView(this).apply {
            setTextColor(Color.LTGRAY)
            textSize = 12f
        }
        slidersColumn.addView(brightnessLabel)
        val brightness = SeekBar(this).apply {
            max = 10
            contentDescription = "Ambient light brightness"
            progress = levels[selectedZone]
            progressTintList = ColorStateList.valueOf(Color.WHITE)
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
        }
        var updatePowerToggle: ((Boolean) -> Unit)? = null
        var updateBreathingToggle: ((Boolean) -> Unit)? = null
        val brightnessPreferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == AMBIENT_ZONE1_COLOR || key == AMBIENT_ZONE2_COLOR ||
                key == AMBIENT_ZONE1_LEVEL || key == AMBIENT_ZONE2_LEVEL || key == AMBIENT_PREVIEW_POWER) {
                ambientEditRevision++
            }
            if (key == AMBIENT_ZONE1_COLOR || key == AMBIENT_ZONE2_COLOR) {
                val oldColor = prefs.getInt(SELECTED_BLE_COLOR, Color.WHITE)
                colors[0] = prefs.getInt(AMBIENT_ZONE1_COLOR, oldColor)
                colors[1] = prefs.getInt(AMBIENT_ZONE2_COLOR, oldColor)
                syncColorSlider()
                updatePreview()
            }
            if (key == AMBIENT_ZONE1_LEVEL || key == AMBIENT_ZONE2_LEVEL) {
                val oldLevel = prefs.getInt(AMBIENT_BRIGHTNESS, defaultAmbientBrightness())
                levels[0] = prefs.getInt(AMBIENT_ZONE1_LEVEL, oldLevel)
                levels[1] = prefs.getInt(AMBIENT_ZONE2_LEVEL, oldLevel)
                brightness.progress = levels[selectedZone]
                updatePreview()
            }
            if (key == AMBIENT_PREVIEW_POWER) {
                previewPowerOn = prefs.getBoolean(AMBIENT_PREVIEW_POWER, true)
                updatePowerToggle?.invoke(previewPowerOn)
                updatePreview()
            }
            if (key == AMBIENT_BREATHING) {
                val breathing = prefs.getBoolean(AMBIENT_BREATHING, false)
                updateBreathingToggle?.invoke(breathing)
                preview.setBreathing(breathing)
            }
        }
        preferences.registerOnSharedPreferenceChangeListener(brightnessPreferenceListener)
        fun updateBrightnessLabel() { brightnessLabel.text = "Brightness: ${brightness.progress * 10}%" }
        updateBrightnessLabel()
        slidersColumn.addView(brightness, LinearLayout.LayoutParams(-1, dp(24)))
        val powerToggle = iconToggle(R.drawable.ambient_power, "Ambient lights power", previewPowerOn)
        var applyingReportedPower = false
        updatePowerToggle = { on ->
            applyingReportedPower = true
            powerToggle.isChecked = on
            applyingReportedPower = false
        }
        val autoBrightness = iconToggle(R.drawable.ambient_auto, "Auto brightness", preferences.getBoolean(AMBIENT_AUTO_BRIGHTNESS, true))
        val matchSwitch = iconToggle(R.drawable.ambient_match, "Match both zones", matchZones)
        val wallpaperSync = iconToggle(R.drawable.ambient_wallpaper, "Match wallpaper", preferences.getBoolean(AMBIENT_WALLPAPER_SYNC, false))
        val warningSwitch = iconToggle(R.drawable.ambient_warning, "Orange breathing warning", preferences.getBoolean(AMBIENT_WARNING_ENABLED, false))
        val breathingSwitch = iconToggle(R.drawable.ambient_breathe, "Breathe selected color", preferences.getBoolean(AMBIENT_BREATHING, false))
        var applyingBreathing = false
        updateBreathingToggle = { enabled ->
            applyingBreathing = true
            breathingSwitch.isChecked = enabled
            applyingBreathing = false
        }
        breathingSwitch.setOnCheckedChangeListener { _, checked ->
            if (!applyingBreathing) {
                if (ambientModeReady()) setAmbientBreathing(checked)
                else updateBreathingToggle?.invoke(preferences.getBoolean(AMBIENT_BREATHING, false))
            }
        }
        val toggles = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(powerToggle, autoBrightness, matchSwitch, wallpaperSync, warningSwitch, breathingSwitch).forEach {
            toggles.addView(it, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(3); topMargin = dp(2) })
        }
        powerToggle.setOnCheckedChangeListener { _, checked ->
            if (applyingReportedPower) return@setOnCheckedChangeListener
            if (!ambientRecoveryReady()) {
                updatePowerToggle?.invoke(previewPowerOn)
                return@setOnCheckedChangeListener
            }
            previewPowerOn = checked
            preferences.edit().putBoolean(AMBIENT_PREVIEW_POWER, checked).apply()
            updatePreview()
            sendAmbientPower(checked)
        }
        warningSwitch.setOnCheckedChangeListener { _, checked ->
            preferences.edit().putBoolean(AMBIENT_WARNING_ENABLED, checked).apply()
            if (!checked) stopAmbientWarning() else maybeStartAmbientWarning()
        }
        actionsColumn.addView(toggles)
        brightness.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                updateBrightnessLabel()
                if (fromUser) {
                    levels[selectedZone] = value
                    if (matchZones) levels[1 - selectedZone] = value
                }
                updatePreview()
                if (fromUser) autoBrightness.isChecked = false
            }
            override fun onStartTrackingTouch(bar: SeekBar) { ambientSliderEditing = true; ambientEditRevision++ }
            override fun onStopTrackingTouch(bar: SeekBar) {
                ambientSliderEditing = false
                if (!ambientRecoveryReady()) {
                    syncPreviewFromPreferences()
                    bar.progress = levels[selectedZone]
                } else if (!autoBrightness.isChecked) sendAmbientZoneBrightness(bar.progress, selectedZone, matchZones)
                maybeStartAmbientWarning()
            }
        })
        autoBrightness.setOnCheckedChangeListener { _, checked ->
            preferences.edit().putBoolean(AMBIENT_AUTO_BRIGHTNESS, checked).apply()
            if (checked) {
                lastAutoBrightnessPeriod = null
                applyAutomaticAmbientBrightness()
                brightness.progress = preferences.getInt(AMBIENT_BRIGHTNESS, defaultAmbientBrightness())
            }
        }
        matchSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked && !ambientModeReady()) {
                matchSwitch.isChecked = false
                return@setOnCheckedChangeListener
            }
            matchZones = checked
            preferences.edit().putBoolean(AMBIENT_MATCH_ZONES, checked).apply()
            if (checked) {
                colors[1 - selectedZone] = colors[selectedZone]
                levels[1 - selectedZone] = levels[selectedZone]
                sendAmbientColor(colors[selectedZone], selectedZone, true)
                sendAmbientZoneBrightness(levels[selectedZone], selectedZone, true)
                updatePreview()
            }
        }
        wallpaperSync.setOnCheckedChangeListener { _, checked ->
            preferences.edit().putBoolean(AMBIENT_WALLPAPER_SYNC, checked).apply()
            dispatchAmbientWallpaper()
        }
        val panel = FrameLayout(this).apply {
            background = glassBackground(4)
            clipChildren = true
            addView(controls, FrameLayout.LayoutParams(-1, -2))
        }
        root.addView(panel, FrameLayout.LayoutParams(dp(260), -2, Gravity.BOTTOM or Gravity.START).apply {
            setMargins(dp(8), dp(8), dp(8), dp(56))
        })
        val zonePositions = listOf(Triple(0, .65f, .31f), Triple(1, .40f, .62f), Triple(1, .60f, .62f))
        val splitZonePositions = listOf(Triple(0, .88f, .30f), Triple(1, .48f, .53f), Triple(1, .91f, .53f))
        val zoneButtons = zonePositions.map { (zone, _, _) ->
            Button(this).apply {
                text = "${zone + 1}"
                textSize = 12f
                isAllCaps = false
                minWidth = 0
                minHeight = 0
                minimumWidth = 0
                minimumHeight = 0
                setPadding(0, 0, 0, 0)
                setTextColor(Color.WHITE)
                contentDescription = if (zone == 0) "Select doors and dashboard lights" else "Select floor and console lights"
            }.also { root.addView(it, FrameLayout.LayoutParams(dp(40), dp(40))) }
        }
        fun updateZoneButtons() {
            val bounds = preview.lightingBounds()
            zoneButtons.forEachIndexed { index, button ->
                val (zone, xFraction, yFraction) = (if (preview.isSplitArtwork) splitZonePositions else zonePositions)[index]
                val x = bounds.left + bounds.width() * xFraction
                val y = bounds.top + bounds.height() * yFraction
                button.x = (x - dp(20)).coerceIn(0f, (root.width - dp(40)).coerceAtLeast(0).toFloat())
                val panelBottom = AmbientPreviewLayout.bottomInset(root.height, dp(8), dp(56))
                val panelHeight = AmbientPreviewLayout.panelHeight(root.height - panelBottom + dp(8), dp(8), dp(if (isFullScreenWindow() == true) 200 else 160))
                val maxY = (root.height - panelBottom - panelHeight - dp(40)).coerceAtLeast(0)
                button.y = (y - dp(20)).coerceIn(0f, maxY.toFloat())
                button.backgroundTintList = null
                button.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0xAA16202C.toInt())
                    setStroke(dp(if (zone == selectedZone) 3 else 1), Color.WHITE)
                }
            }
        }
        fun selectZone(zone: Int) {
            selectedZone = zone
            preferences.edit().putInt(AMBIENT_SELECTED_ZONE, zone).putInt(SELECTED_BLE_COLOR, colors[zone]).apply()
            title.text = if (zone == 0) "Doors and dashboard" else "Floor and console"
            brightness.progress = levels[zone]
            syncColorSlider()
            dispatchAmbientWallpaper()
            updateZoneButtons()
        }
        zoneButtons.forEachIndexed { index, button ->
            button.setOnClickListener { selectZone(zonePositions[index].first) }
        }
        title.text = if (selectedZone == 0) "Doors and dashboard" else "Floor and console"
        val closeButton = Button(this).apply {
            text = ""
            contentDescription = "Close ambient controls"
            styleGlassButton(this)
            foreground = ContextCompat.getDrawable(this@MainActivity, R.drawable.ambient_car)?.mutate()?.apply { setTint(Color.WHITE) }
            foregroundGravity = Gravity.CENTER
            setOnClickListener { closeAmbientControls() }
        }
        root.addView(closeButton, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dp(8)
        })
        panel.bringToFront()
        closeButton.bringToFront()
        var previousWidth = -1
        var previousHeight = -1
        var previousFull: Boolean? = null
        root.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            val width = right - left
            val height = bottom - top
            val full = isFullScreenWindow()
            if (width > 0 && height > 0 && full != null) preview.setSplitArtwork(!full)
            if (width > 0 && height > 0 && (width != previousWidth || height != previousHeight || full != previousFull)) {
                previousWidth = width
                previousHeight = height
                previousFull = full
                val panelBottom = AmbientPreviewLayout.bottomInset(height, dp(8), dp(56))
                val isFull = full == true
                colorTrack.setSize(0, dp(if (isFull) 12 else 6))
                colorSlider.layoutParams = (colorSlider.layoutParams as LinearLayout.LayoutParams).apply {
                    this.height = dp(if (isFull) 36 else 24)
                }
                val panelHeight = AmbientPreviewLayout.panelHeight(height - panelBottom + dp(8), dp(8), dp(if (isFull) 200 else 160))
                val panelWidth = (width - dp(16)).coerceAtLeast(0)
                for (i in 0 until toggles.childCount) {
                    val child = toggles.getChildAt(i)
                    child.layoutParams = (child.layoutParams as LinearLayout.LayoutParams).apply { this.height = dp(if (isFull) 50 else 40) }
                }
                swatchRows.forEach { row ->
                    for (i in 0 until row.childCount) {
                        val cell = row.getChildAt(i)
                        cell.layoutParams = (cell.layoutParams as LinearLayout.LayoutParams).apply { this.height = dp(if (isFull) 34 else 28) }
                    }
                }
                swatchDots.forEach { dot ->
                    dot.layoutParams = (dot.layoutParams as FrameLayout.LayoutParams).apply {
                        this.width = dp(if (isFull) 24 else 18)
                        this.height = dp(if (isFull) 24 else 18)
                    }
                }
                controls.measure(
                    View.MeasureSpec.makeMeasureSpec(panelWidth, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                )
                val contentHeight = controls.measuredHeight
                val scale = AmbientPreviewLayout.contentScale(panelHeight, contentHeight)
                controls.pivotX = 0f
                controls.pivotY = 0f
                controls.scaleX = scale
                controls.scaleY = scale
                controls.layoutParams = (controls.layoutParams as FrameLayout.LayoutParams).apply {
                    this.width = if (scale > 0f) (panelWidth / scale).toInt() else panelWidth
                    this.height = contentHeight
                }
                panel.layoutParams = (panel.layoutParams as FrameLayout.LayoutParams).apply {
                    this.width = panelWidth
                    this.height = panelHeight
                    bottomMargin = panelBottom
                }
                ambientEditRevision++
            }
            if (root.width > 0 && root.height > 0) {
                updateZoneButtons()
            }
        }
        ambientPanel = root
        bleMainHandler.post(ambientPreviewRefresh)
        ambientPanelCleanup = {
            bleMainHandler.removeCallbacks(ambientPreviewRefresh)
            ambientSliderEditing = false
            preferences.unregisterOnSharedPreferenceChangeListener(brightnessPreferenceListener)
            ambientDiagnosticView = null
            ambientPreview = null
        }
        root.alpha = 0f
        appLayout.addView(root, FrameLayout.LayoutParams(-1, -1))
        ambientBackCallback.isEnabled = true
        dispatchAmbientSceneTransition(true)
        animateAmbientPanel(1f)
    }

    private fun dispatchAmbientSceneTransition(enter: Boolean) {
        if (!isWebReady) return
        webView.evaluateJavascript(
            "window.__aeroAmbientActive = $enter; window.dispatchEvent(new CustomEvent('aerodrive:ambient-transition', {detail: {enter: $enter}}));",
            null
        )
    }

    private fun animateAmbientPanel(target: Float, onEnd: (() -> Unit)? = null) {
        ambientTransitionAnimator?.cancel()
        val panel = ambientPanel ?: return
        ambientTransitionAnimator = ValueAnimator.ofFloat(panel.alpha, target).apply {
            duration = 650
            interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener {
                val progress = it.animatedValue as Float
                panel.alpha = progress
                panel.scaleX = 1.06f - .06f * progress
                panel.scaleY = 1.06f - .06f * progress
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) { cancelled = true }
                override fun onAnimationEnd(animation: Animator) {
                    if (!cancelled) onEnd?.invoke()
                }
            })
            start()
        }
    }

    private fun closeAmbientControls(animate: Boolean = true) {
        val panel = ambientPanel ?: return
        if (ambientClosing && animate) return
        ambientClosing = true
        ambientBackCallback.isEnabled = false
        ambientPanelCleanup?.invoke()
        ambientPanelCleanup = null
        dispatchAmbientSceneTransition(false)
        val finish = {
            appLayout.removeView(panel)
            ambientPanel = null
            ambientClosing = false
        }
        if (animate && !isDestroyed) {
            animateAmbientPanel(0f, finish)
        } else {
            ambientTransitionAnimator?.cancel()
            finish()
        }
    }

    private fun updateAmbientDiagnostic(message: String) {
        ambientDiagnosticMessage = message
        runOnUiThread { ambientDiagnosticView?.text = message }
    }

    private fun recordAmbientNotification(gatt: BluetoothGatt, value: ByteArray) {
        val bytes = value.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
        Log.i("AeroDrive", "Ambient-light notification: $bytes")
        updateAmbientDiagnostic("Controller response: ${bytes.ifEmpty { "(empty)" }}")
        val text = value.toString(Charsets.US_ASCII)
        runOnUiThread {
            if (gatt !== activeGatt) return@runOnUiThread
            ambientNotificationBuffer.append(text)
            if (ambientNotificationBuffer.length > 4096) ambientNotificationBuffer.clear()
            while (true) {
                val start = ambientNotificationBuffer.indexOf("<")
                if (start < 0) { ambientNotificationBuffer.clear(); break }
                val end = ambientNotificationBuffer.indexOf(">", start + 1)
                if (end < 0) {
                    if (start > 0) ambientNotificationBuffer.delete(0, start)
                    break
                }
                val status = AmbientControllerStatus.parse(ambientNotificationBuffer.substring(start + 1, end))
                ambientNotificationBuffer.delete(0, end + 1)
                if (status != null) ambientControllerGeneration = status.generation
                if (status != null && ambientRestoreVerifying) {
                    bleMainHandler.removeCallbacks(ambientRestoreTimeout)
                    ambientRestoreVerifying = false
                    ambientWarningRestoring = false
                    val prefs = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
                    val saved = prefs.getString(AMBIENT_WARNING_STATUS, null)?.let { AmbientControllerStatus.parse(it) }
                    if (saved != null && saved.matches(status)) {
                        prefs.edit().remove(AMBIENT_WARNING_RESTORE).remove(AMBIENT_WARNING_STATUS).apply()
                        ambientWarningRestoreAttempts = 0
                        lastAutoBrightnessPeriod = defaultAmbientBrightness() == 10
                        scheduleAmbientRestore()
                        maybeStartAmbientWarning()
                    } else {
                        Log.w("AeroDrive", "Controller did not restore the saved ambient state")
                        retryAmbientWarningRestore()
                    }
                } else if (status != null && ambientStatusPending) {
                    ambientStatusPending = false
                    bleMainHandler.removeCallbacks(ambientStatusTimeout)
                    if (ambientStatusRevision == ambientEditRevision && !ambientSliderEditing &&
                        ambientCommandQueue.isEmpty()) {
                        startAmbientWarning(status)
                    } else {
                        maybeStartAmbientWarning()
                    }
                } else if (status != null && ambientPreviewStatusPending) {
                    ambientPreviewStatusPending = false
                    bleMainHandler.removeCallbacks(ambientPreviewStatusTimeout)
                    if (ambientPanel != null && !ambientSliderEditing && ambientPreviewStatusRevision == ambientEditRevision &&
                        !ambientCommandWritePending && ambientCommandQueue.isEmpty() &&
                        !ambientWarningRunning && !ambientWarningRestoring) {
                        val prefs = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
                        val zone = prefs.getInt(AMBIENT_SELECTED_ZONE, 0).coerceIn(0, 1)
                        val color1 = status.color1 or Color.BLACK
                        val color2 = status.color2 or Color.BLACK
                        prefs.edit().putInt(AMBIENT_ZONE1_COLOR, color1).putInt(AMBIENT_ZONE2_COLOR, color2)
                            .putInt(AMBIENT_ZONE1_LEVEL, status.brightness1).putInt(AMBIENT_ZONE2_LEVEL, status.brightness2)
                            .putBoolean(AMBIENT_PREVIEW_POWER, status.power != 0)
                            .putBoolean(AMBIENT_BREATHING, status.mode == AmbientControllerStatus.breathingMode(status.generation))
                            .putInt(SELECTED_BLE_COLOR, if (zone == 0) color1 else color2).apply()
                        dispatchAmbientWallpaper()
                    }
                    maybeStartAmbientWarning()
                }
            }
        }
    }

    private fun sendAmbientPower(isOn: Boolean) {
        ambientEditRevision++
        lastAmbientCommandAt = SystemClock.elapsedRealtime()
        stopAmbientWarning()
        updateAmbientDiagnostic("Sending ${if (isOn) "ON" else "OFF"} command.")
        getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE).edit().putBoolean(AMBIENT_USER_POWER, isOn).apply()
        enqueueAmbientCommand(if (isOn) "0701" else "0700")
    }

    private fun sendAmbientColor(color: Int, zone: Int, match: Boolean) {
        val generation = ambientControllerGeneration ?: return
        ambientEditRevision++
        lastAmbientCommandAt = SystemClock.elapsedRealtime()
        stopAmbientWarning()
        val edit = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE).edit().putInt(SELECTED_BLE_COLOR, color)
            .putBoolean(AMBIENT_BREATHING, false)
        if (match || zone == 0) edit.putInt(AMBIENT_ZONE1_COLOR, color)
        if (match || zone == 1) edit.putInt(AMBIENT_ZONE2_COLOR, color)
        edit.apply()
        enqueueAmbientCommand(AmbientControllerStatus.modeCommand(generation, 0))
        enqueueAmbientColor(color, if (match) "06" else if (zone == 0) "10" else "09")
        dispatchAmbientWallpaper()
    }

    private fun ambientModeReady(): Boolean {
        if (!ambientRecoveryReady()) return false
        if (ambientControllerGeneration == null) {
            Toast.makeText(this, "Waiting for light controller status", Toast.LENGTH_SHORT).show()
            return false
        }
        return true
    }

    private fun ambientRecoveryReady(): Boolean {
        if (getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE).getBoolean(AMBIENT_WARNING_RESTORE, false)) {
            Toast.makeText(this, "Waiting to restore lights after warning", Toast.LENGTH_SHORT).show()
            return false
        }
        return true
    }

    private fun setAmbientBreathing(enabled: Boolean) {
        val generation = ambientControllerGeneration ?: return
        ambientEditRevision++
        lastAmbientCommandAt = SystemClock.elapsedRealtime()
        getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE).edit().putBoolean(AMBIENT_BREATHING, enabled).apply()
        enqueueAmbientCommand(AmbientControllerStatus.modeCommand(generation, if (enabled) AmbientControllerStatus.breathingMode(generation) else 0))
    }

    private fun defaultAmbientBrightness(): Int {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return if (hour in 7 until 17) 10 else 3
    }

    private fun applyAutomaticAmbientBrightness() {
        val preferences = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
        if (!preferences.getBoolean(AMBIENT_AUTO_BRIGHTNESS, true) ||
            ambientStatusPending || ambientWarningRunning || ambientWarningRestoring ||
            preferences.getBoolean(AMBIENT_WARNING_RESTORE, false) ||
            activeGatt == null || !ambientNotificationsReady) return
        val isDay = defaultAmbientBrightness() == 10
        if (lastAutoBrightnessPeriod == isDay) return
        lastAutoBrightnessPeriod = isDay
        sendAmbientBrightness(if (isDay) 10 else 3)
    }

    private fun sendAmbientBrightness(level: Int) {
        ambientEditRevision++
        lastAmbientCommandAt = SystemClock.elapsedRealtime()
        stopAmbientWarning()
        val safeLevel = level.coerceIn(0, 10)
        getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE).edit()
            .putInt(AMBIENT_BRIGHTNESS, safeLevel)
            .putInt(AMBIENT_ZONE1_LEVEL, safeLevel)
            .putInt(AMBIENT_ZONE2_LEVEL, safeLevel).apply()
        enqueueAmbientCommand("0200%02X".format(Locale.ROOT, safeLevel))
    }

    private fun sendAmbientZoneBrightness(level: Int, zone: Int, match: Boolean) {
        ambientEditRevision++
        lastAmbientCommandAt = SystemClock.elapsedRealtime()
        stopAmbientWarning()
        val safeLevel = level.coerceIn(0, 10)
        val edit = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE).edit()
        if (match || zone == 0) edit.putInt(AMBIENT_ZONE1_LEVEL, safeLevel)
        if (match || zone == 1) edit.putInt(AMBIENT_ZONE2_LEVEL, safeLevel)
        edit.apply()
        val prefix = if (match) "0200" else if (zone == 0) "0101" else "0102"
        enqueueAmbientCommand("$prefix%02X".format(Locale.ROOT, safeLevel))
    }

    private fun dispatchAmbientWallpaper() {
        if (!isWebReady) return
        val preferences = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
        val payload = JSONObject()
            .put("enabled", preferences.getBoolean(AMBIENT_WALLPAPER_SYNC, false))
            .put("color", String.format(Locale.ROOT, "#%06X", preferences.getInt(SELECTED_BLE_COLOR, Color.WHITE) and 0xffffff))
        webView.evaluateJavascript(
            "window.__aeroAmbientWallpaper = $payload; window.dispatchEvent(new CustomEvent('aerodrive:ambient-wallpaper', {detail: window.__aeroAmbientWallpaper}));",
            null
        )
    }

    private fun enqueueAmbientColor(color: Int, prefix: String = "06") {
        val command = prefix + listOf(
            Color.red(color),
            Color.green(color),
            Color.blue(color)
        ).joinToString("") {
            String.format(Locale.ROOT, "%02X", it)
        }
        updateAmbientDiagnostic("Sending color command: <$command>")
        enqueueAmbientCommand(command)
    }

    private fun maybeStartAmbientWarning() {
        val preferences = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
        if (ambientStatusPending || ambientPreviewStatusPending || ambientSliderEditing || ambientWarningRunning || ambientWarningRestoring || !sceneActive || reverseActive ||
            activeGatt == null || ambientWriteCharacteristic == null || !ambientNotificationsReady ||
            ambientCommandWritePending || ambientCommandQueue.isNotEmpty() ||
            !preferences.getBoolean(AMBIENT_WARNING_ENABLED, false) ||
            preferences.getBoolean(AMBIENT_WARNING_RESTORE, false) ||
            !ambientWarningGate.hasPending()) return
        ambientStatusPending = true
        ambientStatusRevision = ambientEditRevision
        ambientNotificationBuffer.clear()
        enqueueAmbientCommand("0A01")
        bleMainHandler.postDelayed(ambientStatusTimeout, 4000L)
    }

    private fun startAmbientWarning(status: AmbientControllerStatus) {
        val preferences = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
        if (!sceneActive || reverseActive || !ambientNotificationsReady || activeGatt == null ||
            !preferences.getBoolean(AMBIENT_WARNING_ENABLED, false) ||
            !ambientWarningGate.hasPending()) return
        val restoreStatus = status.withColors(
            preferences.getInt(AMBIENT_ZONE1_COLOR, status.color1),
            preferences.getInt(AMBIENT_ZONE2_COLOR, status.color2)
        )
        val saved = preferences.edit()
            .putString(AMBIENT_WARNING_STATUS, restoreStatus.serialize())
            .putBoolean(AMBIENT_WARNING_RESTORE, true)
            .commit()
        if (!saved) {
            Log.e("AeroDrive", "Could not save ambient settings for warning restoration")
            return
        }
        ambientWarningGate.markHandled()
        ambientWarningRunning = true
        updateAmbientWarningPreview(255)
        enqueueAmbientCommand("0700")
        enqueueAmbientCommand(AmbientControllerStatus.modeCommand(status.generation, 0))
        enqueueAmbientColor(Color.rgb(255, 96, 0))
        enqueueAmbientCommand("020005")
        enqueueAmbientCommand(AmbientControllerStatus.modeCommand(status.generation, if (status.generation == 0) 2 else 3))
        enqueueAmbientCommand("0701")
        bleMainHandler.post(ambientWarningTick)
    }

    private fun stopAmbientWarning() {
        ambientStatusPending = false
        bleMainHandler.removeCallbacks(ambientStatusTimeout)
        if (!ambientWarningRunning) return
        ambientWarningRunning = false
        ambientWarningGate.rearm()
        ambientNotificationBuffer.clear()
        updateAmbientWarningPreview(null)
        bleMainHandler.removeCallbacks(ambientWarningTick)
        if (activeGatt != null && ambientNotificationsReady) restoreAmbientAfterWarning()
    }

    private fun updateAmbientWarningPreview(channel: Int?) {
        ambientWarningChannel = channel
        ambientPreview?.setWarningChannel(channel)
    }

    private fun restoreAmbientAfterWarning() {
        val preferences = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
        if (!preferences.getBoolean(AMBIENT_WARNING_RESTORE, false) || ambientWarningRestoring) return
        bleMainHandler.removeCallbacks(ambientRestoreRetry)
        ambientWarningRestoring = true
        val status = preferences.getString(AMBIENT_WARNING_STATUS, null)?.let { AmbientControllerStatus.parse(it) }
        val commands = status?.restoreCommands() ?: AmbientWarningGate.restoreCommands(
            preferences.getInt(AMBIENT_WARNING_COLOR, Color.WHITE),
            preferences.getInt(AMBIENT_WARNING_LEVEL, defaultAmbientBrightness()),
            preferences.getBoolean(AMBIENT_WARNING_POWER, true)
        )
        commands.forEach { enqueueAmbientCommand(it) }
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
                if (ambientWarningRunning || ambientWarningRestoring) {
                    if (ambientWarningRunning) ambientWarningGate.markHandled()
                    ambientWarningRunning = false
                    ambientStatusPending = false
                    bleMainHandler.removeCallbacks(ambientStatusTimeout)
                    ambientNotificationBuffer.clear()
                    updateAmbientWarningPreview(null)
                    ambientWarningRestoring = false
                    bleMainHandler.removeCallbacks(ambientWarningTick)
                    disconnectBleDevice()
                    return
                }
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
            if (ambientWarningRunning) ambientWarningGate.markHandled()
            ambientWarningRunning = false
            updateAmbientWarningPreview(null)
            ambientWarningRestoring = false
            bleMainHandler.removeCallbacks(ambientWarningTick)
            showBleConnectionError("Bluetooth connection permission was denied")
        }
    }

    private fun clearAmbientLightSession(gatt: BluetoothGatt) {
        if (activeGatt !== gatt) return
        activeGatt = null
        ambientWriteCharacteristic = null
        ambientNotificationsReady = false
        ambientControllerGeneration = null
        activeBleDeviceName = null
        runOnUiThread {
            if (ambientWarningRunning) ambientWarningGate.markHandled()
            ambientWarningRunning = false
            ambientStatusPending = false
            bleMainHandler.removeCallbacks(ambientStatusTimeout)
            ambientNotificationBuffer.clear()
            updateAmbientWarningPreview(null)
            ambientWarningRestoring = false
            ambientRestoreVerifying = false
            bleMainHandler.removeCallbacks(ambientRestoreTimeout)
            bleMainHandler.removeCallbacks(ambientRestoreRetry)
            bleMainHandler.removeCallbacks(ambientWarningTick)
            ambientCommandQueue.clear()
            ambientCommandWritePending = false
            closeAmbientControls()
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
            .setItems(labels.toTypedArray()) { _, index ->
                val entry = devices[index]
                openAmbientControlsWhenReady = true
                connectToBleDevice(entry.device, entry.name)
            }
            .setNeutralButton("Scan again") { _, _ -> requestBleDiscovery() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    @SuppressLint("MissingPermission")
    private fun reconnectSavedAmbientDevice() {
        if (activeGatt != null || bleScanCallback != null || isFinishing || isDestroyed) return
        if (requiredBlePermissions().any {
                ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
            }) return
        val preferences = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
        val address = preferences.getString(SELECTED_BLE_ADDRESS, null) ?: return
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter ?: return
        try {
            if (!adapter.isEnabled) return
            connectToBleDevice(adapter.getRemoteDevice(address), preferences.getString(SELECTED_BLE_NAME, null))
        } catch (error: IllegalArgumentException) {
            Log.e("AeroDrive", "Saved ambient-light controller address is invalid", error)
        } catch (error: SecurityException) {
            Log.e("AeroDrive", "Bluetooth connection permission was denied", error)
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectToBleDevice(device: BluetoothDevice, name: String?) {
        disconnectBleDevice()
        activeBleDeviceName = name ?: "Unnamed BLE device"
        try {
            activeGatt = device.connectGatt(
                this,
                false,
                bleGattCallback,
                BluetoothDevice.TRANSPORT_LE
            )
            if (activeGatt == null) {
                activeBleDeviceName = null
                showBleConnectionError("Could not start BLE connection")
                return
            }
            bleMainHandler.removeCallbacks(ambientConnectionTimeout)
            bleMainHandler.postDelayed(ambientConnectionTimeout, BLE_CONNECT_TIMEOUT_MS)
        } catch (error: SecurityException) {
            activeBleDeviceName = null
            Log.e("AeroDrive", "BLE connection permission was denied", error)
            showBleConnectionError("Bluetooth connection permission was denied")
        } catch (error: IllegalStateException) {
            activeBleDeviceName = null
            Log.e("AeroDrive", "BLE connection could not start", error)
            showBleConnectionError("BLE connection could not start")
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
        Log.w("AeroDrive", message)
    }

    @SuppressLint("MissingPermission")
    private fun disconnectBleDevice() {
        bleMainHandler.removeCallbacks(ambientConnectionTimeout)
        val gatt = activeGatt
        activeGatt = null
        ambientWriteCharacteristic = null
        ambientNotificationsReady = false
        ambientControllerGeneration = null
        activeBleDeviceName = null
        runOnUiThread {
            if (ambientWarningRunning) ambientWarningGate.markHandled()
            ambientWarningRunning = false
            ambientStatusPending = false
            bleMainHandler.removeCallbacks(ambientStatusTimeout)
            ambientNotificationBuffer.clear()
            updateAmbientWarningPreview(null)
            ambientWarningRestoring = false
            ambientRestoreVerifying = false
            bleMainHandler.removeCallbacks(ambientRestoreTimeout)
            bleMainHandler.removeCallbacks(ambientRestoreRetry)
            bleMainHandler.removeCallbacks(ambientWarningTick)
            ambientCommandQueue.clear()
            ambientCommandWritePending = false
            closeAmbientControls()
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
              } catch (e) {}
            })();
            """.trimIndent(),
            null
        )
    }

    private fun openAppWidget() {
        if (appWidget == null) showSavedAppInWidget() else pickWidgetApp()
    }

    private fun showSavedAppInWidget() {
        val saved = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE).getString(APP_WIDGET_PACKAGE, null)
        if (saved == null) {
            pickWidgetApp()
            return
        }
        val label = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(saved, 0)).toString()
        } catch (error: PackageManager.NameNotFoundException) {
            Log.w("AeroDrive", "Widget app $saved is no longer installed", error)
            pickWidgetApp()
            return
        }
        showInWidget(LaunchableApp(saved, label))
    }

    private fun pickWidgetApp() {
        showAppList("Show app in widget") { app -> showInWidget(app) }
    }

    private fun showInWidget(app: LaunchableApp) {
        val panel = appWidget ?: AppWidgetPanel(this, ::pickWidgetApp, ::closeAppWidget, ::resizeAppWidget).also {
            it.visibility = View.INVISIBLE
            // Index 1 keeps the ambient panel and other overlays above the widget.
            appLayout.addView(it, 1, FrameLayout.LayoutParams(0, -1, Gravity.END))
            appWidget = it
        }
        getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE).edit()
            .putString(APP_WIDGET_PACKAGE, app.packageName)
            .putBoolean(APP_WIDGET_OPEN, true)
            .apply()
        panel.show(app.packageName, app.label)
        layoutAppWidget()
    }

    private fun closeAppWidget() {
        val panel = appWidget ?: return
        appWidget = null
        panel.release()
        appLayout.removeView(panel)
        getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE).edit().putBoolean(APP_WIDGET_OPEN, false).apply()
        setDashboardRightMargin(0)
    }

    private fun resizeAppWidget(fingerScreenX: Float) {
        if (appLayout.width <= 0) return
        val location = IntArray(2)
        appLayout.getLocationOnScreen(location)
        val fraction = (location[0] + appLayout.width - fingerScreenX) / appLayout.width
        getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE).edit()
            .putFloat(APP_WIDGET_WIDTH, fraction.coerceIn(APP_WIDGET_MIN_WIDTH, APP_WIDGET_MAX_WIDTH))
            .apply()
        layoutAppWidget()
    }

    private fun layoutAppWidget() {
        val panel = appWidget ?: return
        val full = isFullScreenWindow() ?: return
        val fraction = getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
            .getFloat(APP_WIDGET_WIDTH, APP_WIDGET_DEFAULT_WIDTH)
        val width = if (full) (appLayout.width * fraction).toInt() else 0
        panel.visibility = if (full) View.VISIBLE else View.INVISIBLE
        val params = panel.layoutParams as FrameLayout.LayoutParams
        if (full && params.width != width) {
            params.width = width
            panel.layoutParams = params
        }
        setDashboardRightMargin(width)
    }

    private fun setDashboardRightMargin(margin: Int) {
        val params = webView.layoutParams as FrameLayout.LayoutParams
        if (params.rightMargin == margin) return
        params.rightMargin = margin
        webView.layoutParams = params
    }

    private fun showLaunchableApps() {
        showAppList("Open app in floating window") { app ->
            getSharedPreferences(APP_PREFERENCES, MODE_PRIVATE)
                .edit()
                .putString(SELECTED_APP_PACKAGE, app.packageName)
                .apply()
            launchAppInFreeformWindow(app)
        }
    }

    private fun showAppList(title: String, onPicked: (LaunchableApp) -> Unit) {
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
            .setTitle(title)
            .setItems(apps.map { it.label }.toTypedArray()) { _, index -> onPicked(apps[index]) }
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

    private companion object {
        const val APP_PREFERENCES = "aerodrive_preferences"
        const val SELECTED_APP_PACKAGE = "selected_app_package"
        const val APP_WIDGET_PACKAGE = "app_widget_package"
        const val APP_WIDGET_OPEN = "app_widget_open"
        const val APP_WIDGET_WIDTH = "app_widget_width"
        const val APP_WIDGET_DEFAULT_WIDTH = 0.4f
        const val APP_WIDGET_MIN_WIDTH = 0.25f
        const val APP_WIDGET_MAX_WIDTH = 0.6f
        const val SELECTED_BLE_ADDRESS = "selected_ble_address"
        const val SELECTED_BLE_NAME = "selected_ble_name"
        const val SELECTED_BLE_COLOR = "selected_ble_color"
        const val AMBIENT_PREVIEW_POWER = "ambient_preview_power"
        const val AMBIENT_BRIGHTNESS = "ambient_brightness"
        const val AMBIENT_ZONE1_COLOR = "ambient_zone1_color"
        const val AMBIENT_ZONE2_COLOR = "ambient_zone2_color"
        const val AMBIENT_ZONE1_LEVEL = "ambient_zone1_level"
        const val AMBIENT_ZONE2_LEVEL = "ambient_zone2_level"
        const val AMBIENT_SELECTED_ZONE = "ambient_selected_zone"
        const val AMBIENT_MATCH_ZONES = "ambient_match_zones"
        const val AMBIENT_AUTO_BRIGHTNESS = "ambient_auto_brightness"
        const val AMBIENT_WALLPAPER_SYNC = "ambient_wallpaper_sync"
        const val AMBIENT_WARNING_ENABLED = "ambient_warning_enabled"
        const val AMBIENT_BREATHING = "ambient_breathing"
        const val AMBIENT_WARNING_RESTORE = "ambient_warning_restore"
        const val AMBIENT_USER_POWER = "ambient_user_power"
        const val AMBIENT_RESTORE_DELAY_MS = 1_500L
        const val AMBIENT_RESTORE_REPEAT_MS = 6_000L
        const val AMBIENT_WARNING_RESTORE_ATTEMPTS = 3
        const val WAKE_BARS_VISIBLE_MS = 600L
        const val WAKE_PROBE_DELAY_MS = 1_500L
        const val WAKE_SURFACE_DELAY_MS = 1_500L
        const val WAKE_SURFACE_GAP_MS = 250L
        const val WAKE_FRAME_TIMEOUT_MS = 6_000L
        const val FYT_ACC_ON = "com.fyt.boot.ACCON"
        const val FYT_ACC_OFF = "com.fyt.boot.ACCOFF"
        const val AMBIENT_WARNING_COLOR = "ambient_warning_color"
        const val AMBIENT_WARNING_LEVEL = "ambient_warning_level"
        const val AMBIENT_WARNING_POWER = "ambient_warning_power"
        const val AMBIENT_WARNING_STATUS = "ambient_warning_status"
        const val BLE_SCAN_DURATION_MS = 12_000L
        const val BLE_RETRY_INTERVAL_MS = 10_000L
        const val BLE_CONNECT_TIMEOUT_MS = 20_000L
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
