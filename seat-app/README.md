# SEAT — Native Android Headunit App

This is the complete, self-contained **Native Android APK** project for **SEAT** (including the offline 3D web bundle, Draco and Basis/ETC1S decoders, wallpapers, sample `.glb` cars, and native FYT `com.syu.ms` CANBus support).

This directory is the release source. The root `AeroDrive-3D-Native-APK-Project.zip` is a legacy archive and is not used to build releases.

## What's Inside the APK
- **100% Offline Native App**: All HTML, JS, CSS, WASM decoders, wallpapers, and sample 3D models are bundled inside `app/src/main/assets/www/` and served locally via Android `WebViewAssetLoader` (`https://aerodrive.local/`) — zero internet or WebView Kiosk required.
- **Built-in FYT `com.syu.ms` CANBus Integration**: Automatically binds to FYT's `com.syu.ms` service on **UIS8581A / UIS7862** head units (Raise VW Golf 8 2021 / MQB) with no root required. The dashboard shows fuel range without a 2D door-status popup; open doors and trunk highlight on the 3D model. Low-fuel and oil-service alerts flash on the model, and the trip and oil-service readings come from CANBus. A plausible CANBus outdoor temperature is preferred on the dashboard (with weather as fallback). Speed uses GPS, including when FYT is bound, until a reliable vehicle-specific CANBus speed signal has been identified. Location permission and a GPS fix are required.
- **Door Alerts**: The view follows the currently open doors, hood, and trunk; different open directions use a tilt view to show multiple alerts. Closing one of several panels refocuses on the remaining open panel, and closing all restores the previous view. A yellow alert appears above the Quick View bar while any panel is open.
- **Mode and shortcuts**: Tap 3D/Road to switch modes. The CarPlay and Ambient Light glass widgets start on either side of the fuel range; drag either to move it and save its position. CarPlay backgrounds the app rather than launching CarPlay. Returning normally resumes the existing activity, though Android may reclaim it.
- **Dashboard**: Glass-inspired cards use wallpaper-colored tints and static highlights rather than live blur to reduce GPU load. A full-width bottom dock groups quick views, 3D/Road mode and settings. The shortcut widgets and range hide while bottom menus are open. The fuel icon flashes yellow at 80 km or less. Tap the low-fuel range or oil warning to toggle its 3D animation; the warning remains until its condition clears. Dismissals persist until restored or the condition clears and recurs.
- **Oil service**: Headunit settings show the vehicle's CANBus oil-service distance, or "unavailable" when no valid reading is received. The alert triggers at 5,000 km remaining or overdue. There is no manual countdown or reset; reset the car's service interval using its own controls. The signal was confirmed by the user on the target vehicle, but other vehicles may differ.
- **FYT volume (experimental)**: The dock has volume-down and volume-up buttons, a reported volume level, and a speaker button to toggle mute at the left. Quick Views is beside Settings and opens centered above its button, clamped to the screen. Each tap sends one FYT command immediately; the displayed level and mute icon follow FYT updates, including steering-wheel changes. If sound access is unavailable the controls are disabled. The original FYT volume overlay may still appear. Button behavior and feedback require testing on the head unit; no root or additional permission is expected for supported firmware.
- **Ambient-light controls**: Tap the center-right lamp shortcut to scan for BLE devices and select the controller once. The app remembers the controller and reconnects in the background on later launches. Once connected, the 3D view moves toward the car and fades into the full-screen interior preview; closing the controls restores the previous view. The interior preview fades between colors in the door, dashboard, floor and sill light areas and reflects the chosen brightness; its power display represents commands, not confirmed controller state. The controls appear in a translucent, scrollable bottom panel. Select **Change controller** to choose another. Presets and a 64-step hue slider send `<06RRGGBB>`; On/Off send `<0701>`/`<0700>`, and brightness uses `<0200XX>` (ten levels), based on the original app. These newly identified commands require testing with the controller. Automatic brightness uses 100% from 07:00 to 17:00 and 30% outside these hours; moving the slider disables Auto until re-enabled. Optional wallpaper matching selects the closest available color and its light or dark variant on the same schedule. BLE errors are logged.
- **Ambient layout**: The wallpaper fills the full window behind the translucent controls in full-screen mode. In split-screen, the whole interior fits within the available window over a softened background; the controls overlay the image. Color and brightness controls share a row when space permits, actions stack beneath them in narrower windows, and Close stays visible above the panel.
- **Multitasking**: Allow SEAT to display over other apps to show a floating return button. The head unit or selected app may restrict floating/resizable behavior.
- **Factory camera and background rendering**: The app does not open or control cameras, parking sensors, or CarPlay. During reverse, the FYT signal hides the 3D canvas and stops its render loop without unloading the app or resetting the view. Rendering resumes when reverse ends and the app is visible. The same renderer pause is used when Android reports the app is covered or stopped. The model and GPU resources remain allocated, so memory is not freed; actual performance benefits require head-unit testing.
- **Headunit GPU Mode**: WebGL defaults to high-quality rendering with antialiasing and a device pixel ratio up to 1.35; the graphics setting can still be changed manually.
- **Native `.glb` / `.gltf` File Picker & GPS Speedometer**: Pick Draco/ETC1S compressed `.glb` cars straight from head-unit storage or USB.

---

## Option 1: Build the `.apk` Online in 2 Minutes (No Android Studio Needed)
1. Unzip `AeroDrive-3D-Native-APK-Project.zip` on your phone or PC.
2. Create a free repository on [github.com](https://github.com) (e.g. `aerodrive-3d-apk`).
3. Configure these GitHub Actions repository secrets: `ANDROID_RELEASE_KEYSTORE_BASE64`, `ANDROID_RELEASE_KEYSTORE_PASSWORD`, `ANDROID_RELEASE_KEY_ALIAS`, and `ANDROID_RELEASE_KEY_PASSWORD`. Use a stable production keystore; do not use the debug keystore.
4. Upload **all files and folders** from the unzipped folder to that repository (make sure `.github/workflows/build-apk.yml` and `app/src/main/assets/www/` are included).
5. Open the **Actions** tab on GitHub and run **Build SEAT Release APK**.
6. Download `app-release.apk` from the workflow artifact and install it on your head unit.

## Option 2: Build Locally with Android Studio
1. Open this unzipped folder in **Android Studio**.
2. Provide `RELEASE_KEYSTORE_PATH`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD` in the build environment.
3. Run `gradle assembleRelease`.
4. Copy `app/build/outputs/apk/release/app-release.apk` to your head unit.

Run the ambient transition, scene snapshot and renderer suspension checks with `node tests/ambient-transition.test.cjs`, `node tests/scene-lifecycle.test.cjs` and `node tests/render-suspension.test.cjs`.
