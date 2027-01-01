# SEAT v1.0.154 (test build)

- The camera wake-up (trying video channels 1–12) now runs after every wake, and at app launch, if there is no picture. The five-minute sleep requirement is removed. Each run makes one pass, about a minute, and stops early when a picture appears.

**Not tested on the head unit.** Channel requests may interrupt other video sources, and the repeated camera reopening during a pass may cause short stutters.

# SEAT v1.0.153 (test build)

- Automatic camera detection remains enabled at all speeds. Camera sampling runs less often, and the preview prefers up to 720p when supported to reduce processing load.
- A blank camera is no longer reopened every 30 seconds during normal use, a likely cause of the short freezes. It is still reopened for 2 minutes after wake, when frames stall, and when the head unit reports reverse. The first detected picture may take slightly longer to open.
- Includes the CarLink waiting screen and experimental wake recovery from v1.0.152.

**Not tested on the head unit.** These changes may reduce stutters, but the cause of the reported freeze has not been confirmed. Camera detection and channel recovery are experimental; test while parked and do not rely on them for safety.

# SEAT v1.0.152 (test build)

- CarLink's waiting screen is covered with the selected SEAT wallpaper, SEAT logo and "Connect your phone". Use **Open CarLink settings** to reveal CarLink and access its pairing and settings controls. When the head unit reports CarPlay or Android Auto, the phone display is shown automatically.
- Video channel recovery is attempted only after the screen or ACC has been off for at least five minutes and the camera picture is blank. It pauses while the head unit reports reverse.

**Experimental; not tested on the head unit.** CarLink status may be unavailable or inaccurate, in which case the original CarLink screen remains visible or the button can reveal it. Camera channel requests may interrupt other video sources or select the wrong image; do not rely on automatic camera detection for safety. Test while parked.

# SEAT v1.0.151 (test build)

- After wake, if the camera picture is blank, SEAT now asks the head unit for the camera's video channel, the same command the factory Right Camera app uses. It tries channels 1–12, about 5 seconds each, and remembers the one that shows a picture. Nothing is sent while the picture works.

To test: keep the reverse manual switch off, sleep long, wake, and wait 1–2 minutes in SEAT. Then photograph Settings → Headunit → Reverse camera log.

**Not tested on the head unit.** The screen or video source may behave oddly while channels are being tried.

# SEAT v1.0.150 (test build)

This build does **not** fix the camera after sleep yet. It records what happens, for the next fix.

- New button: Settings → Headunit → **Reverse camera log**.

After a long sleep, when the camera fails:
1. Open the log, press **Clear**.
2. In factory settings, turn "reverse manual switch" on, wait 5 seconds, turn it off.
3. Return to SEAT, open the log and photograph all of it.

# SEAT v1.0.149 (test build)

- A camera that is open but shows a blank picture after sleep is now closed and reopened: every 6 seconds for the first 2 minutes after wake, then every 30 seconds.
- If the head unit also reports reverse and there is still no picture, the camera is reopened after 1.5 seconds.

**Not tested on the head unit.**

# SEAT v1.0.148 (test build)

- In split view the 3D car is centred between the speed widget and the fuel range, so the dock no longer covers it (3D and road modes). It zooms out if needed.
- In reverse the car and parking sensor blocks are centred on the left side.
- After a long sleep the camera is reopened on wake, and again if it stops delivering frames, without toggling the switch.

**Not tested on the head unit.** Framing was checked in a browser; the camera fix was only compiled.

# SEAT v1.0.147 (test build)

- On the ambient light screen, SEAT's wallpaper (or colour) now shows only through the windshield and side windows. The car interior looks as it did before.

**Not tested on the head unit.**

# SEAT v1.0.146 (test build)

- Bigger icons in the split button bar, with a larger app drawer button in the middle under the fuel range.
- The app drawer is a 3×3 grid with large icons that fills the right pane; swipe to change pages.
- The ambient light screen uses the same wallpaper (or colour) as SEAT, day and night.
- Smaller date, weather and clock text in split view so they do not overlap.

**Not tested on the head unit.** The drawer and ambient screen changes are native and were only compiled, not run.

# SEAT v1.0.145 (test build)

- Camera auto reverse is enabled automatically when camera permission is granted; the test toggle is removed.
- Lowers the 3D car in split view, places the fuel range just above the dock, and aligns the dock controls in two rows with day and night button styling.
- In reverse the car is captured as a still image while the parking sensor indicators continue to update, reducing 3D rendering work.
- Keeps the current 3D viewing angle when switching between split and full screen, zooming out only when needed to fit the car.

**Test while parked.** Keep Local Reverse off for camera auto reverse. The camera-picture detector can mistake dark or noisy images for a signal change, and cannot work when SEAT is not visible or the camera is unavailable. Do not rely on it for safety. If camera permission is denied, the app uses the FYT reverse signal instead. This version has not yet been tested on the head unit.

# SEAT v1.0.143 (test build)

- Apps opened from the SEAT app drawer now run in the right 63% pane, like CarPlay, with SEAT kept at 37%. The camera uses the same pane, and camera auto reverse keeps working because SEAT stays on screen.
- New generated seats-and-floor artwork fills the bottom of the ambient light wallpaper in the split pane, day and night.

**Not tested on the head unit.** Some factory or third-party apps may refuse the split pane or still open full screen. Apps started outside the SEAT drawer are not affected.

# SEAT v1.0.142 (test build)

- Camera auto reverse from the previous test build is included. In reverse, raw sensor text is removed from the camera, the dashboard shows only its top widgets, and the parking view has been reframed.
- CarPlay, camera, ambient controls and app drawer use a 37/63 split. CarPlay and ambient shortcuts move to the split dock; volume appears between its buttons. The manual camera widget is removed.
- Sport mode is available in full screen only; the daytime needle is dark. The app drawer follows the selected wallpaper or color.
- Road animation pauses while parking; sensor updates still redraw the parking guide. Existing ambient wallpaper extensions are reused rather than newly generated.

**Not tested on the head unit.** Check layout, performance, parking sensors and camera framing while safely parked. Camera auto reverse can misread dark or noisy pictures; do not rely on it for safety. Keep Local Reverse off for camera auto reverse.

# SEAT v1.0.138 (test build)

