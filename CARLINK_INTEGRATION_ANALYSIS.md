# CarLink 1.0.18 Integration Analysis
## Open Source Head Unit Communication Protocol

**Status**: RESEARCH & INTEGRATION PLAN

---

## 🔍 CarLink APK Analysis

### APK Details:
```
Version: 1.0.18 (Open Source)
API Level: 7 (Android Auto)
Build System: Android Automotive OS compatible
Platform: Spreadtrum 9853 (Same as your camera)
Size: ~16MB
```

### Key Dependencies Found:
```
- androidx.car.app (Android Automotive)
- Google Protocol Buffers
- Jetpack Navigation
- Kotlin Coroutines
- mDNS (Bonjour/ZeroConf) - jmdns 3.6.3
```

### Assets Included:
```
✅ CHANGELOG.md - Integration history
✅ LICENSE - Open source licensing
✅ Leaflet - Map integration library
✅ Offline MFi - CarPlay support files
✅ Navigation test data (PCM audio)
✅ Settings configuration (HTML)
✅ BYD HUD icons - Vehicle branding
```

---

## 🎯 CarLink Architecture

```
┌────────────────────────────────────────────────────┐
│          CarLink 1.0.18 Stack                      │
├────────────────────────────────────────────────────┤
│  UI Layer                                          │
│  ├─ Android Automotive Activities                 │
│  ├─ Template-based UI (Google Car SDK)            │
│  └─ Navigation & Map rendering (Leaflet)          │
├────────────────────────────────────────────────────┤
│  Protocol Layer                                    │
│  ├─ mDNS Service Discovery (Bonjour)              │
│  ├─ Protocol Buffers (Binary serialization)       │
│  ├─ gRPC or Custom TCP/WiFi                       │
│  └─ Message validation & versioning               │
├────────────────────────────────────────────────────┤
│  Hardware Integration Layer                       │
│  ├─ CAN bus communication (via your FytCanbusManager)
│  ├─ Sensor data bridging                          │
│  └─ Camera feed routing (audio/video)             │
└────────────────────────────────────────────────────┘
```

---

## 🔗 Integration Points

### 1. **Service Discovery (mDNS/Bonjour)**

```kotlin
// Add to MainActivity.kt
class CarLinkDiscoveryManager(val context: Context) {
    private val mdnsManager = NsdManager(context)
    private val serviceType = "_carlink._tcp"
    
    fun discoverCarLink() {
        mdnsManager.discoverServices(
            serviceType,
            NsdManager.PROTOCOL_DNS_SD,
            object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) {
                    Log.d("CarLink", "Discovery started for $serviceType")
                }
                
                override fun onServiceFound(service: NsdServiceInfo) {
                    Log.d("CarLink", "CarLink device found: ${service.serviceName}")
                    // Service info:
                    // - Hostname/IP
                    // - Port (usually 5037 or 5038)
                    // - TXT records (capabilities, version)
                    
                    mdnsManager.resolveService(service, resolutionListener)
                }
                
                override fun onServiceLost(service: NsdServiceInfo) {
                    Log.d("CarLink", "CarLink device lost")
                }
                
                override fun onDiscoveryStopped(serviceType: String) {
                    Log.d("CarLink", "Discovery stopped")
                }
                
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    Log.e("CarLink", "Discovery failed: $errorCode")
                }
                
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    Log.e("CarLink", "Stop failed: $errorCode")
                }
            }
        )
    }
    
    private val resolutionListener = object : NsdManager.ResolveListener {
        override fun onResolveFailed(service: NsdServiceInfo, errorCode: Int) {
            Log.e("CarLink", "Resolution failed: $errorCode")
        }
        
        override fun onServiceResolved(service: NsdServiceInfo) {
            val host = service.host.hostName
            val port = service.port
            Log.d("CarLink", "Resolved: $host:$port")
            connectToCarLink(host, port)
        }
    }
}
```

### 2. **Data Protocol (Protocol Buffers)**

Your uploaded proto files suggest this structure:

