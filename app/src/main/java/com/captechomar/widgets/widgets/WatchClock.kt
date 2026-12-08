package com.captechomar.widgets.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.PowerManager

/**
 * The time on the watch widget is drawn into its picture (a widget can't show a live clock in the app's own font),
 * so the picture is redrawn when the minute changes. One alarm at a time, only while a watch widget exists, and
 * nothing is redrawn while the screen is off.
 */
object WatchClock {
    const val ACTION_TICK = "com.captechomar.widgets.WATCH_MINUTE_TICK"
    private const val REQUEST = 78

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST,
        Intent(context, BatteryWatchWidgetProvider::class.java).setAction(ACTION_TICK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Asks for a redraw at the start of the next minute. */
    fun schedule(context: Context) {
        val app = context.applicationContext
        val alarms = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()
        val next = now - now % 60_000L + 60_000L + 300L
        // a short window: close to the minute without needing the exact-alarm permission
        alarms.setWindow(AlarmManager.RTC, next, 10_000L, pending(app))
    }

    fun cancel(context: Context) {
        val app = context.applicationContext
        (app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(app))
    }

    fun onTick(context: Context) {
        val app = context.applicationContext
        val ids = AppWidgetManager.getInstance(app).getAppWidgetIds(ComponentName(app, BatteryWatchWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val interactive = (app.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        if (interactive) WidgetUpdater.updateKind(app, BatteryWatchKind)
        schedule(app)
    }
}
