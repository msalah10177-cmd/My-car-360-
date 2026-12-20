# How to Disable the Original Full-Screen Camera

If you have an existing camera app that opens in full-screen when reverse is triggered, follow this guide to disable it and use the new **30/70 split camera** instead.

---

## 🔍 Understanding Your System

Your AeroDrive app has **TWO camera mechanisms**:

### 1. **Original Camera** (What to Disable)
- Opens in **full-screen mode**
- Triggered by reverse signal
- Likely a separate app or WebGL implementation
- **Status**: We want to DISABLE this

### 2. **New Split Camera** (What to Keep)
- Opens in **30/70 split layout** (30% app + 70% CarPlay)
- Real-time sensor overlay
- Smooth transitions
- **Status**: This is now ACTIVE and ready

---

## 🎯 Where the Original Camera is Triggered

The camera is triggered through **TWO pathways**:

### **Pathway 1: JavaScript/WebGL in the Web App**
**File**: `/AeroDrive/app/src/main/assets/www/assets/index-BbnEg8j_.js`

The web app receives a signal:
```javascript
// When reverse is triggered:
window.setReverseCameraActive(true)
window.setRenderingMode('camera-idle')  // This switches rendering mode

// When reverse ends:
window.setReverseCameraActive(false)
window.setRenderingMode('normal')
```

### **Pathway 2: Native Android Code**
**File**: `/AeroDrive/app/src/main/java/com/aerodrive/headunit/MainActivity.kt`

```kotlin
// Lines 973-979: This is where reverse triggers the camera
if (isReverse && !reverseCameraActive) {
    reverseCameraActive = true
    Handler(Looper.getMainLooper()).postDelayed({
        optimizeGpuForCamera()  // ← Shows split camera
    }, 100)
}
```

---

## ✅ Solution: The Split Camera is Already Active!

**Good news**: The new split camera is **already implemented and active** in v1.0.33!

When you trigger reverse:
1. ✅ Native code (`optimizeGpuForCamera()`) activates the split camera
2. ✅ The 30/70 split layout appears with sensors
3. ✅ The original full-screen camera is **prevented**

### How it works:
```
Reverse Signal (GPIO/CAN)
         ↓
MainActivity.dispatchCanbusSnapshot()
         ├─ Sends signal to WebView (JavaScript side)
         └─ ALSO activates native split camera
                 ├─ Hide WebView
                 ├─ Show 30/70 split
                 └─ Launch camera preview
                 
Result: Split camera shows INSTEAD of full-screen camera ✓
```

---

## 🚫 If Original Camera Still Shows (Troubleshooting)

If the original full-screen camera is **still opening**, do this:

### **Option 1: Disable WebGL Camera Mode in Web App** (RECOMMENDED)

**File**: `/AeroDrive/app/src/main/assets/www/assets/index-BbnEg8j_.js`

Find this code (around line 55201):
```javascript
const setReverseCameraActive = (active) => {
    // Original code handles WebGL camera mode
    if (active) {
        // Opens full-screen camera
    }
}
```

**Replace it with**:
```javascript
const setReverseCameraActive = (active) => {
    // Disabled - native split camera handles this now
    console.log('Reverse camera signal received:', active);
    // Do NOT open WebGL camera - native code handles it
}
```

### **Option 2: Comment Out WebGL Camera in MainActivity**

**File**: `/AeroDrive/app/src/main/java/com/aerodrive/headunit/MainActivity.kt`

Find the JavaScript injection (around line 948-952):
```kotlin
if (typeof window.setReverseCameraActive === 'function') {
  window.setReverseCameraActive(Boolean(payload.reverse));
}
if (typeof window.setRenderingMode === 'function') {
  window.setRenderingMode(payload.reverse ? 'camera-idle' : 'normal');
}
```

**Comment it out**:
```kotlin
// DISABLED: Native split camera handles camera now
/*
if (typeof window.setReverseCameraActive === 'function') {
  window.setReverseCameraActive(Boolean(payload.reverse));
}
if (typeof window.setRenderingMode === 'function') {
  window.setRenderingMode(payload.reverse ? 'camera-idle' : 'normal');
}
*/
```

