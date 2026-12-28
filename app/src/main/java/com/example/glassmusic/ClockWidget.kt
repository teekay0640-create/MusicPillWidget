package com.example.glassmusic

import android.app.PendingIntent
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.widget.RemoteViews

class ClockWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val color = Colors.wallpaper(context)
        val ink = Colors.ink(color)

        for (id in ids) {
            val options = manager.getAppWidgetOptions(id)
            val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300)
                .coerceIn(150, 700)
            val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 150)
                .coerceIn(80, 500)
            val glass = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Colors.tile(color, 36f).apply { setBounds(1, 1, w - 1, h - 1) }.draw(Canvas(glass))

            val views = RemoteViews(context.packageName, R.layout.widget_clock)
            views.setImageViewBitmap(R.id.glass, glass)
            views.setTextColor(R.id.date, ink)
            views.setTextColor(R.id.time, ink)
            views.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(
                context, 2, Intent(AlarmClock.ACTION_SHOW_ALARMS),
                PendingIntent.FLAG_IMMUTABLE))
            manager.updateAppWidget(id, views)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, options: Bundle
    ) = onUpdate(context, manager, intArrayOf(id))
}