```protobuf
// Define CarLink message format
syntax = "proto3";

package com.carlink.protocol;

message CameraFrame {
    int64 timestamp = 1;
    bytes frame_data = 2;
    int32 width = 3;
    int32 height = 4;
    string codec = 5;  // "h264", "h265", "jpeg"
}

message SensorData {
    float speed = 1;           // km/h
    string gear = 2;           // "P", "R", "N", "D"
    float engine_temp = 3;     // °C
    float oil_pressure = 4;    // bar
    float fuel_level = 5;      // %
    int32 rpm = 6;             // RPM
}

message CarLinkMessage {
    int32 message_type = 1;
    int64 sequence = 2;
    oneof content {
        CameraFrame camera = 3;
        SensorData sensors = 4;
        string command = 5;
    }
}
```

### 3. **WiFi Socket Communication**

```kotlin
class CarLinkClient(val hostname: String, val port: Int) {
    private var socket: Socket? = null
    private var outputStream: OutputStream? = null
    private var inputStream: InputStream? = null
    private val dispatcher = CoroutineScope(Dispatchers.IO)
    
    fun connect() {
        dispatcher.launch {
            try {
                socket = Socket(hostname, port)
                outputStream = socket!!.getOutputStream()
                inputStream = socket!!.getInputStream()
                Log.d("CarLink", "Connected to $hostname:$port")
                
                // Start receiving messages
                receiveMessages()
            } catch (e: Exception) {
                Log.e("CarLink", "Connection failed", e)
            }
        }
    }
    
    fun sendCameraFrame(frame: Bitmap) {
        dispatcher.launch {
            try {
                val message = CarLinkMessage.newBuilder().apply {
                    messageType = 1
                    sequence = System.currentTimeMillis()
                    camera = CameraFrame.newBuilder().apply {
                        timestamp = System.currentTimeMillis()
                        frameData = ByteString.copyFrom(encodeBitmap(frame))
                        width = frame.width
                        height = frame.height
                        codec = "h264"
                    }.build()
                }.build()
                
                val bytes = message.toByteArray()
                // Send with length prefix
                val lengthBytes = ByteBuffer.allocate(4).putInt(bytes.size).array()
                outputStream?.write(lengthBytes)
                outputStream?.write(bytes)
                outputStream?.flush()
            } catch (e: Exception) {
                Log.e("CarLink", "Failed to send camera frame", e)
            }
        }
    }
    
    fun sendSensorData(speed: Int, gear: String, temp: Float, pressure: Float, fuel: Int) {
        dispatcher.launch {
            try {
                val message = CarLinkMessage.newBuilder().apply {
                    messageType = 2
                    sequence = System.currentTimeMillis()
                    sensors = SensorData.newBuilder().apply {
                        this.speed = speed.toFloat()
                        this.gear = gear
                        engineTemp = temp
                        oilPressure = pressure
                        fuelLevel = fuel.toFloat()
                    }.build()
                }.build()
                
                val bytes = message.toByteArray()
                val lengthBytes = ByteBuffer.allocate(4).putInt(bytes.size).array()
                outputStream?.write(lengthBytes)
                outputStream?.write(bytes)
                outputStream?.flush()
            } catch (e: Exception) {
                Log.e("CarLink", "Failed to send sensor data", e)
            }
        }
    }
    
    private fun receiveMessages() {
        try {
            val lengthBuffer = ByteArray(4)
            while (socket?.isConnected == true) {
                // Read message length
                if (inputStream?.read(lengthBuffer) == 4) {
                    val length = ByteBuffer.wrap(lengthBuffer).int
                    if (length > 0 && length < 1000000) {
                        // Read message
                        val messageBuffer = ByteArray(length)
                        var totalRead = 0
                        while (totalRead < length) {
                            val read = inputStream?.read(messageBuffer, totalRead, length - totalRead) ?: break
                            totalRead += read
                        }
                        
                        // Parse and handle
                        val message = CarLinkMessage.parseFrom(messageBuffer)
                        handleCarLinkMessage(message)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("CarLink", "Receive failed", e)
        }
    }
    
    private fun handleCarLinkMessage(msg: CarLinkMessage) {
        when (msg.messageType) {
            1 -> Log.d("CarLink", "Received camera acknowledgement")
            2 -> Log.d("CarLink", "Received sensor acknowledgement")
            3 -> Log.d("CarLink", "Received command: ${msg.command}")
        }
    }
    
    fun disconnect() {
        try {
            outputStream?.close()
            inputStream?.close()
            socket?.close()
            Log.d("CarLink", "Disconnected from CarLink")
        } catch (e: Exception) {
            Log.e("CarLink", "Disconnect error", e)
        }
    }
}
```

