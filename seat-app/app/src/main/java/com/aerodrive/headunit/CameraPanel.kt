package com.aerodrive.headunit

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.widget.FrameLayout
import android.widget.TextView

@SuppressLint("ViewConstructor", "SetTextI18n")
class CameraPanel(
    private val activity: Activity,
    private val videoChannel: (Int, Boolean) -> Boolean
) : FrameLayout(activity) {
    private val preferences = activity.getSharedPreferences("camera", Context.MODE_PRIVATE)
    // Set on launch and wake until a picture appears, while video channels are being tried.
    private var probing = true
    private var attempt = 0
    private var requested = 0
    private var probedAt = 0L
    private val manager = activity.getSystemService(CameraManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val preview = TextureView(activity)
    private val status = TextView(activity)
    private var device: CameraDevice? = null
    private var surface: Surface? = null
    private var wanted = false
    private var vehicleReversing = false
    private var generation = 0

    private var opening = false
    private var lastFrameAt = 0L
    private var lastOpenAt = 0L
    private var wokeAt = SystemClock.elapsedRealtime()
    private var picture = false
    private var loggedState = ""
    private val reopenIfBlank = Runnable { if (wanted && !picture) open() }
    private var signalListener: ((Boolean) -> Unit)? = null
    private val detector = CameraSignalDetector()
    private val sample = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888)
    private val pixels = IntArray(64 * 36)

    private val watcher = object : Runnable {
        override fun run() {
            val listener = signalListener ?: return
            if (!wanted) return
            val now = SystemClock.elapsedRealtime()
            if (CameraSignalDetector.shouldReopen(
                    device != null, opening, picture, now - lastOpenAt, now - lastFrameAt, now - wokeAt
                )
            ) open()
            val fresh = device != null && now - lastFrameAt < STALE_MS
            var detail = 0.0
            if (fresh && preview.isAvailable) {
                preview.getBitmap(sample)
                sample.getPixels(pixels, 0, sample.width, 0, 0, sample.width, sample.height)
                detail = CameraSignalDetector.detail(pixels)
            }
            picture = detector.update(fresh, detail)
            probe(now)
            val state = "open=${device != null} frames=$fresh picture=$picture"
            if (state != loggedState) {
                loggedState = state
                ReverseLog.camera("$state detail=${detail.toInt()}")
            }
            listener(picture)
            handler.postDelayed(this, SAMPLE_MS)
        }
    }

    init {
        setBackgroundColor(Color.BLACK)
        isClickable = true
        addView(preview, LayoutParams(-1, -1))
        status.setTextColor(Color.WHITE)
        status.gravity = Gravity.CENTER
        addView(status, LayoutParams(-1, -1))
        preview.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                rotateUpright()
                if (wanted) open()
            }

            override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = rotateUpright()

            override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                close()
                return true
            }

            override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {
                lastFrameAt = SystemClock.elapsedRealtime()
            }
        }
    }

    // The reverse camera delivers its picture turned 90° clockwise. Turn it back and stretch it over
    // the whole panel so there are no black gaps.
    private fun rotateUpright() {
        val w = preview.width.toFloat()
        val h = preview.height.toFloat()
        if (w <= 0f || h <= 0f) return
        preview.setTransform(Matrix().apply {
            setRotate(-90f, w / 2, h / 2)
            postScale(w / h, h / w, w / 2, h / 2)
        })
    }

    /** Reports, several times a second, whether the camera is sending a picture. */
    fun watchSignal(listener: ((Boolean) -> Unit)?) {
        signalListener = listener
        restartWatcher()
    }

    /**
     * Keeps a watching preview running without showing it. It stays barely opaque because a fully
     * transparent TextureView stops receiving frames.
     */
    fun setConcealed(concealed: Boolean) {
        alpha = if (concealed) 0.01f else 1f
        isClickable = !concealed
        if (!concealed) bringToFront()
    }

    fun start() {
        val wasStopped = !wanted
        wanted = true
        if (wasStopped) {
            wokeAt = SystemClock.elapsedRealtime()
        }
        if (device == null && !opening) open()
        // Restarting a running watcher would forget the picture it has just detected.
        if (wasStopped) restartWatcher()
    }

    /** Closes and reopens a running camera, like switching it off and on. */
    fun restart(recoverVideo: Boolean = false) {
        wokeAt = SystemClock.elapsedRealtime()
        if (recoverVideo) armProbe()
        if (!wanted) return
        open()
        // Forget the picture seen before sleep.
        restartWatcher()
    }

    private fun armProbe() {
        if (probing) return
        probing = true
        attempt = 0
    }

    // Only after launch or wake with a blank picture: ask the head unit for the camera's video channel.
    private fun probe(now: Long) {
        if (!probing) return
        if (vehicleReversing) return
        if (picture) {
            probing = false
            if (requested > 0) {
                preferences.edit().putInt(CHANNEL_KEY, requested).apply()
                ReverseLog.camera("picture on video channel $requested")
            }
            return
        }
        if (now - wokeAt < CameraSignalDetector.PROBE_DELAY_MS || now - probedAt < CameraSignalDetector.PROBE_MS) return
        val next = CameraSignalDetector.probeChannel(preferences.getInt(CHANNEL_KEY, 0), attempt)
        if (next == 0) {
            probing = false
            releaseChannel()
            ReverseLog.camera("no video channel gave a picture")
            return
        }
        releaseChannel()
        if (!videoChannel(next, true)) return
        requested = next
        attempt++
        probedAt = now
        ReverseLog.camera("requested video channel $next")
        open()
    }

    private fun releaseChannel() {
        if (requested > 0) videoChannel(requested, false)
        requested = 0
    }

    /** The car reports reverse: give the head unit a moment, then reopen if there is still no picture. */
    fun onReverseSignal() {
        handler.removeCallbacks(reopenIfBlank)
        handler.postDelayed(reopenIfBlank, REVERSE_SETTLE_MS)
    }

    fun setVehicleReversing(reversing: Boolean) {
        vehicleReversing = reversing
    }

    fun stop() {
        wanted = false
        picture = false
        handler.removeCallbacks(reopenIfBlank)
        handler.removeCallbacks(watcher)
        probing = false
        releaseChannel()
        close()
    }

    private fun restartWatcher() {
        handler.removeCallbacks(watcher)
        detector.reset()
        picture = false
        if (wanted && signalListener != null) handler.postDelayed(watcher, SAMPLE_MS)
    }

    private fun close() {
        generation++
        opening = false
        device?.close()
        device = null
        surface?.release()
        surface = null
    }

    @Suppress("DEPRECATION")
    private fun open() {
        close()
        lastOpenAt = SystemClock.elapsedRealtime()
        lastFrameAt = 0L
        if (activity.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            status.text = "Camera permission is needed"
            return
        }
        val texture = preview.surfaceTexture ?: return
        val current = generation
        try {
            val ids = manager.cameraIdList
            if (ids.isEmpty()) {
                status.text = "Android reports no camera on this head unit"
                return
            }
            // Only the second camera is wired on this head unit.
            val id = ids.getOrElse(1) { ids[0] }
            status.text = ""
            ReverseLog.camera("opening camera $id of ${ids.joinToString()}")
            val sizes = manager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(SurfaceTexture::class.java)
            val size = sizes?.filter { it.width <= 1280 && it.height <= 720 }
                ?.maxByOrNull { it.width * it.height }
                ?: sizes?.filter { it.width <= 1920 && it.height <= 1080 }
                    ?.maxByOrNull { it.width * it.height }
            size?.let { texture.setDefaultBufferSize(it.width, it.height) }
            val target = Surface(texture).also { surface = it }
            opening = true
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    if (current != generation) {
                        camera.close()
                        return
                    }
                    opening = false
                    device = camera
                    try {
                        val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                        request.addTarget(target)
                        camera.createCaptureSession(listOf(target), object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(session: CameraCaptureSession) {
                                if (current != generation) return
                                try {
                                    session.setRepeatingRequest(request.build(), null, handler)
                                } catch (error: Exception) {
                                    fail(current, error.toString())
                                }
                            }

                            override fun onConfigureFailed(session: CameraCaptureSession) = fail(current, "configure failed")
                        }, handler)
                    } catch (error: Exception) {
                        fail(current, error.toString())
                    }
                }

                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    fail(current, "disconnected")
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    fail(current, "error $error")
                }
            }, handler)
        } catch (error: Exception) {
            // Vendor camera drivers throw undocumented exceptions; none of them should close SEAT.
            fail(current, error.toString())
        }
    }

    private fun fail(current: Int, reason: String) {
        Log.e("AeroDrive", "Camera unavailable: $reason")
        ReverseLog.camera("failed: $reason")
        if (current != generation) return
        close()
        status.text = "Camera unavailable ($reason)"
    }

    private companion object {
        const val CHANNEL_KEY = "videoChannel"
        const val SAMPLE_MS = 500L
        const val STALE_MS = 1_000L
        const val REVERSE_SETTLE_MS = 1_500L
    }
}
