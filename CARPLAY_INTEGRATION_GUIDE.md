# CarPlay/CarLink Integration Guide
## How the 30/70 Split Camera and CarPlay Works in AeroDrive

---

## ✅ Your Question Answered

**Q: "So now when I open carplay it will be within the app, how did you put a carlink icon to press?"**

**A:** 
1. **The 30/70 split appears AUTOMATICALLY** (no icon needed to press)
   - When reverse is triggered → split appears instantly
   - User doesn't need to press anything
   
2. **The 70% right area is READY for CarPlay/CarLink**
   - Currently shows camera feed
   - Can host CarLink 2.0 navigation UI
   - Keeps sensor data visible on left 30%

3. **To add a CarPlay launch icon (Optional):**
   - Add a button to the sensor panel
   - Or add it to the camera area
   - Or add it to the main menu
   - See options below

---

## 🎯 Current Implementation (v1.0.33)

### How It Works - Automatic Trigger

```
User puts car in REVERSE
      ↓
CAN Bus sends: reverse=true
      ↓
MainActivity.dispatchCanbusSnapshot() receives signal
      ↓
100ms delay (smooth transition)
      ↓
✅ SplitCameraController AUTOMATICALLY displays
   ├─ Left 30%: AeroDrive App + Real-time Sensors
   └─ Right 70%: Camera Preview (Ready for CarPlay)
```

**NO BUTTON TO PRESS** - It's automatic when reverse is activated!

---

## 📐 Layout Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                                                                 │
│           30% AeroDrive (Left)      │      70% CarPlay (Right) │
│                                     │                          │
│  ┌────────────────────────────────┐ │  ┌──────────────────────┐│
│  │                                │ │  │                      ││
│  │   GLB 3D Model (Paused)       │ │  │   Camera Preview     ││
│  │   (GPU not loading)           │ │  │   (Ready for CarPlay)││
│  │                                │ │  │                      ││
│  ├────────────────────────────────┤ │  │  (Or CarLink Nav UI) ││
│  │  SENSOR DISPLAY                │ │  │                      ││
│  │  ┌──────────────────────────┐  │ │  │   [X] Close         ││
│  │  │ Speed: 40 km/h (Green)   │  │ │  │      Button          ││
│  │  │ Gear: R (Cyan)           │  │ │  │                      ││
│  │  └──────────────────────────┘  │ │  └──────────────────────┘│
│  │                                │ │                          │
│  │  ┌─────┬─────┬─────┬─────┐   │ │                          │
│  │  │Temp │Pres │Fuel │Oil  │   │ │                          │
│  │  ├─────┼─────┼─────┼─────┤   │ │                          │
│  │  │Cool │Volt │     │     │   │ │                          │
│  │  └─────┴─────┴─────┴─────┘   │ │                          │
│  │                                │ │                          │
│  │      [CLOSE CAMERA]            │ │                          │
│  │                                │ │                          │
│  └────────────────────────────────┘ │                          │
│                                     │                          │
└─────────────────────────────────────────────────────────────────┘
```

---

## 🔄 Data Flow

### Normal Mode (No Reverse)
```
Full Screen 3D GLB Model (AeroDrive)
100% Screen visible
Camera/Navigation hidden in background
```

### Reverse Activated (Split Mode)
```
CAN Bus Signal (reverse=true)
       ↓
MainActivity.optimizeGpuForCamera()
       ├─ Hide WebView (GPU savings)
       ├─ Initialize SplitCameraController
       └─ Create 30/70 Layout
              ├─ Left 30%: GLB (paused) + Sensors
              ├─ Right 70%: Camera (ready for CarPlay)
              └─ Both areas visible simultaneously
```

### Exiting Reverse
```
CAN Bus Signal (reverse=false)
       ↓
MainActivity.resumeNormalRendering()
       ├─ Hide split camera
       ├─ Show WebView
       ├─ Reload GLB model
       └─ Back to full-screen normal view
