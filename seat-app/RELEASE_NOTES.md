# SEAT v1.0.37

- The ambient controls adapt to narrower windows, including 37% split-screen layouts.
  Use the Compact button if your launcher does not report the display size correctly.
- When Android reports SEAT is covered or stopped, the WebGL scene is released and
  the model and last view are restored when the app becomes visible again.
- Removed the experimental camera, parking-sensor, CarPlay and CAN capture screens.
  The factory camera and a separately launched CarLink app remain independent.
- Keeps the existing WebGL renderer and its graphics controls. GPS speed and the
  existing vehicle dashboard data remain available.

The scene lifecycle and split layout have not been tested on the head unit. Some
factory camera overlays may not notify Android that SEAT is covered, so automatic
unloading and camera performance cannot be guaranteed. Test while parked first.
Debug APKs may require uninstalling an existing build with a different signature,
which can erase its settings.
