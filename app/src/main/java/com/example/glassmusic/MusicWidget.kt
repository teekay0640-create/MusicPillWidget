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

class SquareWidget : MusicWidget()

open class MusicWidget : AppWidgetProvider() {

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
        val name = intent.action ?: return
        if (name == PLAY || name == NEXT || name == PREV || name.startsWith(SEEK)) {
            MusicListenerService.instance?.control(name)
        }
    }

    companion object {
        const val PLAY = "com.example.glassmusic.PLAY"
        const val NEXT = "com.example.glassmusic.NEXT"
        const val PREV = "com.example.glassmusic.PREV"
        const val SEEK = "com.example.glassmusic.SEEK"

        private val seekIds = intArrayOf(
            R.id.seek0, R.id.seek1, R.id.seek2, R.id.seek3, R.id.seek4,
            R.id.seek5, R.id.seek6, R.id.seek7, R.id.seek8, R.id.seek9)

        fun render(context: Context, c: MediaController?) {
            val meta = c?.metadata
            val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            val tint = Colors.from(art)
            draw(context, c, MusicWidget::class.java, R.layout.widget_music,
                Colors.glassBitmap(tint, 640, 360), art, tint)
            draw(context, c, SquareWidget::class.java, R.layout.widget_square,
                Colors.glassBitmap(tint, 440, 440), art, tint)
        }

        private fun draw(context: Context, c: MediaController?, type: Class<*>,
                         layout: Int, glass: Bitmap, art: Bitmap?, tint: Int) {
            val views = RemoteViews(context.packageName, layout)
            val meta = c?.metadata
            views.setImageViewBitmap(R.id.glass, glass)
            views.setTextViewText(R.id.title,
                meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Nothing playing")
            views.setTextViewText(R.id.artist,
                meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "Tap to open")
            if (art != null) views.setImageViewBitmap(R.id.art, rounded(art))
            else views.setImageViewResource(R.id.art, R.drawable.app_logo)

            val playing = c?.playbackState?.state == PlaybackState.STATE_PLAYING
            views.setImageViewResource(R.id.play,
                if (playing) R.drawable.ic_pause else R.drawable.ic_play)
            if (type == MusicWidget::class.java) {
                setTimeline(views, c)
                seekIds.forEachIndexed { i, id ->
                    views.setOnClickPendingIntent(id, action(context, SEEK + i))
                }
            }
            views.setOnClickPendingIntent(R.id.play, action(context, PLAY))
            views.setOnClickPendingIntent(R.id.next, action(context, NEXT))
            views.setOnClickPendingIntent(R.id.prev, action(context, PREV))
            views.setOnClickPendingIntent(R.id.root, openApp(context, c))
            AppWidgetManager.getInstance(context)
                .updateAppWidget(ComponentName(context, type), views)
        }

        fun updateProgress(context: Context, c: MediaController) {
            val views = RemoteViews(context.packageName, R.layout.widget_music)
            setTimeline(views, c)
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, MusicWidget::class.java))
            manager.partiallyUpdateAppWidget(ids, views)
        }

        private fun setTimeline(views: RemoteViews, c: MediaController?) {
            val state = c?.playbackState
            val duration = c?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
            var pos = state?.position ?: 0L
            if (state?.state == PlaybackState.STATE_PLAYING) {
                val passed = SystemClock.elapsedRealtime() - state.lastPositionUpdateTime
                pos += (passed * state.playbackSpeed).toLong()
            }
            pos = pos.coerceIn(0L, maxOf(duration, 0L))
            val bar = if (duration > 0) (pos * 1000 / duration).toInt() else 0
            views.setProgressBar(R.id.progress, 1000, bar, false)
            views.setTextViewText(R.id.elapsed, time(pos))
            views.setTextViewText(R.id.remaining, "-" + time(maxOf(duration - pos, 0L)))
        }

        private fun time(ms: Long) =
            "${ms / 60000}:${(ms / 1000 % 60).toString().padStart(2, '0')}"

        private fun rounded(src: Bitmap): Bitmap {
            val size = 240
            val side = minOf(src.width, src.height)
            val square = Bitmap.createBitmap(
                src, (src.width - side) / 2, (src.height - side) / 2, side, side)
            val scaled = Bitmap.createScaledBitmap(square, size, size, true)
                .copy(Bitmap.Config.ARGB_8888, false)
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            Canvas(out).drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), 36f, 36f, paint)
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