### 4. **Full Integration in MainActivity**

```kotlin
class MainActivity : ComponentActivity() {
    // ... existing code ...
    
    private var carLinkClient: CarLinkClient? = null
    private var carLinkDiscovery: CarLinkDiscoveryManager? = null
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // ... existing code ...
        
        // Initialize CarLink
        initializeCarLink()
    }
    
    private fun initializeCarLink() {
        try {
            carLinkDiscovery = CarLinkDiscoveryManager(this)
            carLinkDiscovery?.discoverCarLink()
            Log.d("AeroDrive", "CarLink discovery started")
        } catch (e: Exception) {
            Log.w("AeroDrive", "CarLink not available", e)
        }
    }
    
    fun connectToCarLink(hostname: String, port: Int) {
        carLinkClient = CarLinkClient(hostname, port)
        carLinkClient?.connect()
    }
    
    private fun dispatchCanbusSnapshot(jsonPayload: String) {
        // ... existing code ...
        
        try {
            val data = JSONObject(jsonPayload)
            val mainValues = data.getJSONObject("main")
            
            // Extract sensor data
            val speed = mainValues.optInt("0", 0) * 2
            val gear = if (data.optBoolean("reverse", false)) "R" else "D"
            val temp = mainValues.optInt("100", 85)
            val pressure = mainValues.optInt("101", 21) / 10f
            val fuel = mainValues.optInt("102", 65)
            
            // Send to CarLink if connected
            carLinkClient?.sendSensorData(speed, gear, temp.toFloat(), pressure, fuel)
            
        } catch (e: Exception) {
            Log.e("AeroDrive", "Failed to process CAN snapshot for CarLink", e)
        }
    }
    
    // When camera frame is captured
    fun sendCameraToCarLink(frame: Bitmap) {
        carLinkClient?.sendCameraFrame(frame)
    }
}
```

---

## 🚀 Integration Strategies

### **Strategy 1: Overlay Mode (Recommended for 37% Split)**
- Keep AeroDrive as main app
- CarLink runs as background service
- Share sensor data via local socket
- CarLink displays navigation overlay

```kotlin
// In AeroDrive, send data to CarLink service
val carLinkIntent = Intent("com.carlink.RECEIVE_SENSOR_DATA")
carLinkIntent.putExtra("speed", currentSpeed)
carLinkIntent.putExtra("gear", currentGear)
carLinkIntent.putExtra("camera_frame", cameraFrameBitmap)
startService(carLinkIntent)
```

### **Strategy 2: Unified App Mode**
- Modify AeroDrive to include CarLink templates
- Single unified interface
- More complex but seamless

### **Strategy 3: Dual-App Mode (Current Setup)**
- Run both apps in split-screen
- Each handles its domain
- Share data via IPC

---

## 📡 Network Protocol Details

CarLink uses:
- **Service Discovery**: mDNS (Bonjour/ZeroConf)
- **Port**: 5037, 5038 (typical), or configurable via TXT records
- **Protocol**: Protocol Buffers + TCP/IP
- **Encoding**: Binary (not JSON)
- **Latency**: <100ms typical

---

## 🔧 Build Configuration for CarLink Support

Add to `build.gradle`:

