package com.example.glassmusic

import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService

class MusicListenerService : NotificationListenerService() {

    private val handler = Handler(Looper.getMainLooper())
    private var controllers: List<MediaController> = emptyList()
    private var current: MediaController? = null

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
        override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
        override fun onSessionDestroyed() = refresh()
    }

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { setControllers(it) }

    private val ticker = object : Runnable {
        override fun run() {
            val c = current ?: return
            if (c.playbackState?.state != PlaybackState.STATE_PLAYING) return
            MusicWidget.updateProgress(this@MusicListenerService, c)
            handler.postDelayed(this, 1000)
        }
    }

    override fun onListenerConnected() {
        instance = this
        val manager = getSystemService(MediaSessionManager::class.java)
        val me = ComponentName(this, MusicListenerService::class.java)
        manager.addOnActiveSessionsChangedListener(sessionsListener, me, handler)
        setControllers(manager.getActiveSessions(me))
    }

    override fun onListenerDisconnected() {
        getSystemService(MediaSessionManager::class.java)
            .removeOnActiveSessionsChangedListener(sessionsListener)
        setControllers(emptyList())
        instance = null
    }

    private fun setControllers(list: List<MediaController>?) {
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = list ?: emptyList()
        controllers.forEach { it.registerCallback(callback, handler) }
        refresh()
    }

    fun refresh() {
        current = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull { it.sessionToken == current?.sessionToken }
            ?: controllers.firstOrNull()
        MusicWidget.render(this, current)
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    fun control(action: String) {
        val c = current ?: return
        val controls = c.transportControls
        when (action) {
            MusicWidget.NEXT -> controls.skipToNext()
            MusicWidget.PREV -> controls.skipToPrevious()
            MusicWidget.PLAY ->
                if (c.playbackState?.state == PlaybackState.STATE_PLAYING) controls.pause()
                else controls.play()
        }
    }

    companion object {
        var instance: MusicListenerService? = null
    }
}
