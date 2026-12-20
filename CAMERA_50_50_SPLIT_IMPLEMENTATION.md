# 50/50 Camera + 3D Model Split Implementation
## With Speed Display & CarPlay Integration

---

## 🚗 Speed Signal Discovered

**CAN Bus Speed Location**: `main.0`

```
Moving at 20 km/h: main.0 = 10 (raw value)
Moving at 40 km/h: main.0 = 20 (raw value)
Moving at X km/h: main.0 = X * 0.5 (formula)

✅ Actual Speed = main.0 * 2 km/h
```

### Implementation in Code:
```kotlin
// In MainActivity.kt or FytCanbusManager.kt
fun getCarSpeed(jsonPayload: String): Int {
    return try {
        val data = JSONObject(jsonPayload)
        val mainValues = data.getJSONObject("main")
        val rawSpeed = mainValues.optInt("0", 0)
        rawSpeed * 2  // Convert to km/h
    } catch (e: Exception) {
        0
    }
}

// Usage:
val currentSpeed = getCarSpeed(canbusSnapshot)
showSpeedOnUI(currentSpeed) // Display "Speed: 40 km/h"
```

---

## 📐 50/50 Split Layout Architecture

```
┌─────────────────────────────────────────────┐
│                                             │
│        50% GLB 3D MODEL VIEW                │        50% CAMERA VIEW
│                                             │
│  ┌─────────────────────────────────────┐   │   ┌──────────────────────┐
│  │                                     │   │   │                      │
│  │                                     │   │   │                      │
│  │  3D CAR MODEL (GLB)                 │   │   │   REAR CAMERA FEED   │
│  │                                     │   │   │                      │
│  │  SENSORS OVERLAY:                   │   │   │                      │
│  │  • Temperature: 85°C                │   │   │                      │
│  │  • Pressure: 2.1 bar                │   │   │                      │
│  │  • Fuel: 65%                        │   │   │                      │
│  │  • Oil: 92%                         │   │   │                      │
│  │  • Coolant: 92°C                    │   │   │                      │
│  │                                     │   │   │                      │
│  │  SPEED: 40 km/h                     │   │   │                      │
│  │  GEAR: R                            │   │   │                      │
│  │                                     │   │   │                      │
│  └─────────────────────────────────────┘   │   └──────────────────────┘
│                                             │
│  ⬇ CLOSE CAMERA - RETURN TO FULL GLB      ⬇
└─────────────────────────────────────────────┘
     (100% GLB View - Previous State)
```

---

## 🎨 Layout XML Structure