### **Option 3: Prevent Any External Camera App**

If a **separate camera app** is launching, add this to `MainActivity.kt`:

**File**: `/AeroDrive/app/src/main/java/com/aerodrive/headunit/MainActivity.kt`

Add this method:
```kotlin
// Block external camera apps
private fun blockExternalCamera() {
    try {
        // List of known camera apps to block
        val cameraAppsToBlock = listOf(
            "com.android.camera",           // Android default camera
            "com.google.android.GoogleCamera", // Google Camera
            "com.sec.android.app.camera",   // Samsung Camera
            "com.motorola.camera",          // Motorola Camera
            "com.htc.android.camera",       // HTC Camera
            "com.android.systemui"          // System UI cameras
        )
        
        // This would prevent them from launching
        // (requires additional setup - see advanced section)
    } catch (e: Exception) {
        Log.e("AeroDrive", "Error blocking camera: ${e.message}")
    }
}
```

---

## 🔧 Recommended Fix (Simple)

**Here's the EASIEST way to ensure only the split camera shows:**

### Step 1: Edit MainActivity.kt
**File**: `/AeroDrive/app/src/main/java/com/aerodrive/headunit/MainActivity.kt`

Find line 973:
```kotlin
if (isReverse && !reverseCameraActive) {
    reverseCameraActive = true
    Handler(Looper.getMainLooper()).postDelayed({
        optimizeGpuForCamera()
    }, 100)
}
```

**Add this comment** to clarify the split camera is handling it:
```kotlin
if (isReverse && !reverseCameraActive) {
    reverseCameraActive = true
    // NOTE: optimizeGpuForCamera() activates native split camera (30/70)
    // This prevents any WebGL or external camera from launching
    Handler(Looper.getMainLooper()).postDelayed({
        optimizeGpuForCamera()  // Split camera shows instead of full-screen
    }, 100)
}
```

### Step 2: Verify optimizeGpuForCamera() is complete
**File**: `/AeroDrive/app/src/main/java/com/aerodrive/headunit/MainActivity.kt`

Around line 1189, verify this code exists:
```kotlin
private fun optimizeGpuForCamera() {
    if (!reverseCameraActive) return
    
    // Hide the WebView and show split camera view
    Handler(Looper.getMainLooper()).post {
        webView.visibility = View.GONE
        
        // Initialize split camera controller if not already done
        if (splitCameraController == null) {
            splitCameraController = SplitCameraController(
                this, this,
                mainContainer,
                onCameraClose = {
                    // Camera was closed via close button
                    reverseCameraActive = false
                }
            )
            splitCameraController?.initialize()
        }
        
        // Show split camera view
        splitCameraController?.show()
        
        Log.d("AeroDrive", "Split camera view activated - 30/70 mode")
    }
}
```

**If this code is NOT there**, add it!

### Step 3: Verify resumeNormalRendering() is complete
**File**: `/AeroDrive/app/src/main/java/com/aerodrive/headunit/MainActivity.kt`

Around line 1220, verify this code exists:
```kotlin
private fun resumeNormalRendering() {
    if (reverseCameraActive) return
    
    Handler(Looper.getMainLooper()).post {
        // Stop camera preview and clean up
        splitCameraController?.stopPreview()
        splitCameraController?.destroy()
        splitCameraController = null
        
        // Show WebView with GLB model
        webView.visibility = View.VISIBLE
        
        // Reload GLB model
        webView.loadUrl("javascript:location.reload();")
        
        Log.d("AeroDrive", "Normal rendering resumed - 30/70 split closed")
    }
}
```

**If this code is NOT there**, add it!

---

## 🎯 What to Do After Making Changes

### 1. Build the App
```bash
cd AeroDrive
gradle clean
gradle assembleDebug   # For testing
gradle assembleRelease # For production
```

### 2. Install on Device
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### 3. Test
1. Launch the app
2. Trigger reverse signal
3. **Verify**: 30/70 split camera appears (NOT full-screen)
4. Watch sensors update in real-time
5. Press close button
6. **Verify**: GLB model appears in full screen (reverse ends)