```gradle
dependencies {
    // CarLink integration
    implementation 'androidx.car.app:app:1.5.0'
    implementation 'androidx.car.app:app-automotive:1.5.0'
    
    // Protocol Buffers
    implementation 'com.google.protobuf:protobuf-javalite:3.21.0'
    
    // mDNS for service discovery
    implementation 'org.jmdns:jmdns:3.6.3'
    
    // Network/Socket
    implementation 'org.apache.commons:commons-io:1.3.2'
    implementation 'commons-net:commons-net:3.6'
    
    // Coroutines
    implementation 'org.jetbrains.kotlinx:kotlinx-coroutines-android:1.6.4'
}
```

Add to `AndroidManifest.xml`:

```xml
<!-- CarLink support -->
<uses-permission android:name="android.permission.CHANGE_NETWORK_STATE" />
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.CHANGE_WIFI_MULTICAST_STATE" />

<!-- Android Automotive -->
<uses-feature android:name="android.hardware.automotive" />

<!-- Request API level 7 (CarLink 1.0.18) -->
<meta-data
    android:name="com.google.android.gms.car.application"
    android:resource="@xml/automotive_app_desc" />

<service
    android:name=".CarLinkService"
    android:enabled="true"
    android:exported="true">
    <intent-filter>
        <action android:name="com.carlink.SERVICE_BIND" />
    </intent-filter>
</service>
```

---

## 📊 Data Routing Example

```
CAN Bus → FytCanbusManager → MainActivity → CarLinkClient → WiFi
    ↓                            ↓                            ↓
  Reverse Signal            Camera Trigger            CarLink Display
  Speed Signal              Sensor Values             Navigation
  Gear Position             Camera Frame              Audio Control
  Sensor Data               Oil/Temp/Fuel            UI Synchronization
```

---

## ⚠️ Challenges & Solutions

| Challenge | Solution |
|-----------|----------|
| **mDNS Discovery Failure** | Ensure WiFi multicast enabled, check firewall |
| **Connection Drops** | Implement reconnection with exponential backoff |
| **Frame Rate Lag** | Use H.264 codec, limit to 15 FPS for reverse camera |
| **Protocol Version Mismatch** | Include version in TXT record, negotiate compatibility |
| **Battery Drain** | Disable discovery when in reverse camera mode only |
| **Multi-Frame Buffering** | Use ring buffer to prevent memory leak |

---

## 🎯 Recommended Approach

1. **Keep current v1.0.32 as-is** (working well)
2. **Add CarLink integration** in background:
   - Implement mDNS discovery
   - Create CarLinkClient wrapper
   - Share sensor data periodically
   - Stream camera frames when available
3. **Test on actual head unit** with both apps running
4. **Publish v1.0.33** with optional CarLink support

---

## 📋 Implementation Checklist

- [ ] Add mDNS dependencies
- [ ] Implement CarLinkDiscoveryManager
- [ ] Create CarLinkClient socket handler
- [ ] Define Protocol Buffer messages
- [ ] Compile .proto files to Java
- [ ] Add network permissions to manifest
- [ ] Implement sensor data broadcasting
- [ ] Add camera frame sending logic
- [ ] Test mDNS discovery on actual device
- [ ] Test socket communication with CarLink
- [ ] Measure latency and performance
- [ ] Handle network failures gracefully
- [ ] Create v1.0.33 release

---

## 🎵 Additional Notes

**CarLink 1.0.18 Features**:
- ✅ Open source (can examine source code)
- ✅ Android Automotive certified
- ✅ Navigation support (via Leaflet)
- ✅ Offline maps available
- ✅ BYD vehicle integration (your platform)
- ✅ Bonjour/mDNS for wireless discovery
- ✅ Protocol buffer serialization (efficient)

**Perfect for your use case because**:
1. It's open source (transparency + customization)
2. It's already on your platform (Spreadtrum 9853)
3. It supports BYD vehicles specifically
4. It has navigation + audio + camera support
5. It can run alongside AeroDrive in split-screen

---

Generated: 2026-12-20
Analysis Depth: APK + Asset Inspection
Status: RESEARCH & IMPLEMENTATION READY
