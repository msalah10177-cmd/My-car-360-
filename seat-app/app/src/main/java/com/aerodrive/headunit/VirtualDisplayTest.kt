package com.aerodrive.headunit

import android.app.Activity
import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Build
import android.util.Log
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

class VirtualDisplayTest(private val activity: Activity) {
    private var dialog: AlertDialog? = null
    private var virtualDisplay: VirtualDisplay? = null

    fun show() {
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = activity.packageManager.queryIntentActivities(query, 0)
            .asSequence()
            .mapNotNull { result ->
                val info = result.activityInfo ?: return@mapNotNull null
                if (info.packageName == activity.packageName) return@mapNotNull null
                val label = result.loadLabel(activity.packageManager).toString().ifBlank { info.packageName }
                label to info.packageName
            }
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
            .toList()

        if (apps.isEmpty()) {
            AlertDialog.Builder(activity)
                .setTitle("Virtual display test")
                .setMessage("No launchable apps were found.")
                .setPositiveButton(android.R.string.ok, null)
                .show()
            return
        }

        dialog = AlertDialog.Builder(activity)
            .setTitle("Choose CarLink for virtual display test")
            .setItems(apps.map { "${it.first} (${it.second})" }.toTypedArray()) { _, index ->
                showPreview(apps[index].first, apps[index].second)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun close() {
        dialog?.dismiss()
        dialog = null
        releaseDisplay()
    }

    private fun releaseDisplay() {
        virtualDisplay?.release()
        virtualDisplay = null
    }

    private fun showPreview(label: String, packageName: String) {
        val launchIntent = activity.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent == null) {
            AlertDialog.Builder(activity)
                .setTitle("Virtual display test")
                .setMessage("$label is no longer available to launch.")
                .setPositiveButton(android.R.string.ok, null)
                .show()
            return
        }

        val density = activity.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val status = TextView(activity).apply {
            text = "Test while parked. Starting $label may interrupt its current session in AB. " +
                "The preview is view-only: touch controls are not implemented. Closing the test ends the virtual display."
            setTextColor(Color.WHITE)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val surfaceView = SurfaceView(activity).apply {
            holder.setFixedSize(800, 480)
        }
        val layout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(20, 20, 20))
            addView(status, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(surfaceView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(240)))
        }
        surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) = Unit
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
            override fun surfaceDestroyed(holder: SurfaceHolder) {
                if (virtualDisplay != null && dialog?.isShowing == true) {
                    status.text = "The preview surface was closed. Close the test and try again."
                }
                releaseDisplay()
            }
        })

        val preview = AlertDialog.Builder(activity)
            .setTitle("Virtual display test: $label")
            .setView(layout)
            .setPositiveButton("Start test", null)
            .setNegativeButton("Close", null)
            .create()
        preview.setOnDismissListener {
            releaseDisplay()
            if (dialog === preview) dialog = null
        }
        preview.setOnShowListener {
            preview.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (virtualDisplay != null) return@setOnClickListener
                val surface = surfaceView.holder.surface
                if (!surface.isValid) {
                    status.text = "Preview surface is not ready. Try again."
                    return@setOnClickListener
                }
                try {
                    val manager = activity.getSystemService(DisplayManager::class.java)
                    val display = manager.createVirtualDisplay(
                        "SEAT compatibility test",
                        800, 480, activity.resources.displayMetrics.densityDpi, surface,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
                    )
                    if (display == null) {
                        status.text = "Android could not create a virtual display."
                        return@setOnClickListener
                    }
                    virtualDisplay = display
                    val displayId = display.display.displayId
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        !activity.getSystemService(ActivityManager::class.java)
                            .isActivityStartAllowedOnDisplay(activity, displayId, launchIntent)
                    ) {
                        status.text = "Android denied launching $label on this virtual display. Take a photo of this result."
                        releaseDisplay()
                        return@setOnClickListener
                    }
                    activity.startActivity(
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle()
                    )
                    status.text = "Launch requested. Is $label visible below? The preview is view-only and may remain black. Take a photo of the result."
                    preview.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                } catch (error: SecurityException) {
                    Log.w("AeroDrive", "Virtual display test denied", error)
                    status.text = "Android denied the virtual display test. Take a photo of this result."
                    releaseDisplay()
                } catch (error: ActivityNotFoundException) {
                    Log.w("AeroDrive", "Virtual display test app unavailable", error)
                    status.text = "$label could not be launched."
                    releaseDisplay()
                } catch (error: IllegalArgumentException) {
                    Log.w("AeroDrive", "Virtual display test rejected", error)
                    status.text = "Android rejected the virtual display parameters."
                    releaseDisplay()
                } catch (error: IllegalStateException) {
                    Log.w("AeroDrive", "Virtual display test unavailable", error)
                    status.text = "The virtual display is unavailable."
                    releaseDisplay()
                }
            }
        }
        dialog = preview
        preview.show()
    }
}
