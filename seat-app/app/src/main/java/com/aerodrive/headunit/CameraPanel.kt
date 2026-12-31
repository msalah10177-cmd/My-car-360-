package com.aerodrive.headunit

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.widget.FrameLayout
import android.widget.TextView

@SuppressLint("ViewConstructor", "SetTextI18n")
class CameraPanel(private val activity: Activity) : FrameLayout(activity) {
    private val manager = activity.getSystemService(CameraManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val preview = TextureView(activity)
    private val status = TextView(activity)
    private val sensors = TextView(activity)
    private var device: CameraDevice? = null
    private var surface: Surface? = null
    private var wanted = false
    private var generation = 0

    init {
        setBackgroundColor(Color.BLACK)
        isClickable = true
        addView(preview, LayoutParams(-1, -1))
        status.setTextColor(Color.WHITE)
        status.gravity = Gravity.CENTER
        addView(status, LayoutParams(-1, -1))
        sensors.setTextColor(Color.WHITE)
        sensors.setShadowLayer(4f, 0f, 1f, Color.BLACK)
        addView(sensors, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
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

            override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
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

    /** Raw rear radar values (RL, RML, RMR, RR), shown so their scale can be checked in the car. */
    fun showSensors(values: IntArray?) {
        sensors.text = if (values == null) "Rear sensors: no data" else "Rear sensors: ${values.joinToString("  ")}"
    }

    fun start() {
        wanted = true
        open()
    }

    fun stop() {
        wanted = false
        close()
    }

    private fun close() {
        generation++
        device?.close()
        device = null
        surface?.release()
        surface = null
    }

    @Suppress("DEPRECATION")
    private fun open() {
        close()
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
            val size = manager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(SurfaceTexture::class.java)
                ?.filter { it.width <= 1920 && it.height <= 1080 }
                ?.maxByOrNull { it.width * it.height }
            size?.let { texture.setDefaultBufferSize(it.width, it.height) }
            val target = Surface(texture).also { surface = it }
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    if (current != generation) {
                        camera.close()
                        return
                    }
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
        if (current == generation) status.text = "Camera unavailable ($reason)"
    }
}