```

---

## 🎮 Adding a CarPlay/CarLink Button

### Why No Button Currently?
- The 30/70 split is **automatic** when reverse is triggered
- The 70% area is **reserved for CarPlay** but currently shows camera
- CarPlay/CarLink app integration is **not yet implemented**

### Option 1️⃣: Add Button to Sensor Panel (RECOMMENDED)

**Location:** `SplitCameraController.kt` → `createSensorsOverlay()` method

**Visual Result:**
```
┌──────────────────────────┐
│ GLB 3D Model             │
│                          │
│ Sensors Grid             │
│                          │
│   [🗺️ CarPlay Button]    │  ← Add here
└──────────────────────────┘
```

**Code Example:**
```kotlin
// In createSensorsOverlay() method, add at the bottom:

val carplayContainer = FrameLayout(context).apply {
    layoutParams = FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT,
        70
    ).apply {
        gravity = Gravity.BOTTOM
    }
    setBackgroundColor(Color.rgb(26, 26, 46))  // Match ambient theme
}

val carplayBtn = ImageButton(context).apply {
    layoutParams = FrameLayout.LayoutParams(100, 60).apply {
        gravity = Gravity.CENTER
    }
    setImageResource(android.R.drawable.ic_menu_directions)
    setBackgroundColor(Color.rgb(0, 122, 255))  // Apple blue
    setColorFilter(Color.WHITE)
    scaleType = ImageButton.ScaleType.CENTER_INSIDE
    setOnClickListener {
        launchCarPlay()
    }
}

carplayContainer.addView(carplayBtn)
sensorsOverlay?.addView(carplayContainer)
```

**Launch Function:**
```kotlin
private fun launchCarPlay() {
    Log.d(tag, "Launching CarPlay")
    try {
        val intent = Intent(context, CarPlayActivity::class.java)
        (context as? Activity)?.startActivity(intent)
    } catch (e: Exception) {
        Log.e(tag, "CarPlay launch failed: ${e.message}")
    }
}
```

**Advantages:**
- Fits naturally in sensor panel
- Matches ambient light styling
- Available anytime (reverse or normal mode)
- Easy to press while driving
- Doesn't interfere with camera area

---

### Option 2️⃣: Add Button to Camera Area (Right 70%, Top-Left)

**Location:** `SplitCameraController.kt` → `initialize()` method

**Visual Result:**
```
┌────────────────────────────────┐
│ [🗺️] ← Button                  │
│                                │
│   Camera Feed / CarPlay        │
│                                │
│                       [X] Close │
└────────────────────────────────┘
```

**Code Example:**
```kotlin
// In initialize() method, add after cameraContainer is created:

val carplayLaunchBtn = ImageButton(context).apply {
    layoutParams = FrameLayout.LayoutParams(70, 70).apply {
        gravity = Gravity.TOP or Gravity.START
        topMargin = 15
        leftMargin = 15
    }
    setImageResource(android.R.drawable.ic_menu_directions)
    setBackgroundColor(Color.rgb(0, 122, 255))
    setColorFilter(Color.WHITE)
    setOnClickListener {
        launchCarPlay()
    }
}
cameraContainer?.addView(carplayLaunchBtn, cameraContainer?.childCount ?: 0)
```

**Advantages:**
- Visible in reverse/camera mode
- Quick access without scrolling
- Right side has more space

---

### Option 3️⃣: Add to Main UI Menu (Before Reverse)

**Location:** `AeroDrive/app/src/main/assets/www/assets/index-BbnEg8j_.js`

**Visual Result - Main Menu:**
```
When NOT in reverse mode:
┌──────────────────────────┐
│ 🏠 Home                  │
│ 🗺️ CarPlay              │  ← Add this
│ ⚙️ Settings              │
│ 🌐 Display Mode          │
└──────────────────────────┘
```

**How it works:**
- Add navigation menu to main GLB view
- User taps 🗺️ CarPlay icon in menu
- System launches CarLink app
- Or shows 30/70 split with CarLink in 70% area

**Advantages:**
- Menu-driven interface
- Professional look
- Can group with other options

---

## 🚀 Implementation Steps

### To Add a CarPlay Button:

**Step 1: Edit SplitCameraController.kt**
```
File: /AeroDrive/app/src/main/java/com/aerodrive/headunit/SplitCameraController.kt
Method: createSensorsOverlay() or initialize()
Action: Add button code (see options above)
```

**Step 2: Import Required Classes**
```kotlin
import android.widget.ImageButton
import android.view.Gravity
```

**Step 3: Create Launch Function**
```kotlin
private fun launchCarPlay() {
    Log.d(tag, "CarPlay button pressed")
    try {
        // Update with your CarPlay/CarLink package name
        val intent = Intent(context, CarPlayActivity::class.java)
        (context as? Activity)?.startActivity(intent)
    } catch (e: Exception) {
        Log.e(tag, "Failed to launch CarPlay: ${e.message}")
        Toast.makeText(context, "CarPlay not available", Toast.LENGTH_SHORT).show()
    }
}
```

**Step 4: Rebuild**
```bash
cd AeroDrive
gradle clean
gradle assembleRelease
```

**Step 5: Install & Test**
```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