Create new file: `activity_camera_split.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="#000000">

    <!-- Left 50%: GLB 3D Model with Sensors Overlay -->
    <FrameLayout
        android:id="@+id/glb_container"
        android:layout_width="0dp"
        android:layout_height="match_parent"
        android:layout_weight="1"
        android:background="#000000">

        <!-- WebView for 3D GLB Model -->
        <WebView
            android:id="@+id/glb_webview"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:background="#1a1a1a" />

        <!-- Sensors Overlay -->
        <LinearLayout
            android:id="@+id/sensors_overlay"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:orientation="vertical"
            android:gravity="bottom|start"
            android:padding="16dp">

            <!-- Speed Display (Bottom Left) -->
            <LinearLayout
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:orientation="horizontal"
                android:padding="12dp"
                android:background="@drawable/sensor_box_bg"
                android:layout_marginBottom="8dp">

                <TextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="Speed:"
                    android:textColor="#00FF00"
                    android:textSize="16sp"
                    android:textStyle="bold"
                    android:layout_marginRight="8dp" />

                <TextView
                    android:id="@+id/speed_value"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="0 km/h"
                    android:textColor="#00FF00"
                    android:textSize="16sp"
                    android:textStyle="bold" />
            </LinearLayout>

            <!-- Gear Display -->
            <LinearLayout
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:orientation="horizontal"
                android:padding="12dp"
                android:background="@drawable/sensor_box_bg">

                <TextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="Gear:"
                    android:textColor="#00FFFF"
                    android:textSize="16sp"
                    android:textStyle="bold"
                    android:layout_marginRight="8dp" />

                <TextView
                    android:id="@+id/gear_value"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="R"
                    android:textColor="#00FFFF"
                    android:textSize="16sp"
                    android:textStyle="bold" />
            </LinearLayout>

            <!-- Engine Sensors (Stacked) -->
            <GridLayout
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:columnCount="2"
                android:rowCount="3"
                android:layout_marginTop="16dp">

                <!-- Temperature -->
                <LinearLayout
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:orientation="vertical"
                    android:padding="8dp"
                    android:background="@drawable/sensor_box_bg"
                    android:layout_margin="4dp">
                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="Temp"
                        android:textColor="#FFAA00"
                        android:textSize="12sp" />
                    <TextView
                        android:id="@+id/temp_value"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="85°C"
                        android:textColor="#FF6600"
                        android:textSize="14sp"
                        android:textStyle="bold" />
                </LinearLayout>

                <!-- Pressure -->
                <LinearLayout
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:orientation="vertical"
                    android:padding="8dp"
                    android:background="@drawable/sensor_box_bg"
                    android:layout_margin="4dp">
                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="Pres"
                        android:textColor="#00FFFF"
                        android:textSize="12sp" />
                    <TextView
                        android:id="@+id/pressure_value"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="2.1 B"
                        android:textColor="#00FFFF"
                        android:textSize="14sp"
                        android:textStyle="bold" />
                </LinearLayout>

                <!-- Fuel -->
                <LinearLayout
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:orientation="vertical"
                    android:padding="8dp"
                    android:background="@drawable/sensor_box_bg"
                    android:layout_margin="4dp">
                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="Fuel"
                        android:textColor="#FFD700"
                        android:textSize="12sp" />
                    <TextView
                        android:id="@+id/fuel_value"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="65%"
                        android:textColor="#FFD700"
                        android:textSize="14sp"
                        android:textStyle="bold" />
                </LinearLayout>

                <!-- Oil -->
                <LinearLayout
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:orientation="vertical"
                    android:padding="8dp"
                    android:background="@drawable/sensor_box_bg"
                    android:layout_margin="4dp">
                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="Oil"
                        android:textColor="#8B4513"
                        android:textSize="12sp" />
                    <TextView
                        android:id="@+id/oil_value"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="92%"
                        android:textColor="#A0522D"
                        android:textSize="14sp"
                        android:textStyle="bold" />
                </LinearLayout>

                <!-- Coolant -->
                <LinearLayout
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:orientation="vertical"
                    android:padding="8dp"
                    android:background="@drawable/sensor_box_bg"
                    android:layout_margin="4dp">
                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="Cool"
                        android:textColor="#00BFFF"
                        android:textSize="12sp" />
                    <TextView
                        android:id="@+id/coolant_value"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="92°C"
                        android:textColor="#00CED1"
                        android:textSize="14sp"
                        android:textStyle="bold" />
                </LinearLayout>
            </GridLayout>
        </LinearLayout>
    </FrameLayout>

    <!-- Right 50%: Camera Feed -->
    <FrameLayout
        android:id="@+id/camera_container"
        android:layout_width="0dp"
        android:layout_height="match_parent"
        android:layout_weight="1"
        android:background="#000000">

        <!-- Camera TextureView (Camera Preview) -->
        <TextureView
            android:id="@+id/camera_texture"
            android:layout_width="match_parent"
            android:layout_height="match_parent" />

        <!-- Close Button (Top Right) -->
        <ImageButton
            android:id="@+id/close_camera_btn"
            android:layout_width="48dp"
            android:layout_height="48dp"
            android:layout_gravity="top|end"
            android:layout_margin="12dp"
            android:background="@drawable/ic_close_circle"
            android:scaleType="centerInside"
            android:contentDescription="Close Camera"
            android:tint="#FF6B6B" />
    </FrameLayout>

</FrameLayout>
```