- Reverse opens camera 2 in the right 60%, rotated upright and filled. The previous layout returns afterwards.
- Rear parking sensor readout and a wall behind the 3D car.
- Ambient split view: controls cover the bottom black bar, and generated sky fills the top (day and night).
- Full screen is now a SEAT logo with arrow, with CarPlay beside it.
- Split 40%: bigger button bar, volume on its own row, and no overlapping widgets.

**Not tested on the head unit.** Keep the factory camera app off. Please check camera orientation/mirroring, and send a photo of the sensor numbers when near and far (the scale is assumed).

# SEAT v1.0.137 (test build)

- Fixes the crash when pressing CarPlay: removed the forced fullscreen launch option added in v1.0.135.
- The CarLink display itself is now set to fullscreen. If that launch fails, SEAT retries as a window instead of crashing.
- Restart the head unit after installing.

**Not tested on the head unit.** The crash did not reproduce on an emulator. The CarLink title bar may still appear.

# SEAT v1.0.136 (test build)

- Crash fix attempt: removed the hidden CarLink background feed and the automatic CarLink start after launch/wake. CarLink starts when you press CarPlay.
- New Camera button opens a camera preview in the right 60%. It closes when reverse engages; the factory reverse screen is unchanged.
- The app drawer button is now in the bottom bar, centred under the remaining range.
- If SEAT crashes, the next launch shows the error. Please photograph it.

**Not tested on the head unit.** The crash cause is not confirmed. The camera may show black or be unavailable if the head unit does not expose it to Android.

# SEAT v1.0.135 (test build)

- CarLink and apps opened from the drawer now request fullscreen window mode, to remove the title bar with close/minimize buttons.
- Restart the head unit after installing, so an already open CarLink window is closed.

**Not tested on the head unit.** Installs over v1.0.134.

# SEAT v1.0.134 (test build)

- CarPlay opens CarLink 2.0 in the right 60%; SEAT remains on the left. Ambient controls use the same pane.
- The Apps button opens the app drawer from either layout. Other apps open on the main display; Full screen returns to SEAT.
- Removed the old launcher split bar and its dedicated ambient artwork. Enlarged the rear brake circles.
- Experimental: CarLink is started invisibly after SEAT starts or wakes while visible. Android may stop background apps and some CarLink versions may not cooperate.

**Not tested on the head unit.** Back up settings and models before installing. The wake freeze and factory reverse camera behavior are unchanged. If this build hangs, use the factory launcher to uninstall it and reinstall v1.0.133.

# SEAT v1.0.133 (test build)

**Uninstall the old SEAT once before installing this one** (the signature changed). This erases settings and uploaded models.

- New **Apps** button (full screen): pick any installed app and it runs in a widget on the right side of the dashboard.
- Drag the widget's left edge to resize it (25%–60%; applies when you lift your finger). The header has Back, Choose app and Close.
- The APK is now signed with the public Android (AOSP) platform test key, which gives it system-level permissions on this head unit. Anyone can sign with that key, so install SEAT only from this repository's releases.

**The widget is untested on a head unit.** Some apps (for example CarPlay) may not display or accept touch. The wake freeze is still not fixed.

# SEAT v1.0.132 (test build)

- Restored the screen-wake recovery code from v1.0.130 (bar flash, window redraw, reload if no frame). It has not yet fixed the freeze on the head unit.
- Keeps the v1.0.131 ambient alarm and rear-light changes.

Installing may require uninstalling the previous app, which erases settings and uploaded models.

# SEAT v1.0.131 (test build)

- Ambient alarm: keeps breathing orange on every screen until the alarm clears, then restores your last color.
- Ibiza brake lights: five red circles above and five below the bar inside each rear triangle.
- Removed the added screen-wake recovery code (bar flash, window redraw, reload). **The freeze after wake is not fixed.** Ambient lights are still restored after wake.

Untested on a head unit. Installing may require uninstalling the previous app, which erases settings and uploaded models.

# SEAT v1.0.130 (test build)

- Ambient controls: an active warning breathes twice, restores the previous state, and re-arms when returning to the main screen. The physical response depends on the controller and needs head-unit testing.
- The floating split-screen ambient shortcut stays accessible when the fuel gauge is hidden and opens connection controls if needed.
- Ibiza rear lights: fewer, separate red circles inside each triangle instead of a solid red shape.
- Car model door and warning animations flash orange again in day mode, not the wallpaper color. The sport gauge is unchanged.
- Screen wake: about 1.5 seconds after waking, the app briefly hides and redraws its window to try to recover a stale display.
- Removed an extra full-screen GPU layer around the 3D view.

**The wake fix is untested on a head unit.** Installing may require uninstalling the previous app, which erases settings and uploaded models.

# SEAT v1.0.127 (test build)

Built from v1.0.123.

- Split-screen grouped button bar from v1.0.125; full screen is unchanged.
- Screen wake: repeats the window re-layout that opening the toolbar causes, then reloads the screen once if no frame is drawn.
- Ambient lights: resends power, color and brightness after reconnect and wake; a stuck alarm restore now gives up after three tries.
- Ibiza brake lights: red circles fill each rear triangle.
- Sport gauge: eight range levels (640 km = full, not a fuel reading). Day mode shows alarms in the wallpaper color.
- Day-mode 3D alerts follow the wallpaper color.

**The wake and ambient fixes are untested on a head unit.** The v1.0.126 sensor diagnostic is not included. Installing may require uninstalling the previous app, which erases settings and uploaded models.

# SEAT v1.0.123

- The split-screen SEAT widget now requests the Android main display and uses the task flags found in both supplied factory launchers. The full-screen CarPlay shortcut is unchanged.
- If SEAT remains focused in split-screen after the request, a message suggests using the factory app drawer.

Test on the head unit while parked: Android and AB Launcher control whether the running task can move to the main display. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

# SEAT v1.0.122

- In split-screen, tapping the SEAT widget launches SEAT through its Android launcher intent instead of requesting AB Launcher's single-app preset.
- Leaves the full-screen CarPlay shortcut behavior unchanged.

Verify app-window behavior on the head unit; Android and the launcher control how an already-running SEAT task is brought forward. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

# SEAT v1.0.121

- Adds day and night scenery through the ambient preview's windows and a rear-seat mirror reflection, preserving the existing lighting controls.
- Adds a split-screen floating lamp for quick ambient color presets; tap outside to close. The full Ambient Light controls remain available.
- Corrects the low-fuel highlight to the right rear fuel cover on the Ibiza v9 model, with a raised position and a closer-fitting rounded shape.
- Flashes the printed sport-gauge pump symbol orange below 80 km and red below 20 km during an active warning. Restores the range icon and fuel segments to their normal appearance.

