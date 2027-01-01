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
import java.util.concurrent.ConcurrentHashMap

/**
 * Direct in-process FYT / Syu (UIS8581A / UIS7862) CANbus reader.
 * Binds to com.syu.ms (app.ToolkitService) via com.syu.ipc.IRemoteToolkit with no root required,
 * captures live Raise (RZC) VW Golf 8 2021 / MQB signals, and pushes updates directly to WebView.
 */
class FytCanbusManager(
    private val context: Context,
    private val onSnapshotUpdate: (jsonPayload: String) -> Unit,
    private val onReverseUpdate: (active: Boolean) -> Unit,
    private val onRadarUpdate: (values: IntArray) -> Unit
) {
    companion object {
        private const val MODULE_CODE_MAIN = 0
        private const val MODULE_CODE_SOUND = 4
        private const val MODULE_CODE_CANBUS = 7
        private const val MAIN_REVERSE_CODE = 12
        private const val MAIN_VIDEO_CHANNEL_COMMAND = 22
        // FYT main module: rear radar left, mid-left, mid-right, right.
        private val MAIN_REAR_RADAR_CODES = 18..21
        // Recorded in ReverseLog; parking distances change too often to be useful there.
        private val MAIN_RADAR_DISPLAY_CODES = 13..21
        private val MAIN_LOG_CODES = (0..119).filter { it != MAIN_REVERSE_CODE && it !in MAIN_RADAR_DISPLAY_CODES }
        private const val SOUND_COMMAND_VOLUME = 0
        private const val SOUND_UPDATE_VOLUME = 2
        private const val SOUND_UPDATE_MUTE = 3
        private const val CANBUS_PROFILE_CODE = 1000
        private val INFO_CODES = listOf(97, 98, 99, 100, 101, 107, 108, 109, 110, 111, 167, 168, 169, 170)
        private val CANBUS_CODES = ((0..5).toList() + (97..111).toList() + INFO_CODES).distinct()
        private const val SNAPSHOT_INTERVAL_MS = 120L
    }

    private val canbusData = ConcurrentHashMap<Int, Int>()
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

    private val dispatchLock = Any()
    private var dispatchScheduled: Boolean = false
    private var lastDispatchAt: Long? = null
    @Volatile private var lastInvalidOilRaw: Int? = null

    private val requestOilService = object : Runnable {
        override fun run() {
            val module = canbusModule
            val profile = canbusData[CANBUS_PROFILE_CODE]
            if (!isStarted || !isSyuBound || module == null || profile == null ||
                !OilServiceReading.supportsRefresh(profile) || canbusData.containsKey(170)) return
            try {
                // Golf7MaintenanceActi.onResume in the bundled vehicle-settings APK.
                module.cmd(98, intArrayOf(3), null, null)
                Log.i("AeroDrive", "Requested oil service data for FYT profile $profile")
            } catch (error: Exception) {
                Log.w("AeroDrive", "Unable to request oil service data", error)
            }
            mainHandler.postDelayed(this, 60_000L)
        }
    }

    private val canbusCallback = object : IModuleCallback.Stub() {
        override fun update(updateCode: Int, ints: IntArray?, flts: FloatArray?, strs: Array<out String>?) {
            if (!isStarted) return
            val value = ints?.firstOrNull() ?: return
            if (updateCode == 170 && !OilServiceReading.valid(value)) {
                if (lastInvalidOilRaw != value) {
                    lastInvalidOilRaw = value
                    Log.w("AeroDrive", "Ignoring invalid FYT oil service signal 170: $value")
                }
                return
            }
            if (updateCode == VehicleSpeedReading.SPEED_SIGNAL_CODE) {
                val profile = canbusData[CANBUS_PROFILE_CODE] ?: return
                if (VehicleSpeedReading.kmh(profile, updateCode, value) == null) {
                    if (canbusData.remove(updateCode) != null) scheduleDispatch()
                    return
                }
            }
            val prev = canbusData.put(updateCode, value)
            if (updateCode == CANBUS_PROFILE_CODE && prev != value) {
                if (prev != null) canbusData.remove(170)
                canbusData.remove(VehicleSpeedReading.SPEED_SIGNAL_CODE)
                if (!OilServiceReading.supportsRefresh(value)) {
                    Log.i("AeroDrive", "Automatic oil service request unsupported for FYT profile $value")
                }
                mainHandler.post {
                    mainHandler.removeCallbacks(requestOilService)
                    mainHandler.postDelayed(requestOilService, 2_000L)
                }
            }
            if (prev == null || prev != value) {
                if (updateCode == 108 && value in 1..2500) {
                    lastKnownFuelRangeKm = value
                    preferences.edit().putInt("last_fuel_range_km", value).apply()
                }
                scheduleDispatch()
            }
        }
    }

    private val rearRadar = IntArray(4)

    private val mainCallback = object : IModuleCallback.Stub() {
        override fun update(updateCode: Int, ints: IntArray?, flts: FloatArray?, strs: Array<out String>?) {
            if (updateCode !in MAIN_RADAR_DISPLAY_CODES) {
                ReverseLog.main(updateCode, ints?.joinToString(",") ?: "")
            }
            if (updateCode in MAIN_REAR_RADAR_CODES) {
                val value = ints?.firstOrNull() ?: return
                mainHandler.post {
                    if (!isStarted || !isSyuBound) return@post
                    rearRadar[updateCode - MAIN_REAR_RADAR_CODES.first] = value
                    onRadarUpdate(rearRadar.copyOf())
                }
                return
            }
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

    /** Asks the head unit to route video [channel] to the camera, or releases it (main command 22). */
    fun requestVideoChannel(channel: Int, on: Boolean): Boolean {
        val module = mainModule
        if (!isSyuBound || module == null) return false
        return try {
            module.cmd(MAIN_VIDEO_CHANNEL_COMMAND, intArrayOf(channel, if (on) channel else 0), null, null)
            true
        } catch (error: Exception) {
            Log.w("AeroDrive", "FYT video channel command failed", error)
            false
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
        synchronized(dispatchLock) {
            if (!isStarted || dispatchScheduled) return
            dispatchScheduled = true
            val now = SystemClock.elapsedRealtime()
            val delay = SnapshotTiming.delay(lastDispatchAt, now, SNAPSHOT_INTERVAL_MS)
            mainHandler.postDelayed({
                synchronized(dispatchLock) {
                    dispatchScheduled = false
                    lastDispatchAt = SystemClock.elapsedRealtime()
                }
                onSnapshotUpdate(buildJsonSnapshot())
            }, delay)
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (!isStarted) return
            INFO_CODES.forEach { canbusData.remove(it) }
            canbusData.remove(108)
            canbusData.remove(CANBUS_PROFILE_CODE)
            canbusData.remove(VehicleSpeedReading.SPEED_SIGNAL_CODE)
            mainHandler.removeCallbacks(requestOilService)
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
                        MAIN_REAR_RADAR_CODES.forEach { module.register(mainCallback, it, 1) }
                        MAIN_LOG_CODES.forEach {
                            try {
                                module.register(mainCallback, it, 1)
                            } catch (error: Exception) {
                                Log.w("AeroDrive", "Unable to watch FYT main code $it", error)
                            }
                        }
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
                    for (code in CANBUS_CODES) {
                        try {
                            cb.register(canbusCallback, code, 1)
                        } catch (error: Exception) {
                            if (code == 170) Log.w("AeroDrive", "Unable to subscribe to FYT oil service signal 170", error)
                        }
                    }
                    try {
                        cb.register(canbusCallback, CANBUS_PROFILE_CODE, 1)
                    } catch (error: Exception) {
                        Log.w("AeroDrive", "Unable to subscribe to FYT CANbus profile", error)
                    }
                    try {
                        cb.register(canbusCallback, VehicleSpeedReading.SPEED_SIGNAL_CODE, 1)
                    } catch (error: Exception) {
                        Log.w("AeroDrive", "Unable to subscribe to FYT vehicle speed signal", error)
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
            mainHandler.removeCallbacks(requestOilService)
            INFO_CODES.forEach { canbusData.remove(it) }
            canbusData.remove(108)
            canbusData.remove(CANBUS_PROFILE_CODE)
            canbusData.remove(VehicleSpeedReading.SPEED_SIGNAL_CODE)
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
        INFO_CODES.forEach { canbusData.remove(it) }
        canbusData.remove(108)
        canbusData.remove(CANBUS_PROFILE_CODE)
        canbusData.remove(VehicleSpeedReading.SPEED_SIGNAL_CODE)
        mainHandler.removeCallbacksAndMessages(null)
        synchronized(dispatchLock) {
            dispatchScheduled = false
            lastDispatchAt = null
        }
        clearSoundModule()
        for (code in CANBUS_CODES) {
            try {
                canbusModule?.unregister(canbusCallback, code)
            } catch (error: Exception) {
                Log.w("AeroDrive", "Unable to unsubscribe from FYT CANbus signal $code", error)
            }
        }
        try {
            canbusModule?.unregister(canbusCallback, CANBUS_PROFILE_CODE)
        } catch (error: Exception) {
            Log.w("AeroDrive", "Unable to unsubscribe from FYT CANbus profile", error)
        }
        try {
            canbusModule?.unregister(canbusCallback, VehicleSpeedReading.SPEED_SIGNAL_CODE)
        } catch (error: Exception) {
            Log.w("AeroDrive", "Unable to unsubscribe from FYT vehicle speed signal", error)
        }
        try {
            mainModule?.unregister(mainCallback, MAIN_REVERSE_CODE)
            MAIN_REAR_RADAR_CODES.forEach { mainModule?.unregister(mainCallback, it) }
            MAIN_LOG_CODES.forEach { mainModule?.unregister(mainCallback, it) }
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
        val profile = canbusData[CANBUS_PROFILE_CODE]
        val vehicleSpeed = profile?.let { currentProfile ->
            canbusData[VehicleSpeedReading.SPEED_SIGNAL_CODE]?.let { value ->
                VehicleSpeedReading.kmh(currentProfile, VehicleSpeedReading.SPEED_SIGNAL_CODE, value)
            }
        }
        root.put("vehicleSpeedKmh", if (isSyuBound) vehicleSpeed ?: JSONObject.NULL else JSONObject.NULL)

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

        val info = JSONObject()
        if (isSyuBound) {
            INFO_CODES.forEach { code ->
                canbusData[code]?.let { info.put(code.toString(), it) }
            }
        }
        root.put("factoryInfo", info)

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
