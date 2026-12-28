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

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, options: android.os.Bundle
    ) = onUpdate(context, manager, intArrayOf(id))

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val name = intent.action ?: return
        if (name.startsWith("com.example.glassmusic.")) {
            MusicListenerService.instance?.control(name)
        }
    }

    companion object {
        const val PLAY = "com.example.glassmusic.PLAY"
        const val NEXT = "com.example.glassmusic.NEXT"
        const val PREV = "com.example.glassmusic.PREV"
        const val SEEK = "com.example.glassmusic.SEEK"

        const val SHUFFLE = "com.example.glassmusic.SHUFFLE"
        const val REPEAT = "com.example.glassmusic.REPEAT"
        const val VOL_UP = "com.example.glassmusic.VOL_UP"
        const val VOL_DOWN = "com.example.glassmusic.VOL_DOWN"

        private val kinds = listOf(
            MusicWidget::class.java to R.layout.widget_music,
            SquareWidget::class.java to R.layout.widget_square)

        fun render(context: Context, c: MediaController?) {
            val manager = AppWidgetManager.getInstance(context)
            val meta = c?.metadata
            val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            val state = c?.playbackState
            for ((type, layout) in kinds) {
                for (id in manager.getAppWidgetIds(ComponentName(context, type))) {
                    val options = manager.getAppWidgetOptions(id)
                    val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300)
                        .coerceIn(150, 700)
                    val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 300)
                        .coerceIn(150, 800)
                    val views = RemoteViews(context.packageName, layout)
                    views.setImageViewBitmap(R.id.glass,
                        if (type == SquareWidget::class.java) card(art, w, h)
                        else Colors.glassBitmap(Colors.from(art), w, h))
                    setNames(views, c)
                    if (art != null) views.setImageViewBitmap(R.id.art, rounded(art))
                    else views.setImageViewResource(R.id.art, R.drawable.app_logo)
                    views.setImageViewResource(R.id.play,
                        if (state?.state == PlaybackState.STATE_PLAYING) R.drawable.ic_pause
                        else R.drawable.ic_play)
                    setTimeline(views, c)
                    views.setOnClickPendingIntent(R.id.play, action(context, PLAY))
                    views.setOnClickPendingIntent(R.id.next, action(context, NEXT))
                    views.setOnClickPendingIntent(R.id.prev, action(context, PREV))
                    for ((view, word, name) in listOf(
                        Triple(R.id.shuffle, "shuffle", SHUFFLE),
                        Triple(R.id.repeat, "repeat", REPEAT))) {
                        val has = state?.customActions?.any {
                            "${it.action} ${it.name}".contains(word, true) } == true
                        views.setViewVisibility(view,
                            if (has) android.view.View.VISIBLE else android.view.View.INVISIBLE)
                        views.setOnClickPendingIntent(view, action(context, name))
                    }
                    c?.playbackInfo?.let {
                        views.setProgressBar(R.id.volume, it.maxVolume, it.currentVolume, false)
                    }
                    views.setOnClickPendingIntent(R.id.voldown, action(context, VOL_DOWN))
                    views.setOnClickPendingIntent(R.id.volup, action(context, VOL_UP))
                    views.setOnClickPendingIntent(R.id.root, openApp(context, c))
                    manager.updateAppWidget(id, views)
                }
            }
        }

        // Frosted card made from the blurred cover
        private fun card(art: Bitmap?, w: Int, h: Int): Bitmap {
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val box = RectF(1f, 1f, w - 1f, h - 1f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            if (art != null) {
                val tiny = Bitmap.createScaledBitmap(art, 10, 10, true)
                val soft = Bitmap.createScaledBitmap(tiny, 80, 80, true)
                paint.shader = BitmapShader(soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                    .apply { setLocalMatrix(Matrix().apply { setScale(w / 80f, h / 80f) }) }
                canvas.drawRoundRect(box, 36f, 36f, paint)
                paint.shader = null
            }
            paint.color = Colors.alpha(Colors.from(art), if (art == null) 230 else 150)
            canvas.drawRoundRect(box, 36f, 36f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = 0x66FFFFFF
            canvas.drawRoundRect(box, 36f, 36f, paint)
            return out
        }

        fun updateProgress(context: Context, c: MediaController) {
            val manager = AppWidgetManager.getInstance(context)
            for ((type, layout) in kinds) {
                val views = RemoteViews(context.packageName, layout)
                setTimeline(views, c)
                setNames(views, c)
                manager.partiallyUpdateAppWidget(
                    manager.getAppWidgetIds(ComponentName(context, type)), views)
            }
        }

        // Widgets cannot animate text, so long names step along one letter at a time
        private fun scroll(text: String): String {
            val shown = 24
            if (text.length <= shown) return text
            val loop = "$text     "
            val step = (SystemClock.elapsedRealtime() / 500 % (loop.length + 4)).toInt()
            val from = maxOf(step - 4, 0) % loop.length
            return (loop + loop).substring(from, from + shown)
        }

        private fun setNames(views: RemoteViews, c: MediaController?) {
            val meta = c?.metadata
            views.setTextViewText(R.id.title,
                scroll(meta?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Nothing playing"))
            views.setTextViewText(R.id.artist,
                scroll(meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "Tap to open"))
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
            val size = 400
            val side = minOf(src.width, src.height)
            val square = Bitmap.createBitmap(
                src, (src.width - side) / 2, (src.height - side) / 2, side, side)
            val scaled = Bitmap.createScaledBitmap(square, size, size, true)
                .copy(Bitmap.Config.ARGB_8888, false)
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            Canvas(out).drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), 56f, 56f, paint)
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
