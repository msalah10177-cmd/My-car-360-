package com.aerodrive.headunit

import android.os.SystemClock
import android.util.Log
import com.syu.ipc.IModuleCallback
import com.syu.ipc.IRemoteModule

internal class FytCanbusDiagnostics {
    @Volatile private var active = false
    @Volatile private var ready = false
    @Volatile private var worker: Thread? = null
    @Volatile private var recorder: CanbusDiagnosticRecorder? = null

    @Synchronized
    fun start(module: IRemoteModule, profile: Int?): Boolean {
        if (worker?.isAlive == true) return false
        val startedAt = SystemClock.elapsedRealtime()
        val capture = CanbusDiagnosticRecorder(startedAt, profile)
        recorder = capture
        active = true
        ready = false
        val callback = object : IModuleCallback.Stub() {
            override fun update(updateCode: Int, ints: IntArray?, flts: FloatArray?, strs: Array<out String>?) {
                if (active) capture.record(updateCode, ints, flts, !strs.isNullOrEmpty(), SystemClock.elapsedRealtime())
            }
        }
        val thread = Thread({
            val registered = mutableListOf<Int>()
            var failures = 0
            try {
                val codes = (0..255).toList() + (1000..1100).toList()
                for ((index, code) in codes.withIndex()) {
                    if (!active || SystemClock.elapsedRealtime() - startedAt >= 180_000L) break
                    try {
                        module.register(callback, code, 1)
                        registered.add(code)
                    } catch (error: Exception) {
                        failures++
                        Log.w("AeroDrive", "CAN diagnostic subscription failed for $code", error)
                    }
                    if (index % 8 == 7) Thread.sleep(40)
                }
                capture.note("Subscriptions ready: ${registered.size}; failed: $failures", SystemClock.elapsedRealtime())
                ready = active
                while (active && SystemClock.elapsedRealtime() - startedAt < 180_000L) Thread.sleep(200)
            } catch (error: InterruptedException) {
                Log.i("AeroDrive", "CAN diagnostics interrupted", error)
            } finally {
                active = false
                ready = false
                capture.note("Capture stopped", SystemClock.elapsedRealtime())
                var unsubscribeFailures = 0
                for (code in registered) {
                    try {
                        module.unregister(callback, code)
                    } catch (error: Exception) {
                        unsubscribeFailures++
                        Log.w("AeroDrive", "CAN diagnostic unsubscribe failed for $code", error)
                    }
                }
                capture.note("Cleanup complete; unsubscribe failures: $unsubscribeFailures", SystemClock.elapsedRealtime())
            }
        }, "fyt-can-diagnostics")
        worker = thread
        thread.start()
        return true
    }

    fun stop() {
        if (active) recorder?.note("Stop requested", SystemClock.elapsedRealtime())
        active = false
        ready = false
    }
    fun marker(label: String): Boolean {
        if (!active || !ready) return false
        recorder?.marker(label, SystemClock.elapsedRealtime())
        return true
    }
    fun report(): String? = recorder?.report()
}