Check the marker position and gauge on the head unit while parked; placement depends on the uploaded model. Vehicle range may be outdated and should be compared with the factory display. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.120

- Moves the low-fuel 3D indicator to an approximate fuel-cover position on the car's right rear side.
- Replaces the separate sport-gauge fuel warning with a red range icon and lowest segment; both flash below 10 km. Tap the range icon to clear or restore the warning.

Check the marker position and gauge on the head unit while parked; placement depends on the uploaded model. Vehicle range may be outdated and should be compared with the factory display. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.119

- Removes the added Ibiza spoiler attachment. The original uploaded model remains unchanged.

This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.118

- Adds a raised black spoiler to the recognized Ibiza model when it does not already have one.
- Synchronizes the ambient interior artwork with full/split window changes.
- Colors the daytime sport-gauge needle and rim glow to match the selected accent.
- Retries the pre-warning light snapshot if lighting settings change while the controller status is being requested.

Check the spoiler, gauge and window transitions on the head unit. Verify ambient warning restoration with the controller; Bluetooth timing and firmware behavior may vary. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.117

- Aligns the split dashboard strip with the vent and its visible continuation behind the steering wheel. Only a narrow gap is visible between the wheel and instrument cluster at that height.

Check the strip alignment on the head unit. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.116

- Extends the ambient dashboard strip into the visible gap behind the steering wheel in full and split views.
- Removes the extra short full-screen dashboard highlight and the duplicate upper split-door highlight.

Check the strip alignment and appearance in both modes on the head unit. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.115

- Uses a closer AI-generated driver-side split interior with the driver seat, door, mirror, windshield and console. The passenger-side dashboard vent is outside the picture.
- Keeps the visible driver-door window switches red and aligns the split lighting with the new artwork.
- Extends the left dashboard strip to the steering wheel without the extra short line and aligns full-screen door strips with their trim.

Check lighting, framing and controls in both modes on the head unit. The split artwork approximates the original interior. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.114

- Extends the left dashboard light toward the cockpit, adds the missing lit trim and gives the gear knob two red accents in both layouts.
- Softens the floor illumination and moves the low-fuel tank animation higher into the lower car body.
- Keeps the Ibiza's rear triangle dim red normally; braking brightens it and lights the four inner circles. Warnings flash the triangle amber without the circles.
- Changes the oil-service warning to below 2,000 km remaining or overdue. Exactly 2,000 km does not trigger it.

Check the artwork, lighting and model effects on the head unit. Verify the oil-service reading against the vehicle. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.113

- Aligns the full-screen door lights with the existing trim and removes fixed red highlights at the door grips and beside the steering wheel.
- Restores the console light and red gear stitching, and uses the full-screen display and gear artwork in split view.
- Preserves dashboard colors and spreads the full-screen footwell glow across both floors while keeping it off the steering wheel and foreground.

Check the artwork and light appearance on the head unit, especially in both layouts and day/night modes. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.112

- Restores the wide full-screen ambient interior and aligns the left dashboard strip under the vent.
- Removes the added front projector lenses and dims the stationary triangle LEDs while keeping them visible.
- Displays the speed-derived P/D indicator in contrasting light or dark text for the gauge's day/night face.

Check the artwork and light appearance on the head unit. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.111

- Full-screen ambient preview now uses the same artwork, door strips and lighting animation as split screen.
- Footwell lighting is a soft wash from under the dashboard instead of round spots, stays off the steering wheel, gear and seats, and the door-grip halos are removed.
- Removes the red dashboard stitching from the ambient artwork.
- Braking lights the Ibiza rear triangle red plus four round lenses inside it; the alarm lights only the triangle, in amber-orange. The outer lamp sections stay off.
- Front triangle LEDs are brighter while moving, with a white lens inside each Ibiza triangle.
- Sport gauge shows each open door, and a P (red) / D (green) indicator derived from speed, not a gearbox signal.

Check the effects on the head unit. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.110

- Keeps the front triangle LEDs white while stationary, brightens them while moving, reduces their halo, and adds a softer fill inside the Ibiza's front triangles.
- Uses the Ibiza model's rear triangle material for red braking and orange warning flashes instead of illuminating other rear-light materials.

Check the effects on the head unit; other GLBs may use different geometry and materials. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.109

- Replaces the needle-tip dot with a soft needle-colored glow along the inner gauge rim that follows the speed needle.
- Makes the ambient door, dashboard and floor colors more visible in both layouts, especially at lower brightness, without changing physical-light commands.
- Neutralizes fixed red and purple strip-area tints in the ambient artwork, while keeping the instrument and climate-control lights.

Check the gauge and speed markings on the head unit. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.108

- Brightens the floor and console lighting in both ambient preview layouts.
- Removes the colored glow under the door handles in the full-screen preview while retaining the door strips and footwell lighting.
- Restores each zone's last saved color after an ambient alarm regardless of the Auto brightness setting, while retaining reported brightness, power and mode. Restoration still depends on controller communication and needs head-unit testing.

- Uses the dark bronze wallpaper for orange and yellow ambient matching at night, and the golden wallpaper in the day.
- Preserves ambient adjustments in progress when switching between split and full screen. Both layouts use the same saved settings and controller status.
- Makes the small wallpaper-colored dot at the outer end of the sport-gauge needle more visible; it follows the needle toward the speed markings.

Check the gauge, ambient settings and wallpaper in both layouts on the head unit. Controller-reported settings can differ from commands and require hardware verification. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.106

- Uses the golden wallpaper for orange and yellow ambient-light matching at night as well as during the day, without changing the scheduled day/night mode.

Check wallpaper matching and day/night contrast on the head unit. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.105

- Completes the illuminated ring around the sport-gauge logo and adds a small animated accent-colored dot at the needle tip.
- Flashes detected front and rear lights orange on the uploaded 3D car during door, low-fuel or oil-service warnings, restoring normal lights when the warning clears. Detection depends on the GLB: individual triangles may not be identified, and textured rear lights may not appear orange.
- Includes the split-screen ambient lighting alignment from v1.0.104.

Check the gauge and 3D lights on the head unit. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.104

