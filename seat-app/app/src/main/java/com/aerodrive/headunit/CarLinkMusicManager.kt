package com.aerodrive.headunit

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.util.Base64
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import org.json.JSONObject
import java.io.ByteArrayOutputStream

class CarLinkNotificationListener : NotificationListenerService() {
    companion object {
        var onConnected: (() -> Unit)? = null
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        onConnected?.invoke()
    }
}

class CarLinkMusicManager(
    private val context: Context,
    private val onUpdate: (String) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val listenerComponent = ComponentName(context, CarLinkNotificationListener::class.java)
    private val packages = setOf("com.syu.carlink", "com.carlink.app")
    private var controllers = emptyList<MediaController>()
    private var listening = false
    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { updateControllers(it.orEmpty()) }
    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() = refresh()
    }

    var snapshot: String = JSONObject().put("status", "permission").toString()
        private set

    fun start() {
        stop()
        CarLinkNotificationListener.onConnected = { start() }
        if (!NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)) {
            setStatus("permission")
            return
        }
        try {
            manager.addOnActiveSessionsChangedListener(sessionListener, listenerComponent, handler)
            listening = true
            updateControllers(manager.getActiveSessions(listenerComponent))
        } catch (error: SecurityException) {
            Log.w("AeroDrive", "CarLink media access unavailable", error)
            clearSubscriptions()
            setStatus("permission")
        }
    }

    fun stop() {
        CarLinkNotificationListener.onConnected = null
        clearSubscriptions()
    }

    private fun clearSubscriptions() {
        if (listening) manager.removeOnActiveSessionsChangedListener(sessionListener)
        listening = false
        controllers.forEach { it.unregisterCallback(controllerCallback) }
        controllers = emptyList()
    }

    private fun refresh() {
        if (!listening) return
        try {
            updateControllers(manager.getActiveSessions(listenerComponent))
        } catch (error: SecurityException) {
            Log.w("AeroDrive", "CarLink media access revoked", error)
            clearSubscriptions()
            setStatus("permission")
        }
    }

    private fun updateControllers(sessions: List<MediaController>) {
        if (!listening) return
        controllers.forEach { it.unregisterCallback(controllerCallback) }
        controllers = sessions.filter { it.packageName in packages }
        controllers.forEach { it.registerCallback(controllerCallback, handler) }
        publish()
    }

    private fun setStatus(status: String) {
        snapshot = JSONObject().put("status", status).toString()
        onUpdate(snapshot)
    }

    private fun publish() {
        val controller = controllers.maxByOrNull {
            (if (it.playbackState?.state == PlaybackState.STATE_PLAYING) 2 else 0) +
                (if (it.metadata != null) 1 else 0)
        }
        if (controller == null) {
            setStatus("no_session")
            return
        }
        val metadata = controller.metadata
        if (metadata == null) {
            setStatus("no_metadata")
            return
        }
        val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().take(250)
        val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty().take(250)
        val album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty().take(250)
        if (title.isBlank() && artist.isBlank() && album.isBlank()) {
            setStatus("no_metadata")
            return
        }
        val bitmap = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val art = bitmap?.let {
            val scale = minOf(1f, 128f / maxOf(it.width, it.height))
            val scaled = if (scale < 1f) Bitmap.createScaledBitmap(
                it, maxOf(1, (it.width * scale).toInt()), maxOf(1, (it.height * scale).toInt()), true
            ) else it
            val bytes = ByteArrayOutputStream()
            val encoded = if (scaled.compress(Bitmap.CompressFormat.PNG, 100, bytes)) {
                "data:image/png;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
            } else null
            if (scaled !== it) scaled.recycle()
            encoded
        }
        snapshot = JSONObject().put("status", "ready").put("title", title).put("artist", artist)
            .put("album", album).put("art", art ?: JSONObject.NULL).toString()
        onUpdate(snapshot)
    }
}
