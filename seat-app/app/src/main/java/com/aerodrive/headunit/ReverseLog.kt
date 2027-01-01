package com.aerodrive.headunit

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * In-memory record of what the head unit and the camera report, shown on screen because the head unit
 * has no debugger. System and camera lines are capped separately so camera retries cannot push out the rest.
 */
object ReverseLog {
    private const val SYSTEM_LINES = 120
    private const val CAMERA_LINES = 60
    private val system = ArrayDeque<Pair<Long, String>>()
    private val camera = ArrayDeque<Pair<Long, String>>()
    private val values = HashMap<Int, String>()

    /** A value from the FYT main module; only changes are recorded. */
    @Synchronized
    fun main(code: Int, value: String) {
        val previous = values.put(code, value)
        if (previous != value) add(system, SYSTEM_LINES, "main $code: ${previous ?: "-"} > $value")
    }

    @Synchronized
    fun system(line: String) = add(system, SYSTEM_LINES, line)

    @Synchronized
    fun camera(line: String) = add(camera, CAMERA_LINES, line)

    /** Newest first. */
    @Synchronized
    fun text(): String {
        val time = SimpleDateFormat("HH:mm:ss", Locale.US)
        return (system + camera).sortedByDescending { it.first }
            .joinToString("\n") { "${time.format(Date(it.first))}  ${it.second}" }
    }

    @Synchronized
    fun clear() {
        system.clear()
        camera.clear()
    }

    private fun add(lines: ArrayDeque<Pair<Long, String>>, limit: Int, line: String) {
        lines.addLast(System.currentTimeMillis() to line)
        while (lines.size > limit) lines.removeFirst()
    }
}