- Aligns split-screen ambient lighting with the doors and dashboard, and replaces the floor lines with colored floor and console reflections. Each zone follows its own color and brightness.
- Reduces the fixed red lighting in the split artwork so other colors show more naturally. Full-screen artwork remains unchanged.

Check the split preview and both lighting zones on the head unit. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.103

- Removes experimental music-artwork color matching and its notification listener.
- Makes the sport gauge's range segments black on the light gauge face for contrast.
- Adds an AI-extended portrait interior in split ambient view, with a day/night windshield and animated lighting overlays. The image is fitted without cropping; mirrored edges fill any remaining space.

Check the gauge and ambient preview on the head unit. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.102

- Removes Cyber Coupe and Formula Racer. Uploaded GLBs are retained on launch and saving now waits for storage to commit. The previous version could delete an upload matching a former sample; upload it again if missing.
- Adds experimental music-artwork color matching in ambient controls. Enable the play-icon toggle and grant notification access. It works only if a playing Android media session exposes artwork; CarLink support is not confirmed. No artwork leaves the device.

Test model persistence and music color matching on the head unit while parked. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.101

- Removes bundled sample GLBs and clears saved models only when their name and contents match known samples. Other uploaded models are kept. The slowest rotation is the default for new installs; existing preferences remain.
- Avoids unnecessary 3D canvas updates and removes the FPS HUD and simulated GPS diagnostic. Graphics quality is unchanged. An empty model store opens without an error; genuine storage errors remain visible.

Check all modes, uploaded models, rotation and smoothness on the head unit. Actual CPU/GPU load and FPS are not measured or guaranteed. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.100

- Removes the bundled Ibiza GLB and its automatic loading. Previously saved vehicles remain available; tap the logo to select a local vehicle or sample when none is saved.
- Makes the sport-gauge needle black in day mode, shows a fuel icon with remaining kilometres, and separates the moving needle from the static face to reduce repaint work.
- Moves the rear view slightly upward in split and full screen. When clock seconds are hidden, the dashboard no longer updates its clock every second.

Check the gauge, rear-view clearance and smoothness on the head unit. Actual GPU/CPU load and FPS improvements are not measured or guaranteed. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.99

- Removes the text around the remaining-range number in the sport gauge to reduce overlap with the fuel markings.
- Refreshes saved wallpaper settings when the app regains focus or changes window mode, and resends ambient-wallpaper settings on wake.
- Saves up to seven days of hourly weather forecasts when online for offline use within 25 km. Forecasts are not live readings and can expire; when unavailable, the unverified vehicle temperature is used, or `--` if neither is available. The GPS climate guess is no longer used.

Check the gauge and wallpaper when switching between split and full screen on the head unit. Forecasts require an initial internet connection and can be inaccurate. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.98

- Reduces speed-update work by updating the 3D scene without rerendering it through React and isolating the speed readouts from the rest of the dashboard. The sport gauge's static face is reused while the needle moves.
- Stops automatically hiding the scene after slow frames, which could prevent it from recovering on slower head units. Wake and focus recovery rechecks visibility and restarts the renderer; reverse and background suspension remain in place.

The reported FPS drops and sleep freeze have not been reproduced or measured on the head unit. Check both after short and long sleep and compare speed with the vehicle display with a passenger. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.97

- Repairs the cropped 80 marking and removes the old static needle shadow. The sport gauge now has a black face at night and a white face in day mode, with contrasting numbers and wallpaper-colored accents.

Check the gauge, readings, warnings and day/night contrast on the head unit. Verify the speed against the vehicle display with a passenger. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.96

- Removes the black sport-gauge background and colors the formerly red artwork, needle and range segments to match the selected wallpaper or linked ambient color.
- Removes CANBus diagnostic capture and its settings controls. Normal CANBus vehicle readings remain available.

Verify gauge contrast, colors, readings and warnings on the head unit. The long-sleep wake hang's cause remains unconfirmed. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.95

- Uses the supplied red sport-gauge artwork with an animated speed needle. The printed scale remains in km/h when the digital readout is switched to mph.
- Animates the gauge's fuel-shaped segments from estimated range relative to 640 km, not a fuel-level sensor. The gauge shows the remaining range and leaves the segments unlit when range is unavailable.

Verify the gauge, readings, warnings and long-sleep wake recovery on the head unit. The wake-up hang's cause is not confirmed.

## Previous: v1.0.94

- Treats a narrow portrait-shaped app window as split-screen even if the head unit reports window-sized display metrics. The portrait ambient artwork fills the target window without stretching; check door lighting alignment on the head unit.
- Resumes the visible WebView and reschedules its renderer on screen wake or app resume without reloading. The cause of the reported long-sleep hang is not confirmed; verify this recovery on the head unit.

## Previous: v1.0.93

- Bundles the supplied Ibiza GLB unchanged, without merging meshes. It loads automatically when no model is saved and can be selected in model settings; an existing saved car remains selected.
- The app uses its existing model rendering, wheel and alarm processing. No additional model-specific FPS improvement is claimed; verify appearance, wheels and alarm highlighting on the head unit.
- Uses a portrait adaptation of the supplied photo in split-screen ambient view, filling the window without stretching. Other window proportions may crop the image. Full-screen artwork is unchanged. Check lighting alignment and framing on the head unit.

An uninstall or clearing app data removes saved choices, but the bundled Ibiza remains available after reinstalling. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.92

- Combines simultaneous scene updates into scheduled frames instead of drawing extra frames immediately. Streamlines repeated wheel and door-alert work without changing graphics settings or merging model parts.
- Live speed, warnings, animations and model quality are retained. The effect on FPS depends on the head unit and model and has not been measured on the device.

Check model rendering, wheel movement, alerts, split-screen and FPS on the head unit. Verify speed against the vehicle display with a passenger. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.91

- Makes the split-screen ambient interior fill the window without the upper and lower borders. It crops the image without stretching; narrow windows may crop the sides. Full-screen artwork is unchanged.
- Uses the Car info framing for the car in full-screen Car sport and moves the speed gauge left; hides the Car info panel and separate range widget; and returns to Trip when the dock's Info button is pressed. The range remains inside the gauge without the 640 km label.

Check the image framing, lighting alignment, zone buttons and sport layout on the head unit. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.90

