package com.aerodrive.headunit

import android.app.Application
import android.content.IntentFilter
import android.os.Build

class SeatApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // SCREEN_ON and USER_PRESENT cannot be declared in the manifest.
        val filter = IntentFilter().apply {
            addAction(android.content.Intent.ACTION_SCREEN_ON)
            addAction(android.content.Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(WakeLaunchReceiver(), filter, RECEIVER_EXPORTED)
        } else {
            registerReceiver(WakeLaunchReceiver(), filter)
        }
    }
}
