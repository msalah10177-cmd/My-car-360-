package com.aerodrive.headunit

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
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
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView

@SuppressLint("ViewConstructor", "SetTextI18n")
class CameraPanel(private val activity: Activity) : FrameLayout(activity) {
    private val manager = activity.getSystemService(CameraManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val preview = TextureView(activity)
    private val status = TextView(activity)
    private val switcher = Button(activity)
    private var cameraIds = emptyList<String>()
    private var cameraIndex = 0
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
        switcher.visibility = GONE
        switcher.setOnClickListener {
            if (cameraIds.isEmpty()) return@setOnClickListener
            cameraIndex = (cameraIndex + 1) % cameraIds.size
            open()
        }
        addView(switcher, LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        preview.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                if (wanted) open()
            }

            override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

            override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                close()
                return true
            }

            override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
        }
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
            cameraIds = manager.cameraIdList.toList()
            if (cameraIds.isEmpty()) {
                status.text = "Android reports no camera on this head unit"
                return
            }
            cameraIndex %= cameraIds.size
            val id = cameraIds[cameraIndex]
            switcher.text = "Camera ${cameraIndex + 1} of ${cameraIds.size}"
            switcher.visibility = if (cameraIds.size > 1) VISIBLE else GONE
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