- Uses the supplied interior photo only in split-screen, fitted to show both doors, with approximate two-zone lighting overlays. Full-screen ambient artwork remains unchanged, and its hue bar is larger.
- Replaces simulated RPM and the separate speed widget in full-screen Car sport with a single day/night speed gauge. Door, fuel and oil warning icons appear in the gauge. The range bar is an estimate based on 640 km, not a fuel-level sensor.
- Preserves MQB CANBus speed and GPS fallback. Vehicle updates now request a frame instead of drawing an extra synchronous frame; the effect on FPS requires head-unit measurement.
- Includes a static day-gauge PNG as a design reference; the app uses a dynamic gauge, not that image.

Verify speed against the vehicle display, gauge readability, all warnings, ambient zones and FPS on the head unit with a passenger. CAN readings may become stale without a detectable disconnect; the app is not a replacement for the vehicle instruments. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.89

- Adds a breathing toggle to ambient controls. Selecting a color switches to static mode; breathing requires a valid controller status and uses the controller's single-color breathing mode.
- Restores and verifies the saved controller state after an orange warning, retrying if confirmation fails. If the controller disconnects during a warning, the same alarm does not immediately restart after reconnect; it can trigger again after clearing. Actual controller behavior and recovery require testing.
- Enlarges ambient buttons and swatches in full screen when space allows; split-screen sizes are retained. Full-screen Car sport places the car between an analogue speed gauge and a clearly labeled simulated RPM animation. The RPM is fictional, driven by speed, and is not vehicle data or an engine estimate. The Headunit settings' Car sport gauges toggle restores the previous Classic scene.
- CANBus speed uses the unchanged v1.0.88 mapping without a guessed 3 km/h correction. Compare at steady and changing speeds; a cluster calibration difference cannot be corrected reliably without measurement.

Test the sport layout, Classic toggle, ambient colors, breathing, power interruption and warning restoration while parked, then compare speed with a passenger. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.88

- Dispatches the first CANBus update immediately, coalesces bursts at up to one snapshot per 120 ms, and listens only to signals the app uses. Speed-only updates no longer refresh the entire dashboard state; the speedometer and 3D scene still receive them.
- Keeps the MQB speed value unchanged, with GPS fallback. The update delay may improve, but a steady difference from the instrument cluster may reflect different calibration; no arbitrary offset has been applied. CANBus speed can still freeze if the source silently stops updating.
- Restores the selected color slider and brightness when changing window sizes or zones, and delays controller status requests briefly after light commands to reduce stale settings replacing recent changes. Both modes use the same saved settings; controller feedback and physical lights remain device-dependent.

Compare speed at steady and changing speeds with a passenger, and test FPS and ambient synchronization on the head unit. Controller modes not represented by the app cannot be mirrored. The debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.87

- Restores v1.0.85 CANBus behavior, including Raise VW MQB ALL → Low speed with GPS fallback; the experimental PQ Low readings and tabs from v1.0.86 are removed.
- Raises the ambient controls above the bottom edge and scales their contents to fit in both window modes without scrolling. On very small windows, controls become smaller.
- Reloads saved lighting when the window changes size and discards older pending controller responses, keeping the split and full-screen previews consistent. Physical controller feedback still depends on what the controller reports.
- No confirmed outside-temperature signal was found for this MQB profile. Weather continues to use forecast or offline estimates; it is not the car's exact temperature.

Check the panel clearance, touch sizes and lighting on the head unit. Verify CANBus speed against the instrument cluster; an unchanged CAN reading is not automatically recognized as stale. The debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.85

- Uses Raise VW MQB ALL → Low (CANBus profile 160) speed signal 1031 for the speedometer when available, with GPS fallback.
- Other profiles remain GPS-based. This profile's speed mapping was identified in the FYT CANBus decoder atlas; no RPM signal was identified for this profile.

Compare CANBus speed against the instrument cluster at several speeds before relying on it. Keep the GPS fallback enabled if the reading does not match.

## Previous: v1.0.84

- Uses the supplied split-screen ambient wallpaper with aligned lighting effects; full-screen artwork remains unchanged.
- Makes ambient options a compact bottom bar in both modes, removes the zone tabs and Change controller button, and selects zones using the numbered circles.
- Controller-reported light changes appear when supported and received; test color, brightness, power and zone alignment on the head unit.

The debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.83

- When oil service data is missing, requests it in the background using the same maintenance refresh as the bundled vehicle-settings app for selected Golf/MQB profiles. Retries once per minute until a valid value arrives.
- Other or unknown profiles do not send the request. The controller must still provide a valid signal; the last saved value remains labeled as potentially outdated.
- Includes the ambient panel and fuel-warning changes from v1.0.82.

Test the reading and profile against the factory maintenance screen while parked. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.82

- Tap the low-fuel remaining range to clear the app's fuel warning; tap again to restore it. The distance stays visible and the factory warning is unaffected.
- Includes the square bottom-left ambient panel adjustments from v1.0.81.

Check the layout and lights on the head unit while parked. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.81

- Expands the square ambient options panel from the bottom left toward the window center in full-screen and split-screen, limited by available height.
- Spreads the option toggles across the panel and gives the color swatches more room. On small windows the panel can scroll.

Check the layout and lights on the head unit while parked. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.80

- Uses a square bottom-left ambient control panel with two compact columns in both screen modes, scaled to the window.
- Fills the split window with the existing interior artwork without blurred bands. The centered crop preserves image proportions but can crop the doors in narrow windows.
- Adds Doors and Floor selectors in the panel so both zones remain accessible even when a circle is covered or cropped.

Test the layout and lighting while parked. The debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.79

- Uses the former Large size for full-screen widgets and dock, removing the size selector, and enlarges the remaining fuel range.
- Keeps ambient controls in a rectangular bottom-left panel, groups white with other color swatches, and adds matching floor-zone selectors on both sides.
- Fits the split-screen interior over a softened backdrop and keeps the orange breathing mode active until the alarm clears, subject to the existing safety and connection safeguards.

Test layout and physical lights while parked. Controller behavior, zone mapping and continuous breathing require hardware verification; warnings pause in reverse or background and can be skipped if status is unavailable. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.78

- Adds Small, Medium and Large full-screen widget and dock sizes under Headunit settings; all are smaller than the previous full-screen size.
- Keeps ambient controls at bottom left, restores both doors to the split-screen preview, and replaces Close with a car icon on the windshield.
- Requests controller status periodically while the ambient panel is open to reflect reported physical color, brightness and power changes. Reporting and Bluetooth sharing depend on the controller.

Test layout and physical light synchronization on the head unit while parked. Status may be delayed or unavailable, and the preview is an approximation. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.77

