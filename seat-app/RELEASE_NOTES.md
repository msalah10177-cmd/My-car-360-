# SEAT v1.0.38

- Restores the FYT reverse signal listener used by v1.0.25. While reverse is
  active, the 3D scene is unloaded; it reloads with the previous view after
  reverse ends and SEAT is visible. The factory camera remains independent.
- Removes the Compact switch. The interior preview fills the app window, with
  smaller controls in a 50%-opaque, scrollable panel over the interior.
- Retains GPS speed, dashboard data, and existing WebGL performance settings.

Reverse detection depends on the FYT head unit reporting main-module signal 12.
Neither it nor the ambient layout has been tested on the head unit. Test while
parked first; actual memory savings and camera performance cannot be guaranteed.
The model file buffer remains in memory for restoration. Debug APKs signed with a
different key may require uninstalling the old app, potentially erasing settings.