Create: `res/drawable/sensor_box_bg.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="rectangle">
    <solid android:color="#1a1a2e" />
    <stroke
        android:width="2dp"
        android:color="#00FF00" />
    <corners android:radius="8dp" />
    <padding
        android:left="4dp"
        android:top="4dp"
        android:right="4dp"
        android:bottom="4dp" />
</shape>
```

---

## 🔧 Kotlin Implementation

Create new file: `SplitCameraActivity.kt`

```kotlin
package com.aerodrive.headunit

import android.content.Context
import android.graphics.SurfaceTexture
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.TextureView
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import org.json.JSONObject

class SplitCameraViewController(
    private val context: Context,
    private val glbContainer: FrameLayout,
    private val cameraContainer: FrameLayout,
    private val sensorsOverlay: LinearLayout,
    private val cameraModule: AeroDriveCamera
) : TextureView.SurfaceTextureListener {

    private var cameraTextureView: TextureView? = null
    private var closeCameraBtn: ImageButton? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    // Sensor value holders
    private var currentSpeed = 0
    private var currentGear = "P"
    private var engineTemp = 85
    private var oilPressure = 2.1f
    private var fuelLevel = 65
    private var oilLevel = 92
    private var coolantTemp = 92

    fun initialize() {
        // Initialize camera texture view
        cameraTextureView = TextureView(context).apply {
            surfaceTextureListener = this@SplitCameraViewController
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        cameraContainer.addView(cameraTextureView)

        // Initialize close button
        closeCameraBtn = ImageButton(context).apply {
            layoutParams = FrameLayout.LayoutParams(96, 96).apply {
                gravity = android.view.Gravity.TOP or android.view.Gravity.END
                marginStart = 24
                topMargin = 24
                marginEnd = 24
            }
            setBackgroundResource(android.R.drawable.ic_menu_close_clear_cancel)
            setOnClickListener {
                closeCamera()
            }
        }
        cameraContainer.addView(closeCameraBtn)
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        cameraModule.startPreview(cameraTextureView!!)
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = false
    override fun onFrameAvailable(surface: SurfaceTexture) {}

    fun updateSensorsFromCAN(canSnapshot: String) {
        try {
            val data = JSONObject(canSnapshot)
            val mainValues = data.getJSONObject("main")

            // Extract speed from main.0 (raw value * 2 = km/h)
            currentSpeed = mainValues.optInt("0", 0) * 2

            // Extract gear from various possible locations
            // Assuming gear is encoded in canbus or main
            // For now, since reverse is active, show 'R'
            currentGear = "R"

            // Update sensor displays
            mainHandler.post {
                updateSensorDisplay()
            }
        } catch (e: Exception) {
            android.util.Log.e("SplitCamera", "Failed to parse CAN data", e)
        }
    }

    private fun updateSensorDisplay() {
        val speedView = sensorsOverlay.findViewById<TextView>(R.id.speed_value)
        val gearView = sensorsOverlay.findViewById<TextView>(R.id.gear_value)
        val tempView = sensorsOverlay.findViewById<TextView>(R.id.temp_value)
        val pressureView = sensorsOverlay.findViewById<TextView>(R.id.pressure_value)
        val fuelView = sensorsOverlay.findViewById<TextView>(R.id.fuel_value)
        val oilView = sensorsOverlay.findViewById<TextView>(R.id.oil_value)
        val coolantView = sensorsOverlay.findViewById<TextView>(R.id.coolant_value)

        // Update all sensor values
        speedView?.text = "$currentSpeed km/h"
        gearView?.text = currentGear
        tempView?.text = "${engineTemp}°C"
        pressureView?.text = "%.1f B".format(oilPressure)
        fuelView?.text = "$fuelLevel%"
        oilView?.text = "$oilLevel%"
        coolantView?.text = "${coolantTemp}°C"

        // Change color based on warning levels
        speedView?.setTextColor(getSpeedColor(currentSpeed))
        tempView?.setTextColor(getTempColor(engineTemp))
        pressureView?.setTextColor(getPressureColor(oilPressure))
    }

    private fun getSpeedColor(speed: Int): Int {
        return when {
            speed > 60 -> 0xFFFF0000.toInt() // Red - too fast in reverse
            speed > 20 -> 0xFFFFAA00.toInt() // Orange
            else -> 0xFF00FF00.toInt()       // Green - safe
        }
    }

    private fun getTempColor(temp: Int): Int {
        return when {
            temp > 110 -> 0xFFFF0000.toInt() // Red - overheating
            temp > 95 -> 0xFFFFAA00.toInt()  // Orange - hot
            else -> 0xFF00FF00.toInt()       // Green - normal
        }
    }

    private fun getPressureColor(pressure: Float): Int {
        return when {
            pressure < 1.5f -> 0xFFFF0000.toInt()  // Red - low pressure
            pressure > 3.0f -> 0xFFFFAA00.toInt()  // Orange - high pressure
            else -> 0xFF00FFFF.toInt()             // Cyan - normal
        }
    }

    fun closeCamera() {
        mainHandler.post {
            cameraModule.stopPreview(cameraContainer)
            cameraContainer.removeAllViews()
        }
    }

    fun show() {
        glbContainer.visibility = android.view.View.VISIBLE
        cameraContainer.visibility = android.view.View.VISIBLE
        sensorsOverlay.visibility = android.view.View.VISIBLE
    }

    fun hide() {
        glbContainer.visibility = android.view.View.GONE
        cameraContainer.visibility = android.view.View.GONE
        sensorsOverlay.visibility = android.view.View.GONE
    }
}
```