- Moves ambient controls into a translucent left-side panel opened by a settings button. Power, auto brightness, zone matching, wallpaper matching and orange warnings are icon toggles.
- Fills split-screen and full-screen with the ambient interior; narrow windows crop the image edges rather than leaving unused space.
- Uses a green play icon for the full-screen CarPlay shortcut, retaining its existing launcher action.
- Includes speed-independent orange warnings and a breathing ambient preview from v1.0.76.

Test the layout and lights while parked first; disable the effect if it distracts the driver. Physical controller behavior requires head-unit verification. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.76

- Allows the optional orange breathing warning to start and continue regardless of vehicle speed or GPS availability.
- Animates the ambient interior preview with an approximate orange breathing effect during the warning.
- Retains the nine-second limit, controller-status check and restoration, and stops warnings in reverse or when the app backgrounds.

Test the lights while parked first and disable the effect if it distracts the driver. Physical controller behavior and preview timing require head-unit verification. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.75

- Restores the earlier camera framing, raises the car slightly in split-screen, and zooms in slightly and enlarges the dock in full-screen.
- Adds selectable door/dashboard and floor/console light zones, independent colors and brightness, and a match-zones switch. The selected zone drives wallpaper matching; automatic brightness controls both zones.
- Keeps the swatches uniformly sized and sets orange and breathing mode while the lights are off to reduce warning color flashes before restoring the controller state.
- Shows a clearly labeled last-saved oil distance when no new reading is available. Saved values are not used for alerts; a fresh reading still depends on the head unit sending signal 170.

Test while parked: the physical zone wiring, breathing color and restore sequence, screen layouts and oil data require head-unit verification. A stored oil value may be outdated; check the factory display. GPS zero does not prove Park. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.74

- Uses the LOMO controller's single-color breathing mode in orange for stationary ambient warnings. Reads the controller status first and attempts to restore its mode, colors, brightness and power; skips the warning if status is unavailable.
- Keeps the last valid oil-service reading during the current FYT connection when an invalid update arrives. A new valid reading is still required after reconnecting.
- Enlarges dashboard widgets and dock icons in wide full-screen windows without changing split-screen, and adds orange and more quick-pick light colors.
- Centers the vehicle camera and adjusts its zoom for full and split windows, with extra space for the info panel.

Test on the head unit while parked; controller compatibility and oil readings remain unconfirmed. GPS zero does not prove the car is parked. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.73

- Removes the experimental CarLink music widget and notification listener.
- Moves oil alarm clearing to the **Oil service distance** row in Car info. Tap again to restore the alarm; clearing does not reset the car's service interval and remains in effect until restored.
- Shows a compact left-centered Car info panel in split-screen, preserving the full-screen layout.
- Prevents Back from exiting SEAT in full screen; use the CarPlay shortcut to open AB Launcher. Android, calls, the factory camera and other apps may still interrupt or cover SEAT.

Test on the head unit while parked. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.72

- Adds an experimental draggable CarLink music card in full-screen SEAT, showing artwork, title, artist and album when CarLink shares them through Android's media session.
- Tap the card and enable **SEAT music widget** in Android notification access. This grants the app notification access; the widget reads media sessions for CarLink only and keeps the data on the device.
- Factory CarLink compatibility is not confirmed: if it does not expose a compatible media session or song metadata, the card will say so rather than showing another app's music. Test on the head unit.

This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.71

- Shows the SEAT app logo on the split-screen shortcut and removes the preset-request confirmation message.
- Fits the entire ambient interior above the controls in split-screen with a softened background filling the sides.
- Adds day and night interior artwork following the selected theme, and reflects yellow warning fades in the ambient preview.

Test the split-screen layout on the head unit while parked. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.70

- After a yellow ambient warning, attempts to restore the saved color and brightness with the lights on, including after reconnecting.
- In split view, tap the SEAT widget to request AB preset 1. In full screen, the widget changes to CarPlay and opens AB Launcher. The GLB double-tap action is removed.

Experimental: Configure AB preset 1 as **Single (full screen)** for SEAT. Window detection and physical-light restoration need head-unit testing; controller state is not confirmed. GPS zero does not prove Park; use the warning only while parked. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.69

- Double-tap the 3D car to request AB Launcher's saved preset 1. Configure preset 1 in AB as **Single (full screen)** for SEAT.
- The optional physical ambient warning starts on a fresh zero-speed reading without the five-second stationary wait. GPS can be inaccurate: zero speed does not prove Park; use only while parked.

Experimental: AB Launcher 1.5.8 requires an active license or trial for preset control. Whether it moves an already embedded SEAT instance full-screen is unverified; test while parked. This does not simulate the sidebar button or integrate CarPlay. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.68

- Adds an opt-in physical ambient-light warning for doors, live low fuel and oil service: two slow yellow fades, with no wallpaper change.
- Requires recent GPS samples indicating the car is stationary and attempts to restore the previous app-sent light settings afterward.

Experimental: GPS cannot verify Park and may lag or be inaccurate. Use only while parked and test on the head unit. Controller power and command delivery are not confirmed; restoration after interruption requires reconnecting. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.67

- Places steady door and oil-service warning icons beneath the speedometer instead of above the car.
- Removes per-frame alert positioning to reduce rendering overhead. Door and service model animations remain unchanged.

Check alert visibility and rotation smoothness on the head unit while parked; the FPS improvement has not been measured on the vehicle. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.66

- Centers the fuel-range indicator above the bottom bar and lowers the initial vehicle framing in 3D and Road modes.
- Moves model alerts closer to the vehicle and away from the speed widget where space allows.
- Replaces the views button's car icon with an eye icon to distinguish it from Car info.

Vehicle readings and alert placement should be checked on the head unit while parked. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.65

- Adds a separate car-icon Info button to the bottom bar. Info retains the current 3D or Road scene; the mode button switches only between those two scenes.
- Uses car-angle icons for the front, back, tilt and side camera views, and adjusts dock spacing for the extra button.
- Replaces the swipeable maintenance page with oil-service distance in Car info, with selectable since-start and since-refuel trip readings.

Vehicle readings and units should be compared with the factory display while parked. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.64

- Adds an auto-rotation on/off icon to the camera views menu. It shares the saved rotation setting with Settings and is disabled in Road mode.

Vehicle readings and units should be compared with the factory display while parked. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.63

