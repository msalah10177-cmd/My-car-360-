package com.aerodrive.headunit

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.syu.ipc.IModuleCallback
import com.syu.ipc.IRemoteModule
import com.syu.ipc.IRemoteToolkit
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Direct in-process FYT / Syu (UIS8581A / UIS7862) CANbus reader.
 * Binds to com.syu.ms (app.ToolkitService) via com.syu.ipc.IRemoteToolkit with no root required,
 * captures live Raise (RZC) VW Golf 8 2021 / MQB signals, and pushes updates directly to WebView.
 */
class FytCanbusManager(
    private val context: Context,
    private val onSnapshotUpdate: (jsonPayload: String) -> Unit,
    private val onReverseUpdate: (active: Boolean) -> Unit
) {
    companion object {
        private const val MODULE_CODE_MAIN = 0
        private const val MODULE_CODE_CANBUS = 7
        private const val MAIN_REVERSE_CODE = 12
    }

    private val canbusData = ConcurrentHashMap<Int, Int>()
    private val preferences = context.getSharedPreferences("vehicle_state", Context.MODE_PRIVATE)
    @Volatile
    private var lastKnownFuelRangeKm: Int? =
        preferences.getInt("last_fuel_range_km", -1).takeIf { it in 1..2500 }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var toolkit: IRemoteToolkit? = null
    private var canbusModule: IRemoteModule? = null
    private var mainModule: IRemoteModule? = null

    @Volatile
    var isSyuBound: Boolean = false
        private set

    @Volatile
    private var isStarted: Boolean = false

    @Volatile
    private var dispatchScheduled: Boolean = false

    private val canbusCallback = object : IModuleCallback.Stub() {
        override fun update(updateCode: Int, ints: IntArray?, flts: FloatArray?, strs: Array<out String>?) {
            val value = ints?.firstOrNull() ?: return
            val prev = canbusData.put(updateCode, value)
            if (prev == null || prev != value) {
                if (updateCode == 108 && value in 1..2500) {
                    lastKnownFuelRangeKm = value
                    preferences.edit().putInt("last_fuel_range_km", value).apply()
                }
                scheduleDispatch()
            }
        }
    }

    private val mainCallback = object : IModuleCallback.Stub() {
        override fun update(updateCode: Int, ints: IntArray?, flts: FloatArray?, strs: Array<out String>?) {
            if (updateCode != MAIN_REVERSE_CODE) return
            val active = (ints?.firstOrNull() ?: return) != 0
            mainHandler.post {
                if (isStarted && isSyuBound) onReverseUpdate(active)
            }
        }
    }

    private fun scheduleDispatch() {
        if (dispatchScheduled) return
        dispatchScheduled = true
        mainHandler.postDelayed({
            dispatchScheduled = false
            onSnapshotUpdate(buildJsonSnapshot())
        }, 120)
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            try {
                val tk = IRemoteToolkit.Stub.asInterface(service)
                toolkit = tk
                canbusModule = tk.getRemoteModule(MODULE_CODE_CANBUS)
                isSyuBound = true
                try {
                    mainModule = tk.getRemoteModule(MODULE_CODE_MAIN)
                    val module = mainModule
                    if (module == null) {
                        Log.w("AeroDrive", "FYT main module unavailable; reverse detection disabled")
                    } else {
                        module.register(mainCallback, MAIN_REVERSE_CODE, 1)
                    }
                } catch (error: Exception) {
                    Log.w("AeroDrive", "Unable to subscribe to FYT reverse signal", error)
                }

                canbusModule?.let { cb ->
                    for (code in 0..255) {
                        try {
                            cb.register(canbusCallback, code, 1)
                        } catch (_: Throwable) {}
                    }
                }
                scheduleDispatch()
            } catch (_: Throwable) {
                isSyuBound = false
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            isSyuBound = false
            toolkit = null
            canbusModule = null
            mainModule = null
            onReverseUpdate(false)
            if (isStarted) {
                mainHandler.postDelayed({ bindSyuService() }, 3000)
            }
        }
    }

    fun start() {
        if (isStarted) return
        isStarted = true
        bindSyuService()
    }

    fun stop() {
        isStarted = false
        mainHandler.removeCallbacksAndMessages(null)
        try {
            mainModule?.unregister(mainCallback, MAIN_REVERSE_CODE)
        } catch (error: Exception) {
            Log.w("AeroDrive", "Unable to unsubscribe from FYT reverse signal", error)
        }
        try {
            if (isSyuBound) {
                context.unbindService(connection)
            }
        } catch (_: Throwable) {}
        isSyuBound = false
    }

    private fun bindSyuService() {
        if (!isStarted) return
        try {
            val explicit = Intent("com.syu.ms.toolkit").apply {
                component = ComponentName("com.syu.ms", "app.ToolkitService")
            }
            val bound = context.bindService(explicit, connection, Context.BIND_AUTO_CREATE)
            if (!bound) {
                val fallback = Intent("com.syu.ms.toolkit").setPackage("com.syu.ms")
                context.bindService(fallback, connection, Context.BIND_AUTO_CREATE)
            }
        } catch (_: Throwable) {
            // Non-FYT device (e.g. phone/tablet) — simply run without FYT CANbus
        }
    }

    fun buildJsonSnapshot(): String {
        val root = JSONObject()
        root.put("ok", true)
        root.put("nativeApk", true)
        root.put("platform", "FYT_UIS8581A")
        root.put("syuBound", isSyuBound)

        val doors = JSONObject()
        doors.put("fl", (canbusData[1] ?: 0) != 0)
        doors.put("fr", (canbusData[2] ?: 0) != 0)
        doors.put("rl", (canbusData[3] ?: 0) != 0)
        doors.put("rr", (canbusData[4] ?: 0) != 0)
        doors.put("trunk", (canbusData[5] ?: 0) != 0)
        doors.put("hood", (canbusData[0] ?: 0) != 0)
        root.put("doors", doors)

        val fuelRangeKm = canbusData[108]?.takeIf { it in 1..2500 } ?: lastKnownFuelRangeKm
        fuelRangeKm?.let { root.put("fuelRangeKm", it) }

        val trip = JSONObject()
        canbusData[103]?.takeIf { it >= 0 }?.let { trip.put("distanceKm", it / 10.0) }
        canbusData[100]?.takeIf { it in 0..999 }?.let { trip.put("avgConsumption", it / 10.0) }
        canbusData[104]?.takeIf { it in 0..350 }?.let { trip.put("avgSpeedKmh", it) }
        canbusData[102]?.takeIf { it >= 0 }?.let { trip.put("driveTimeMin", it) }
        canbusData[106]?.takeIf { it >= 0 }?.let { trip.put("odometerKm", it) }
        root.put("trip", trip)

        root.put("maintenance", JSONObject())

        canbusData[107]?.let { raw ->
            val temperatureC = raw * 0.5
            if (temperatureC in -50.0..80.0) {
                root.put("outdoorTempC", temperatureC)
            }
        }
        canbusData[111]?.takeIf { it in 80..180 }?.let { root.put("batteryV", it / 10.0) }

        return root.toString()
    }
}
