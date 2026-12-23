package com.aerodrive.headunit

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class WakeLaunchReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in WAKE_ACTIONS) return
        val preferences = context.getSharedPreferences(MainActivity.APP_PREFERENCES, Context.MODE_PRIVATE)
        if (!preferences.getBoolean(KEY_OPEN_ON_WAKE, false)) return
        try {
            context.startActivity(
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            )
        } catch (error: Exception) {
            Log.w("AeroDrive", "Unable to bring SEAT to the front after wake", error)
        }
    }

    companion object {
        const val KEY_OPEN_ON_WAKE = "open_on_wake"
        val WAKE_ACTIONS = setOf(
            Intent.ACTION_SCREEN_ON,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON"
        )
    }
}