- Adds Info mode with a rotatable vehicle, trip information and a swipeable maintenance page. The usual dashboard, wallpaper, dock and shortcuts remain available.
- Replaces the quick-view bar with a right-side vertical menu of front, back, tilt and side icons. Wallpaper and rotation controls remain in Settings.
- Removes the double-tap-to-Home action from the 3D vehicle.

Vehicle readings and units depend on the CANBus profile and may be the last received values rather than live data. Compare them with the factory display while parked; opening the vehicle-settings app may be necessary to receive them. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.62

- Select SEAT as the default Android home app in the head unit settings. Double-tap the 3D car to invoke Android Home.
- The CarPlay shortcut opens AB Launcher if installed, or lets you choose and remember another app. It does not configure split-screen; Android and the head unit determine whether AB remains visible or in the background.
- Removes Open SEAT on wake and the CANBus speed capture; normal vehicle data and GPS speed remain unchanged.
- Makes day and night widgets more opaque and wallpaper-tinted without live blur.

Test Home, split-screen and the double-tap on the head unit while parked. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.61

- The temperature now uses the car's outside-temperature signal (CANBus 107, raw × 0.5) when the vehicle reports it, shown to 0.1°C. It falls back to the forecast/estimate only if the signal is absent. This signal is still unverified on every model; report if it differs from the dashboard.
- New Headunit setting "Open SEAT on wake" brings SEAT to the front after the head unit wakes from sleep or boots. It needs the Display over other apps permission, which the toggle requests. Some head units wake without sending the standard screen-on broadcast, so this may not work on every unit.

This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.60

- Adds an opt-in vehicle-speed diagnostic in Headunit settings. It records passenger-entered dashboard speeds alongside recent CANBus numeric updates so the signal can be investigated. It does not yet replace GPS speed.
- Start and share while parked; only a passenger should enter speeds during a drive. Review the raw vehicle data before sharing. Data is held in memory and is never sent automatically.

Collect a stationary sample and several steady speeds, then share the capture for analysis. The candidate speed signal may not be present in the CANBus module. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.59

- Restores vehicle-only oil-service distance in the native app. The wrench follows above the 3D car, alongside any door warning.
- Clear or restore the oil alarm in Headunit settings. Clearing hides its wrench, 3D animation and sound until explicitly restored, including across restarts; it does not reset the vehicle's service interval.
- Retains the offline weather display without the `~` marker.

Check oil and alert placement on the head unit while parked. The Golf 7 fuel-range and outside-temperature signals and vehicle speed remain unverified; speed remains GPS-based. Offline weather is still an estimate. A vehicle reading can stop updating without a detectable disconnect. This debug APK may require uninstalling an app signed with a different key, potentially erasing settings.

## Previous: v1.0.58

- Removes the `~` marker from the offline weather display. The offline temperature remains a location-based estimate, not a sensor measurement.
- Restores manual oil-service entry in Headunit settings. When the vehicle reading is unavailable, the saved value is used as a GPS-based estimate; the vehicle reading takes priority when available. The warning still activates at 5,000 km or less or when the vehicle reports service overdue.

Enter the current remaining kilometres again after upgrading or servicing: an older saved estimate may be out of date. GPS-based distance pauses without valid GPS or while the app is not running. A vehicle reading can also stop updating without a detectable disconnect. Compare with the car's service display while parked. This is a debug APK; a different signing key may require uninstalling the previous app and could erase settings.

## Previous: v1.0.57

- Uses the last valid vehicle oil-service distance received during the current FYT connection, rather than a GPS estimate. Warns at 5,000 km or less and identifies overdue service.
- Shows unavailable when disconnected or no valid reading has arrived; the native app does not fall back to a manual estimate. Speed remains GPS-based.

Compare the reading with the car's service display while parked. Opening the factory vehicle-settings screen may be necessary for a reading to arrive. A connected service can stop sending updates without a detectable disconnect, so the last reading is not guaranteed current. This is a debug APK; a different signing key may require uninstalling the previous app and could erase settings.

## Previous: v1.0.56

- Makes the door, hood and trunk warning larger and positions it above the 3D car, following its movement and camera view.
- Keeps the service warning in its existing dashboard position and preserves the reverse-camera rendering pause.

Check the alert position in full and split-screen and test reverse-camera behavior on the head unit while parked. This is a debug APK; a different signing key may require uninstalling the previous app and could erase settings.

## Previous: v1.0.55

- Removes the 30 FPS limiter so active animations can use the display's available frame rate, including for previously saved settings.
- Reduces small repeated allocations in road and door-state updates without merging GLB meshes or changing their mappings.
- Keeps the existing idle, background and reverse-camera rendering pauses and graphics quality settings.

Check smoothness, door and wheel animations, and reverse-camera behavior on the head unit while parked. Actual FPS depends on the hardware and model. This is a debug APK; a different signing key may require uninstalling the previous app and could erase settings.

## Previous: v1.0.54

- Reduces the full-screen clock further, limits text autosizing and refreshes the bundled interface assets.
- Restores manual oil-service distance entry. The countdown estimates distance from GPS speed and alerts at 5,000 km or less; it pauses when GPS speed is unavailable or the app is not running.
- Removes manual fuel entry and the PWA and APK export entries from the menu, while keeping native CANBus fuel readings.
- Makes the CarPlay shortcut open the head unit's home screen; it does not launch CarPlay.

Enter the remaining oil-service kilometres in Headunit settings and check the clock, countdown and home shortcut on the head unit while parked. GPS distance is an estimate and does not reset the car's service interval. Debug APKs signed with a different key may require uninstalling the old app, potentially erasing settings.

## Previous: v1.0.53

- Uses the weather forecast instead of the unverified CANBus temperature that could report a constant 0°C. Offline estimates are marked `~`; unavailable weather is shown as `--`.
- Saves the last valid vehicle oil-service value and labels it "last reported" when live data is unavailable. A missing or invalid service signal is shown in Headunit settings. Stale values are not used for live service alerts.

The oil display still needs the vehicle to send a valid service reading at least once; this update cannot guarantee the signal will be available on the head unit. Check weather and service readings while parked. Debug APKs signed with a different key may require uninstalling the old app, potentially erasing settings.

## Previous: v1.0.52

- Reduces the maximum clock font size to give the greeting more space while preserving the split-screen sizing and day/night toggle position.

Please check readability on the head unit while parked. Debug APKs signed with a different key may require uninstalling the old app, potentially erasing settings.