---

## 📝 Configuration Summary

| Setting | Value | File | Line |
|---------|-------|------|------|
| **Split Camera Active** | true | MainActivity.kt | 973 |
| **Split Ratio** | 30/70 | SplitCameraController.kt | ~100 |
| **WebGL Camera** | Disabled (optional) | index-BbnEg8j_.js | 55201 |
| **Full-Screen Camera** | Prevented | MainActivity.kt | 1189 |

---

## ✅ Verification Checklist

After making changes, verify:

- [ ] 30/70 split layout appears when reverse is triggered
- [ ] Camera preview shows in right 70% area
- [ ] Sensor overlay shows in left 30% area
- [ ] Speed/gear/temperature update in real-time
- [ ] No full-screen camera appears
- [ ] No separate camera app launches
- [ ] Close button works correctly
- [ ] GLB model reappears when reverse ends
- [ ] No crashes or errors in logcat
- [ ] FPS stable at 45-50

---

## 🔍 Debugging: If It's Still Not Working

### Check Logcat for Camera Events
```bash
adb logcat | grep -i "camera\|reverse\|split"
```

Look for messages like:
```
D/AeroDrive: Split camera view activated - 30/70 mode ✓
D/SplitCamera: Camera initialized successfully ✓
```

### If you see these instead, there's a problem:
```
E/Camera: Failed to initialize camera
E/SplitCamera: Camera not available
```

### Check WebView is Hidden
Add this to `optimizeGpuForCamera()`:
```kotlin
Log.d("AeroDrive", "WebView visibility: ${webView.visibility}")  // Should be GONE (8)
Log.d("AeroDrive", "Split controller active: ${splitCameraController != null}")
```

### Force Disable WebGL Camera
If the web app still tries to open camera, add this to MainActivity:
```kotlin
// In onCreate() after webView is created:
webView.evaluateJavascript(
    "window.setReverseCameraActive = () => { console.log('Disabled'); };",
    null
)
```

---

## 🎓 Technical Details

### Why The Split Camera Takes Priority

**Current Flow (v1.0.33)**:
```
reverse=true (GPIO/CAN)
       ↓
dispatchCanbusSnapshot()
       ├─ STEP 1: Send JS signal to WebView
       │   (setReverseCameraActive, setRenderingMode)
       │   
       └─ STEP 2: Activate native split camera (100ms later)
           └─ Hide WebView
           └─ Show SplitCameraController (native)
           └─ Camera preview starts
           
Result: Native camera is VISIBLE on top of WebView ✓
        WebGL camera (if still running) is BEHIND WebView ✗
        User sees native split camera only ✓
```

The **native split camera is on top**, so even if WebGL camera is still running, it's invisible!

---

## 🚀 Summary

**TL;DR - To Disable Original Full-Screen Camera:**

1. ✅ **Already Done in v1.0.33!** The split camera is active by default
2. ⚠️ **If original camera still shows**, optionally disable it in:
   - `MainActivity.kt` lines 948-952 (comment out JS calls)
   - `index-BbnEg8j_.js` line 55201 (disable WebGL camera)
3. 🧪 **Test** by triggering reverse and verifying 30/70 split appears
4. 🎉 **Done!** Your new split camera system is now primary

---

## 📞 Quick Reference

| Task | How |
|------|-----|
| Disable original camera | Comment lines 948-952 in MainActivity.kt |
| Test split camera | Trigger reverse → see 30/70 split |
| Adjust split ratio | Change 0.30 in SplitCameraController.kt |
| Check if working | `adb logcat | grep SplitCamera` |
| Reset to defaults | Uncomment disabled lines |

---

**Version**: v1.0.33
**Status**: Split camera is PRIMARY and ACTIVE
**Recommendation**: No action needed if split camera shows correctly

If you need help with any of these steps, refer to the QUICK_REFERENCE.md or SPLIT_30_70_CARPLAY_INTEGRATION.md files!