**Step 6: Test**
- Put car in reverse
- See 30/70 split
- Press 🗺️ CarPlay button
- Verify CarLink launches

---

## 🔗 Three Ways to Launch CarPlay/CarLink

### Method 1: Native Android Activity
```kotlin
fun launchCarPlay() {
    val intent = Intent(context, CarPlayActivity::class.java)
    (context as? Activity)?.startActivity(intent)
}
```
**Use when:** You have a native CarPlay activity class
**Pros:** Direct control, full features
**Cons:** Requires CarPlay app integration

---

### Method 2: Package Intent
```kotlin
fun launchCarPlay() {
    val intent = Intent(Intent.ACTION_MAIN)
    intent.component = ComponentName(
        "com.example.carlink",  // CarLink package name
        "com.example.carlink.MainActivity"
    )
    (context as? Activity)?.startActivity(intent)
}
```
**Use when:** CarPlay is a separate installed app
**Pros:** Works with any app package
**Cons:** App must be installed separately

---

### Method 3: WebView Integration
```kotlin
fun launchCarPlayWebView() {
    val carplayWebView = WebView(context).apply {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
        }
        loadUrl("https://your-carplay-web-app.com")
    }
    cameraContainer?.addView(carplayWebView)
}
```
**Use when:** CarPlay is a web-based interface
**Pros:** No separate app needed
**Cons:** Web performance limitations

---

## ✨ What You Get

### Today (v1.0.33)
- ✅ Reverse trigger → 30/70 split appears automatically
- ✅ Left 30% → AeroDrive with real-time sensors
- ✅ Right 70% → Camera preview
- ✅ Close button → Exit reverse mode
- ✅ No separate icon needed (automatic)

### After Adding CarPlay Button
- ✅ All above PLUS
- ✅ 🗺️ CarPlay button to launch on-demand
- ✅ Manual control over CarLink/CarPlay
- ✅ Works in reverse mode or normal mode
- ✅ Can integrate with CarLink 2.0

### After Full CarLink Integration
- ✅ All above PLUS
- ✅ Real CarLink navigation UI in 70% area
- ✅ Shared CAN bus data
- ✅ Sensor overlay works with navigation
- ✅ Professional automotive navigation experience

---

## 📊 Sensor Display (Real-Time)

The left 30% shows real-time vehicle data:

| Display | Value | Color | Update |
|---------|-------|-------|--------|
| **Speed** | 40 km/h | Green→Orange→Red | Live |
| **Gear** | R | Cyan (reverse) | Live |
| **Temperature** | 85°C | Orange | Live |
| **Pressure** | 2.1 Bar | Cyan | Live |
| **Fuel Level** | 65% | Yellow | Live |
| **Oil Level** | 92% | Brown | Live |
| **Coolant Temp** | 92°C | Turquoise | Live |
| **Voltage** | 12.5V | Yellow | Live |

All values update in real-time from CAN bus data.

---

## 🎨 Styling & Customization

### Colors Applied
```kotlin
Main Background:  Color.rgb(26, 26, 46)  // Dark blue-grey
Text Colors:      Matching border colors (high contrast)
Borders:          2px thickness, color-coded per sensor
Rounded Corners:  6px border radius
Button Color:     Color.rgb(0, 122, 255)  // Apple blue
```