## Previous: v1.0.51

- Aligns the time and greeting to the left edge of the right dashboard widget, matching the left widget, while keeping the day/night toggle at the far right. Preserves the existing responsive font sizing and split-screen layout.

Please check both layouts and readability on the head unit while parked. Debug APKs signed with a different key may require uninstalling the old app, potentially erasing settings.

## Previous: v1.0.50

- Keeps Ambient Light and CarPlay shortcuts hidden until the loading screen finishes.
- Tints day-mode glass to match the selected wallpaper, using the same static, low-overhead approach as night mode.
- Aligns day and full date with time and greeting, and centers weather opposite the day/night toggle.
- Places remaining range directly above 3D/Road in wider windows while retaining the split-screen layout.

Please check both layouts, readability, and performance on the head unit while parked. Actual FPS improvements depend on the device. Debug APKs signed with a different key may require uninstalling the old app, potentially erasing settings.

## Previous: v1.0.49

- Reduces GPU load by replacing live glass blur with tinted static highlights; actual FPS improvements depend on the head unit.
- Fits the shortcut labels inside their existing split-screen widgets and centers Quick Views above its button where space permits. Shortcuts and fuel range hide while bottom menus are open.
- Uses the user-confirmed CANBus oil-service distance for the 5,000 km warning. Shows unavailable if no valid reading arrives; removes the manual service countdown and reset.

Please test performance, layouts, and the service reading while parked.
Double-tapping the model to force full screen is not included: AB Launcher
controls its panels and no supported integration was confirmed.
Debug APKs signed with a different key may require uninstalling the old app,
potentially erasing settings.

## Previous: v1.0.48

- Adds draggable, wallpaper-tinted Ambient Light and CarPlay-style widgets on either side of the fuel range. Their positions are saved separately. The CarPlay widget backgrounds SEAT; it does not launch CarPlay.
- Places door and oil-service warnings above the fuel range. Tap the fuel or oil warning again to restore its 3D animation without clearing the warning.
- Fills the full-screen ambient preview with the interior wallpaper, with translucent controls overlaid; split-screen fits the complete interior over a softened background.

Please test the widget positions, warning toggles and ambient preview while
parked. AB Launcher controls split-screen sizing; double-tap to force full
screen is not included. The vehicle oil-service reading remains experimental
and should only be enabled after comparing it with the car's service display.
Debug APKs signed with a different key may require uninstalling the old app,
potentially erasing settings.

## Previous: v1.0.47

- Reserves space for the volume controls in full and split-screen layouts.
- Adds independent, draggable ambient and green launcher shortcuts. Their positions are saved; tapping the green shortcut backgrounds the app rather than launching CarPlay. The 3D/Road button now only switches modes.
- Tapping the low-fuel range or oil-service warning stops its 3D animation without clearing the flashing warning. It returns after the warning clears and recurs.
- Shows an experimental possible vehicle oil-service distance in Headunit settings. Compare it with the car's oil-service display, not running mileage, and opt in only if it matches. If unavailable, the manual countdown is used. Neither resets the vehicle's service interval.

Please test while parked, especially shortcut dragging, volume spacing, fuel
and service alerts, and the experimental reading. Vehicle compatibility is
not confirmed. Android or the launcher may reclaim or restart the app.
Debug APKs signed with a different key may require uninstalling the old app,
potentially erasing settings.

## Previous: v1.0.46

- Holding the 3D/Road button now moves the app to the background instead of closing its activity. Returning should resume the current view when Android keeps the app in memory.
- Keeps the existing background and reverse rendering pauses.
- Replaces the volume slider with direct volume-down and volume-up buttons. The displayed level and mute icon follow FYT feedback, including steering-wheel changes.
- Moves mute to the left of the dock and Quick Views beside Settings; its menu opens to the left.
- Fills full-screen ambient preview side margins with a softened wallpaper extension while keeping the complete interior image visible.

Please test the volume buttons and leaving and returning through the head unit
launcher, including split-screen. FYT feedback may be delayed. Android or the
launcher may still reclaim or restart the app.
Debug APKs signed with a different key may require uninstalling the old app,
potentially erasing settings.

## Previous: v1.0.45

- Adds a compact FYT volume slider and mute/unmute icon to the full-width dock for full and split-screen use. The slider uses the 0–36 range confirmed for the target unit and follows reported volume and mute updates.
- Uses confirmed FYT feedback between volume steps; stops on missing feedback or unexpected changes instead of repeatedly sending commands.
- Centers the speed card below the top widgets, including at 2000×1200.
- Fits the entire ambient interior image above the controls without stretching or cropping.
- Adds wallpaper-colored glass highlights, edges and background blur on supported WebViews.

Please test the slider, mute button, steering-wheel synchronization, ambient
layout and glass performance while parked. FYT behavior and blur performance
depend on the head unit; the original FYT volume overlay may still appear.
Debug APKs signed with a different key may require uninstalling the old app,
potentially erasing settings.

## Previous: v1.0.44

- Adds an experimental FYT sound control to the bottom dock, with volume down, mute/unmute and volume up.
- Shows the volume level and mute status reported by FYT, including updates from steering-wheel controls when supported. The step marks are not a percentage and do not assume a maximum volume.
- Shows when the FYT sound module is unavailable, rather than silently falling back to Android media volume.

The FYT sound commands and feedback need testing on the head unit. The original
FYT volume overlay may still appear. Try the controls while parked and at low
volume. Debug APKs signed with a different key may require uninstalling the old
app, potentially erasing settings.

## Previous: v1.0.43

- Adds a translucent, glass-inspired finish to the dashboard cards and dock, using static highlights instead of backdrop blur to limit rendering overhead.
- Moves the speed card higher and reduces its size in full and split-screen layouts.
- Refreshes the ambient-light panel and buttons with matching translucent styling, a more compact split-screen layout and an always-visible Close button.
- Places day, date and weather in a left card, and time, greeting and the day/night control in a right card, sized for full and split-screen windows.
- Flashes the fuel icon yellow in the remaining-range display at 80 km or less instead of showing a separate low-fuel button. Tapping the low-range display opens settings.
- Keeps the full-width bottom dock and centered range display.
- Retains the ambient controls and reverse rendering behavior.

The layout and reverse behavior require testing on the head unit. Debug APKs
signed with a different key may require uninstalling the old app, potentially
erasing settings.
