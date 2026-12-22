package com.aerodrive.headunit

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.syu.ipc.IModuleCallback
import com.syu.ipc.IRemoteModule
import com.syu.ipc.IRemoteToolkit
import org.json.JSONObject
import org.json.JSONArray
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
        private const val MODULE_CODE_SOUND = 4
        private const val MODULE_CODE_CANBUS = 7
        private const val MAIN_REVERSE_CODE = 12
        private const val SOUND_COMMAND_VOLUME = 0
        private const val SOUND_UPDATE_VOLUME = 2
        private const val SOUND_UPDATE_MUTE = 3
    }

    private val canbusData = ConcurrentHashMap<Int, Int>()
    private data class DiagnosticValue(val receivedAt: Long, val ints: List<Int>, val floats: List<Double>)
    private val diagnosticData = ConcurrentHashMap<Int, DiagnosticValue>()
    @Volatile private var diagnosticStart: Long? = null
    private val preferences = context.getSharedPreferences("vehicle_state", Context.MODE_PRIVATE)
    @Volatile
    private var lastKnownFuelRangeKm: Int? =
        preferences.getInt("last_fuel_range_km", -1).takeIf { it in 1..2500 }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var toolkit: IRemoteToolkit? = null
    private var isServiceBound = false
    private var canbusModule: IRemoteModule? = null
    private var mainModule: IRemoteModule? = null
    @Volatile private var soundModule: IRemoteModule? = null
    @Volatile private var soundAvailable = false
    @Volatile private var soundVolume: Int? = null
    @Volatile private var soundMuted: Boolean? = null

    @Volatile
    var isSyuBound: Boolean = false
        private set

    @Volatile
    private var isStarted: Boolean = false

    @Volatile
    private var dispatchScheduled: Boolean = false

    private val canbusCallback = object : IModuleCallback.Stub() {
        override fun update(updateCode: Int, ints: IntArray?, flts: FloatArray?, strs: Array<out String>?) {
            val started = diagnosticStart
            if (started != null && isSyuBound && updateCode in 0..255) {
                val now = SystemClock.elapsedRealtime()
                if (now - started <= 300_000) {
                    diagnosticData[updateCode] = DiagnosticValue(
                        now,
                        ints?.take(16) ?: emptyList(),
                        flts?.take(16)?.filter { it.isFinite() }?.map { it.toDouble() } ?: emptyList()
                    )
                }
            }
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

    @Synchronized
    fun startSpeedDiagnostic(): Boolean {
        if (!isSyuBound || canbusModule == null) return false
        diagnosticStart = null
        diagnosticData.clear()
        diagnosticStart = SystemClock.elapsedRealtime()
        return true
    }

    @Synchronized
    fun readSpeedDiagnostic(): String {
        val now = SystemClock.elapsedRealtime()
        val started = diagnosticStart
        val active = started != null && isSyuBound && now - started <= 300_000
        val root = JSONObject()
        root.put("active", active)
        if (!active) return root.toString()
        val startTime = started ?: return root.toString()
        root.put("elapsedMs", now - startTime)
        val values = JSONObject()
        for ((code, value) in diagnosticData.entries.sortedBy { it.key }) {
            if (value.receivedAt < startTime) continue
            val item = JSONObject()
            item.put("ageMs", maxOf(0, now - value.receivedAt))
            item.put("ints", JSONArray(value.ints))
            item.put("floats", JSONArray(value.floats))
            values.put(code.toString(), item)
        }
        root.put("canbus", values)
        return root.toString()
    }

    @Synchronized
    fun stopSpeedDiagnostic() {
        diagnosticStart = null
        diagnosticData.clear()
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

    private val soundCallback = object : IModuleCallback.Stub() {
        override fun update(updateCode: Int, ints: IntArray?, flts: FloatArray?, strs: Array<out String>?) {
            if (!isSyuBound || soundModule == null) return
            val value = ints?.firstOrNull() ?: return
            when (updateCode) {
                SOUND_UPDATE_VOLUME -> if (value >= 0) soundVolume = value else return
                SOUND_UPDATE_MUTE -> soundMuted = value != 0
                else -> return
            }
            scheduleDispatch()
        }
    }

    fun sendVolumeCommand(action: String): Boolean {
        val command = when (action) {
            "up" -> -1
            "down" -> -2
            "mute" -> -5
            else -> {
                Log.w("AeroDrive", "Invalid FYT sound command: $action")
                return false
            }
        }
        val module = soundModule
        if (!isSyuBound || !soundAvailable || module == null) {
            Log.w("AeroDrive", "FYT sound module unavailable")
            return false
        }
        return try {
            module.cmd(SOUND_COMMAND_VOLUME, intArrayOf(command), null, null)
            true
        } catch (error: Exception) {
            Log.w("AeroDrive", "FYT sound command failed", error)
            false
        }
    }

    private fun clearSoundModule() {
        soundAvailable = false
        val module = soundModule
        soundModule = null
        soundVolume = null
        soundMuted = null
        if (module != null) {
            for (code in listOf(SOUND_UPDATE_VOLUME, SOUND_UPDATE_MUTE)) {
                try {
                    module.unregister(soundCallback, code)
                } catch (error: Exception) {
                    Log.w("AeroDrive", "Unable to unsubscribe from FYT sound update $code", error)
                }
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
            if (!isStarted) return
            canbusData.remove(170)
            canbusData.remove(108)
            try {
                val tk = IRemoteToolkit.Stub.asInterface(service)
                    ?: throw IllegalStateException("FYT toolkit returned a null binder")
                toolkit = tk
                isSyuBound = true
                try {
                    canbusModule = tk.getRemoteModule(MODULE_CODE_CANBUS)
                } catch (error: Exception) {
                    Log.w("AeroDrive", "FYT CANbus module unavailable", error)
                }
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

                try {
                    soundModule = tk.getRemoteModule(MODULE_CODE_SOUND)
                    val module = soundModule
                    if (module == null) {
                        Log.w("AeroDrive", "FYT sound module unavailable")
                    } else {
                        module.register(soundCallback, SOUND_UPDATE_VOLUME, 1)
                        module.register(soundCallback, SOUND_UPDATE_MUTE, 1)
                        soundAvailable = true
                    }
                } catch (error: Exception) {
                    Log.w("AeroDrive", "Unable to subscribe to FYT sound updates", error)
                    clearSoundModule()
                }

                canbusModule?.let { cb ->
                    for (code in 0..255) {
                        try {
                            cb.register(canbusCallback, code, 1)
                        } catch (_: Throwable) {}
                    }
                }
                scheduleDispatch()
            } catch (error: Exception) {
                Log.w("AeroDrive", "Unable to connect to FYT toolkit", error)
                isSyuBound = false
                clearSoundModule()
                scheduleDispatch()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            isSyuBound = false
            stopSpeedDiagnostic()
            canbusData.remove(170)
            canbusData.remove(108)
            clearSoundModule()
            toolkit = null
            canbusModule = null
            mainModule = null
            onReverseUpdate(false)
            scheduleDispatch()
        }

        override fun onBindingDied(name: ComponentName?) {
            onServiceDisconnected(name)
            unbindSyuService()
            if (isStarted) mainHandler.postDelayed({ bindSyuService() }, 3000)
        }

        override fun onNullBinding(name: ComponentName?) {
            Log.w("AeroDrive", "FYT toolkit returned no service")
            onServiceDisconnected(name)
            unbindSyuService()
        }
    }

    fun start() {
        if (isStarted) return
        isStarted = true
        bindSyuService()
    }

    fun stop() {
        isStarted = false
        stopSpeedDiagnostic()
        canbusData.remove(170)
        canbusData.remove(108)
        mainHandler.removeCallbacksAndMessages(null)
        dispatchScheduled = false
        clearSoundModule()
        try {
            mainModule?.unregister(mainCallback, MAIN_REVERSE_CODE)
        } catch (error: Exception) {
            Log.w("AeroDrive", "Unable to unsubscribe from FYT reverse signal", error)
        }
        unbindSyuService()
        isSyuBound = false
    }

    private fun unbindSyuService() {
        if (!isServiceBound) return
        try {
            context.unbindService(connection)
        } catch (error: IllegalArgumentException) {
            Log.w("AeroDrive", "Unable to unbind FYT toolkit", error)
        }
        isServiceBound = false
    }

    private fun bindSyuService() {
        if (!isStarted || isServiceBound) return
        try {
            val explicit = Intent("com.syu.ms.toolkit").apply {
                component = ComponentName("com.syu.ms", "app.ToolkitService")
            }
            isServiceBound = context.bindService(explicit, connection, Context.BIND_AUTO_CREATE)
            if (!isServiceBound) {
                val fallback = Intent("com.syu.ms.toolkit").setPackage("com.syu.ms")
                isServiceBound = context.bindService(fallback, connection, Context.BIND_AUTO_CREATE)
            }
            if (!isServiceBound) Log.w("AeroDrive", "FYT toolkit service unavailable")
        } catch (error: Exception) {
            Log.w("AeroDrive", "Unable to bind FYT toolkit", error)
        }
    }

    fun buildJsonSnapshot(): String {
        val root = JSONObject()
        root.put("ok", true)
        root.put("nativeApk", true)
        root.put("platform", "FYT_UIS8581A")
        root.put("syuBound", isSyuBound)
        val sound = JSONObject()
        sound.put("available", isSyuBound && soundAvailable)
        sound.put("volume", soundVolume ?: JSONObject.NULL)
        sound.put("muted", soundMuted ?: JSONObject.NULL)
        root.put("sound", sound)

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
        root.put("fuelRangeLive", isSyuBound && canbusData[108]?.let { it in 1..2500 } == true)

        val trip = JSONObject()
        canbusData[103]?.takeIf { it >= 0 }?.let { trip.put("distanceKm", it / 10.0) }
        canbusData[100]?.takeIf { it in 0..999 }?.let { trip.put("avgConsumption", it / 10.0) }
        canbusData[104]?.takeIf { it in 0..350 }?.let { trip.put("avgSpeedKmh", it) }
        canbusData[102]?.takeIf { it >= 0 }?.let { trip.put("driveTimeMin", it) }
        canbusData[106]?.takeIf { it >= 0 }?.let { trip.put("odometerKm", it) }
        root.put("trip", trip)

        val maintenance = JSONObject()
        if (isSyuBound) canbusData[170]?.let { maintenance.put("candidateOilRaw", it) }
        root.put("maintenance", maintenance)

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
