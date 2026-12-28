package com.example.glassmusic

import android.content.*
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService

class MusicListenerService : NotificationListenerService() {

    private val handler = Handler(Looper.getMainLooper())
    private var controllers: List<MediaController> = emptyList()
    private var current: MediaController? = null

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
        override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
        override fun onSessionDestroyed() = refresh()
        override fun onAudioInfoChanged(info: MediaController.PlaybackInfo) = refresh()
    }

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { setControllers(it) }

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (current?.playbackState?.state == PlaybackState.STATE_PLAYING &&
                Settings.canDrawOverlays(context)) {
                startActivity(Intent(context, LockActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            val c = current ?: return
            if (c.playbackState?.state != PlaybackState.STATE_PLAYING) return
            if (getSystemService(android.os.PowerManager::class.java).isInteractive)
                MusicWidget.updateProgress(this@MusicListenerService, c)
            handler.postDelayed(this, 500)
        }
    }

    override fun onListenerConnected() {
        instance = this
        val manager = getSystemService(MediaSessionManager::class.java)
        val me = ComponentName(this, MusicListenerService::class.java)
        manager.addOnActiveSessionsChangedListener(sessionsListener, me, handler)
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
        setControllers(manager.getActiveSessions(me))
    }

    override fun onListenerDisconnected() {
        getSystemService(MediaSessionManager::class.java)
            .removeOnActiveSessionsChangedListener(sessionsListener)
        try { unregisterReceiver(screenOff) } catch (_: IllegalArgumentException) { }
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
        when {
            action == MusicWidget.SHUFFLE -> custom(c, "shuffle")
            action == MusicWidget.REPEAT -> custom(c, "repeat")
            action == MusicWidget.VOL_UP -> c.adjustVolume(android.media.AudioManager.ADJUST_RAISE, 0)
            action == MusicWidget.VOL_DOWN -> c.adjustVolume(android.media.AudioManager.ADJUST_LOWER, 0)
            action == MusicWidget.NEXT -> controls.skipToNext()
            action == MusicWidget.PREV -> controls.skipToPrevious()
            action == MusicWidget.PLAY ->
                if (c.playbackState?.state == PlaybackState.STATE_PLAYING) controls.pause()
                else controls.play()
            action.startsWith(MusicWidget.SEEK) -> {
                val part = action.removePrefix(MusicWidget.SEEK).toIntOrNull() ?: return
                val duration = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
                if (duration > 0) controls.seekTo(duration * part / 10)
            }
        }
    }

    private fun custom(c: MediaController, word: String) {
        val a = c.playbackState?.customActions?.firstOrNull {
            "${it.action} ${it.name}".contains(word, true)
        } ?: return
        c.transportControls.sendCustomAction(a.action, a.extras)
    }

    companion object {
        var instance: MusicListenerService? = null
    }
}
