# Quick Reference - Multi-Mode Navigation v1.0.34

## Mode Quick Start

### HOME
- **Trigger**: Default / Press home button
- **Layout**: 100% fullscreen GLB
- **Buttons**: None
- **GPU**: 70-80%

### CAMERA
- **Trigger**: Reverse signal (if no CarPlay)
- **Layout**: 30% GLB+Sensors | 70% Camera
- **Buttons**: Home
- **GPU**: 40-50%

### CARPLAY
- **Trigger**: Phone connected (broadcast)
- **Layout**: 30% GLB | 70% CarPlay
- **Buttons**: Home, CarLink
- **GPU**: 50-60%

### AMBIENT
- **Trigger**: Ambient icon pressed
- **Layout**: 30% GLB | 70% Ambient App
- **Buttons**: Home
- **GPU**: 50-60%

---

## Code Quick Reference

### Switch Mode
```kotlin
uiNavigationController?.switchToMode(UINavigationController.AppMode.HOME)
uiNavigationController?.switchToMode(UINavigationController.AppMode.CAMERA)
uiNavigationController?.switchToMode(UINavigationController.AppMode.CARPLAY)
uiNavigationController?.switchToMode(UINavigationController.AppMode.AMBIENT)
```

### Trigger Events
```kotlin
// Reverse
uiNavigationController?.onReverseTriggered()
uiNavigationController?.onReverseExited()

// Ambient
uiNavigationController?.onAmbientIconPressed()

// CarPlay
uiNavigationController?.onCarPlayConnected()
uiNavigationController?.onCarPlayDisconnected()
```

### Send Broadcast (from CarPlay code)
```kotlin
// Connected
context.sendBroadcast(Intent("com.aerodrive.CARPLAY_CONNECTED"))

// Disconnected
context.sendBroadcast(Intent("com.aerodrive.CARPLAY_DISCONNECTED"))
```

---

## File Locations

| File | Location |
|------|----------|
| UINavigationController.kt | `app/src/main/java/com/aerodrive/headunit/` |
| ids.xml | `app/src/main/res/values/` |
| MainActivity.kt | `app/src/main/java/com/aerodrive/headunit/` |

---

## Debug Checklist

- [ ] UINavigationController.kt exists in headunit package
- [ ] ids.xml exists in values folder
- [ ] MainActivity.kt has mainContainer field
- [ ] MainActivity.kt has uiNavigationController field
- [ ] webView has id = R.id.glb_view
- [ ] mainContainer has id = R.id.main_container
- [ ] onCreate() initializes uiNavigationController
- [ ] dispatchCanbusSnapshot() calls onReverseTriggered/Exited
- [ ] NativeJsBridge has openAmbientLightMode()
- [ ] onDestroy() calls uiNavigationController?.destroy()
- [ ] Project builds without errors
- [ ] All 4 modes switch correctly
- [ ] Home button works in all split modes
- [ ] CarLink button appears only in CarPlay mode
- [ ] GPU usage correct for each mode
- [ ] No memory leaks during mode transitions

---

## Performance Targets

| Mode | GPU | FPS | Memory |
|------|-----|-----|--------|
| HOME | 70-80% | 50-60 | 150 MB |
| CARPLAY | 50-60% | 30-45 | 400 MB |
| CAMERA | **40-50%** | 45-50 | 600 MB |
| AMBIENT | 50-60% | 50-60 | 300 MB |

Target: CAMERA mode ≤ 50% GPU, 45+ FPS

---

## Testing Commands

```bash
# Build
gradle clean build

# Install
adb install -r app-release.apk

# Test HOME
# Just launch app, verify 100% GLB

# Test CAMERA
# Put car in reverse (or simulate CAN reverse=true)
# Verify 30/70 split with camera

# Test CARPLAY (simulate)
adb shell am broadcast -a com.aerodrive.CARPLAY_CONNECTED

adb shell am broadcast -a com.aerodrive.CARPLAY_DISCONNECTED

# Test AMBIENT
# Press ambient icon in GLB UI
# Verify 30/70 split with ambient controls

# Monitor Performance
adb shell dumpsys meminfo com.aerodrive.headunit
adb shell cmd gpu_memtrack
```

---

## Mode State Machine

```
        ┌────────────────────────────────────────────────────┐
        │                    START                           │
        │              (HOME, 100% GLB)                      │
        └────────────────────────────────────────────────────┘
                 │        │            │
              [reverse]  [phone]    [ambient]
                 │        │            │
                 ▼        ▼            ▼
            ┌────────┬────────┬─────────────┐
            │        │        │             │
          CAMERA  CARPLAY  AMBIENT         │
         (30/70)   (30/70)  (30/70)        │
            │        │        │            │
            │  [reverse] NO   │            │
            │        │        │            │
            │  (stays CARPLAY)│            │
            │        │        │            │
            └────┴──┴────┴───┘            │
                 ▼
        ┌────────────────────────────────────────────────────┐
        │                    HOME                            │
        │              (100% GLB, fullscreen)               │
        └────────────────────────────────────────────────────┘

Legend:
  → = automatic transition
  [button] = user action needed
  [signal] = CAN bus signal needed
```

---

## Troubleshooting Matrix

| Problem | Cause | Solution |
|---------|-------|----------|
| Modes not switching | Navigation controller not initialized | Check onCreate() initialization |
| Camera doesn't start | CarPlay is active (priority) | Disconnect phone first |
| Buttons not visible | Container width is 0 | Check layout params in switch() |
| Memory growing | Cleanup not called | Verify destroy() in onDestroy() |
| GPU high in camera | GLB not paused | Check WebView visibility = GONE |
| CarLink crashes | App not installed | Toast shows "not installed" |
| Reverse stuck | Mode not switching | Check dispatchCanbusSnapshot() |

---

## Integration Verification

```kotlin
// In onCreate(), add logging:
uiNavigationController = UINavigationController(this, mainContainer!!).also {
    Log.d("UINav", "Navigation controller initialized")
}

// In switchToMode():
Log.d("UINav", "Switching from $currentMode to $newMode")

// In dispatchCanbusSnapshot():
Log.d("UINav", "Reverse: $isReverse, Camera: $reverseCameraActive")
Log.d("UINav", "CarPlay: $isCarPlayConnected")
```

---

## Priority Rules (Critical!)

```
IF CarPlay connected:
  - CAMERA mode is BLOCKED (never shows)
  - Only CARPLAY mode active
  - Reverse signal is ignored for camera
  - Home button returns to HOME

IF Camera active:
  - Phone connects → SWITCHES to CARPLAY
  - Ambient icon → Stays CAMERA (manual doesn't override auto)
  - Reverse exits → Returns to HOME

IF Ambient active:
  - Reverse signal → SWITCHES to CAMERA (if no CarPlay)
  - Phone connects → SWITCHES to CARPLAY
  - Home button → Returns to HOME

IF Home mode:
  - Any trigger can switch to its mode
  - Clean slate for transitions
```

---

## Version

**v1.0.34** - Multi-Mode Navigation System
**Status**: Ready for build & test
**Changes**: +500 LOC, 2 new files, 1 modified file
**Docs**: 2 comprehensive guides + this quick reference

Ready to deploy! 🚀