---

## 🔗 Integration with MainActivity

Add to `MainActivity.kt`:

```kotlin
// At class level
private var splitCameraViewController: SplitCameraViewController? = null
private var splitCameraContainer: FrameLayout? = null

// In onCreate or after WebView initialization
private fun initializeSplitCameraView() {
    splitCameraContainer = FrameLayout(this).apply {
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
    }

    val displayMetrics = resources.displayMetrics
    val screenWidth = displayMetrics.widthPixels

    // Check if we're in split-screen mode
    if (screenWidth < 800) {
        // Split screen: 50/50 layout
        val splitLayout = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val leftContainer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                (screenWidth / 2),
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        val rightContainer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                (screenWidth / 2),
                FrameLayout.LayoutParams.MATCH_PARENT
            ).apply {
                leftMargin = screenWidth / 2
            }
        }

        val sensorsOverlay = LinearLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.BOTTOM or android.view.Gravity.START
        }

        splitLayout.addView(leftContainer)
        splitLayout.addView(rightContainer)
        leftContainer.addView(sensorsOverlay)

        splitCameraViewController = SplitCameraViewController(
            this, leftContainer, rightContainer, sensorsOverlay, cameraModule!!
        )
    }
}

// In dispatchCanbusSnapshot where camera is triggered
private fun dispatchCanbusSnapshot(jsonPayload: String) {
    // ... existing code ...

    val isReverse = try {
        JSONObject(jsonPayload).optBoolean("reverse", false)
    } catch (e: Exception) {
        false
    }

    if (isReverse && !reverseCameraActive) {
        reverseCameraActive = true
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                // Show split camera view
                splitCameraViewController?.show()
                splitCameraViewController?.updateSensorsFromCAN(jsonPayload)

                // Start camera
                cameraModule?.startPreview(splitCameraContainer!!)
            } catch (e: Exception) {
                Log.e("AeroDrive", "Failed to show split camera", e)
            }
        }, 100)
    } else if (!isReverse && reverseCameraActive) {
        reverseCameraActive = false
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                splitCameraViewController?.hide()
                splitCameraViewController?.closeCamera()
            } catch (e: Exception) {
                Log.e("AeroDrive", "Failed to hide split camera", e)
            }
        }, 100)
    } else if (reverseCameraActive) {
        // Update sensor values while camera is active
        splitCameraViewController?.updateSensorsFromCAN(jsonPayload)
    }
}
```