### Responsive Layout
- **30% Width** = Optimized for narrow sensor panel
- **70% Width** = Full room for camera or CarPlay
- **Dynamic** = Adapts to any screen size
- **Scalable Text** = Fits compact space

---

## 🔧 Troubleshooting

### Button Not Appearing?
1. Check if SplitCameraController is initialized
2. Verify button code is in correct method
3. Check logcat: `adb logcat | grep SplitCamera`
4. Rebuild with `gradle clean`

### CarPlay Not Launching?
1. Verify CarPlay package name is correct
2. Check if CarPlay app is installed
3. Test with: `adb shell am start -n <package>/<activity>`
4. Add error logging in `catch` block

### Split Not Appearing on Reverse?
1. Check CAN bus signal is working
2. Verify reverse detection in MainActivity (line 973)
3. Check logcat for `optimizeGpuForCamera()` messages
4. Test with: `adb logcat | grep "reverse"`

---

## 📝 Quick Reference

| Task | Location | Method |
|------|----------|--------|
| Add button | `SplitCameraController.kt` | `createSensorsOverlay()` |
| Launch intent | `SplitCameraController.kt` | `launchCarPlay()` |
| Adjust colors | `SplitCameraController.kt` | `Color.rgb()` calls |
| Change split ratio | `SplitCameraController.kt` | Line: `0.30` → desired % |
| Customize sensors | `SplitCameraController.kt` | `createGridSensorItem()` |
| Add menu option | `index-BbnEg8j_.js` | Web UI code |

---

## 🎯 Next Steps

### Option A: Just Test (No Changes)
```bash
gradle assembleRelease
adb install -r app-release.apk
# Put car in reverse - see automatic 30/70 split
```

### Option B: Add CarPlay Button
1. Choose Option 1, 2, or 3 above
2. Add code to SplitCameraController.kt
3. Create launch function
4. Rebuild and test

### Option C: Integrate CarLink 2.0
1. Provide CarLink package details
2. Update launch intent
3. Test integration
4. Deploy

---

## ❓ FAQ

**Q: Will the 30/70 split appear automatically?**
A: Yes! When reverse is triggered, it appears instantly without any button press.

**Q: Can I see sensors and CarPlay at the same time?**
A: Yes! The design keeps sensors visible in 30% while CarPlay uses 70%.

**Q: Do I need to press a button to see the split?**
A: No, it's automatic. Only needed if you want to launch CarPlay separately.

**Q: What if CarLink is not installed?**
A: Add error handling in the launch function to show a message.

**Q: Can the split ratio be changed?**
A: Yes! Change `0.30` to any value (0.25 for 25/75, 0.35 for 35/65, etc.)

**Q: Will GPS work in CarPlay?**
A: Yes, if CarLink/CarPlay app handles it and device has GPS.

**Q: Can I disable the split on reverse?**
A: Yes, comment out `optimizeGpuForCamera()` in MainActivity, but not recommended.

---

## 🚀 Summary

1. **30/70 Split is Automatic** - Triggered by reverse signal (no button needed)
2. **Camera in 70% Area** - Ready for CarPlay/CarLink integration
3. **Sensors in 30% Area** - Real-time vehicle data display
4. **To Add Button** - Edit SplitCameraController.kt (see options above)
5. **To Launch CarPlay** - Create intent to CarPlay/CarLink package

**Production Ready:** v1.0.33 is ready to deploy!

---

## 📚 Related Documentation

- [DISABLE_ORIGINAL_CAMERA.md](/DISABLE_ORIGINAL_CAMERA.md) - How original camera is blocked
- [SPLIT_30_70_CARPLAY_INTEGRATION.md](/SPLIT_30_70_CARPLAY_INTEGRATION.md) - Complete implementation details
- [README_v1.0.33.md](/README_v1.0.33.md) - Quick start guide
- [QUICK_REFERENCE.md](/QUICK_REFERENCE.md) - Architecture reference

---

**Built with ❤️ for AeroDrive Head Unit System**
Spreadtrum 9853 SoC • BYD Vehicle Integration • Real-Time CAN Bus
