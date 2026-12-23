# SEAT Split

A separate Android 10 launcher for the SEAT app and the head unit's installed CarLink app. It does not replace or update either app.

1. Install SEAT Split, SEAT, and CarLink.
2. Open SEAT Split, enable its accessibility service in Android settings, and select the installed CarLink app.
3. Exit any existing split-screen session, then tap **Open SEAT + CarLink**. After setup, opening the launcher icon starts it automatically.

To change the selected app later, temporarily disable the SEAT Split accessibility service, reopen SEAT Split, choose the app, and re-enable the service.

The service observes window information to start and check the layout. It does not collect or transmit it. It asks Android to put SEAT on the primary (normally left) side, then opens CarLink on the other side. The head unit controls the divider, app placement, system bars, and whether split screen is supported. The launcher hides bars on its own setup screen only; it cannot guarantee immersive mode in other apps. This has not been verified on the FYT head unit. If the action is rejected or the layout is not confirmed, an error is shown; use Android's manual split screen instead.

Build with JDK 17, Android SDK 34 and Gradle 8.7: `cd split-launcher && gradle assembleDebug`. The published APK is a debug-signed test build; a later independently signed build may require uninstalling it before upgrading.
