package com.example.glassmusic

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.widget.RemoteViews

class MusicWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val service = MusicListenerService.instance
        if (service != null) {
            service.refresh()
        } else {
            render(context, null)
            try {
                NotificationListenerService.requestRebind(
                    ComponentName(context, MusicListenerService::class.java))
            } catch (_: Exception) { }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            PLAY, NEXT, PREV -> MusicListenerService.instance?.control(intent.action!!)
        }
    }

    companion object {
        const val PLAY = "com.example.glassmusic.PLAY"
        const val NEXT = "com.example.glassmusic.NEXT"
        const val PREV = "com.example.glassmusic.PREV"

        fun render(context: Context, c: MediaController?) {
            val views = RemoteViews(context.packageName, R.layout.widget_music)
            val meta = c?.metadata

            views.setTextViewText(R.id.title,
                meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                    ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                    ?: "Nothing playing")
            views.setTextViewText(R.id.artist,
                meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                    ?: "Tap to open")

            val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            if (art != null) views.setImageViewBitmap(R.id.art, rounded(art))
            else views.setImageViewResource(R.id.art, R.drawable.ic_note)

            val playing = c?.playbackState?.state == PlaybackState.STATE_PLAYING
            views.setImageViewResource(R.id.play,
                if (playing) R.drawable.ic_pause else R.drawable.ic_play)
            views.setProgressBar(R.id.progress, 1000, progress(c), false)

            views.setOnClickPendingIntent(R.id.play, action(context, PLAY))
            views.setOnClickPendingIntent(R.id.next, action(context, NEXT))
            views.setOnClickPendingIntent(R.id.prev, action(context, PREV))
            views.setOnClickPendingIntent(R.id.root, openApp(context, c))

            AppWidgetManager.getInstance(context).updateAppWidget(
                ComponentName(context, MusicWidget::class.java), views)
        }

        fun updateProgress(context: Context, c: MediaController) {
            val views = RemoteViews(context.packageName, R.layout.widget_music)
            views.setProgressBar(R.id.progress, 1000, progress(c), false)
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MusicWidget::class.java))
            manager.partiallyUpdateAppWidget(ids, views)
        }

        private fun progress(c: MediaController?): Int {
            val state = c?.playbackState ?: return 0
            val duration = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
            if (duration <= 0) return 0
            var pos = state.position
            if (state.state == PlaybackState.STATE_PLAYING) {
                val elapsed = SystemClock.elapsedRealtime() - state.lastPositionUpdateTime
                pos += (elapsed * state.playbackSpeed).toLong()
            }
            return (pos * 1000 / duration).toInt().coerceIn(0, 1000)
        }

        private fun rounded(src: Bitmap): Bitmap {
            val size = 160
            val side = minOf(src.width, src.height)
            val square = Bitmap.createBitmap(
                src, (src.width - side) / 2, (src.height - side) / 2, side, side)
            val scaled = Bitmap.createScaledBitmap(square, size, size, true)
                .copy(Bitmap.Config.ARGB_8888, false)
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            Canvas(out).drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), 40f, 40f, paint)
            return out
        }

        private fun action(context: Context, name: String): PendingIntent =
            PendingIntent.getBroadcast(
                context, 0,
                Intent(context, MusicWidget::class.java).setAction(name),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        private fun openApp(context: Context, c: MediaController?): PendingIntent {
            c?.sessionActivity?.let { return it }
            val intent = c?.let {
                context.packageManager.getLaunchIntentForPackage(it.packageName)
            } ?: Intent(context, MainActivity::class.java)
            return PendingIntent.getActivity(
                context, 1, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
    }
}