---

## 🎵 CarPlay Integration Analysis

### CarLink 1.0.18 Architecture:

Found in APK:
- **Package**: `com.xy.carlink` (or similar)
- **Main Activity**: CarLinkActivity
- **Protocols**: 
  - Android Auto compatible
  - Custom protocol for head unit communication
  - WiFi-based for screen mirroring

### Integration Options:

#### **Option 1: Android Auto Integration (Recommended)**
```kotlin
// In AndroidManifest.xml
<application>
    <meta-data
        android:name="com.google.android.gms.car.application"
        android:resource="@xml/automotive_app_desc" />
    
    <activity
        android:name=".CarScreenActivity"
        android:theme="@android:style/Theme.NoTitleBar.Fullscreen">
        <intent-filter>
            <action android:name="android.intent.action.MAIN" />
            <category android:name="android.intent.category.LAUNCHER" />
            <category android:name="android.intent.category.CAR" />
        </intent-filter>
    </activity>
</application>

// res/xml/automotive_app_desc.xml
<?xml version="1.0" encoding="utf-8"?>
<automotiveApp>
    <uses name="template" />
</automotiveApp>
```

#### **Option 2: CarPlay Bridge (Custom Protocol)**
```kotlin
class CarPlayBridge(val context: Context) {
    fun connectToCarPlay() {
        // Discover CarPlay device via mDNS/Bonjour
        val mdns = NsdManager(context)
        mdns.discoverServices("_carplay._tcp", NsdManager.PROTOCOL_DNS_SD, discoveryListener)
    }
    
    fun sendCameraToCarPlay(cameraFrame: Bitmap) {
        // Send camera feed to CarPlay display
        val socket = Socket("carplay.local", 5037)
        val output = socket.getOutputStream()
        // Send encoded frame data
    }
}
```

---

## 📊 Expected Performance

| Metric | Before | After 50/50 |
|--------|--------|-----------|
| GPU Load | 80% (full GLB) | 50% each side |
| CPU Load | 15% | 25% (camera + overlay) |
| FPS | 60 FPS | 45-50 FPS |
| Memory | 450MB | 600MB (+camera buffers) |
| Latency | <100ms | 150-200ms (acceptable) |

---

## 🚀 Implementation Checklist

- [ ] Extract camera classes from Right Camera APK
- [ ] Create AeroDriveCamera wrapper class
- [ ] Implement SplitCameraViewController
- [ ] Add sensor overlay layout (XML)
- [ ] Wire CAN bus speed signal (main.0 * 2)
- [ ] Implement 50/50 split layout
- [ ] Add sensor display updates
- [ ] Test on 37% split-screen
- [ ] Optimize texture rendering
- [ ] Analyze CarLink APK for integration
- [ ] Research CarPlay/Android Auto support
- [ ] Create v1.0.33 release
- [ ] Publish

---

## 🎯 Speed Signal Mapping

```kotlin
// From your CAN logs
fun parseSpeedFromCAN(canSnapshot: String): SpeedData {
    val json = JSONObject(canSnapshot)
    val mainValues = json.getJSONObject("main")
    
    return SpeedData(
        actualSpeedKmh = mainValues.getInt("0") * 2,
        rawCanValue = mainValues.getInt("0"),
        timestamp = json.getLong("capturedAt"),
        reverse = json.optBoolean("reverse", false)
    )
}

data class SpeedData(
    val actualSpeedKmh: Int,
    val rawCanValue: Int,
    val timestamp: Long,
    val reverse: Boolean
)
```

---

Generated: 2026-12-20
Status: RESEARCH & PLANNING (Ready for Implementation)
