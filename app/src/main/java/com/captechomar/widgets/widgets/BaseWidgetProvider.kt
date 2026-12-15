package com.captechomar.widgets.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import com.captechomar.widgets.data.WidgetPrefs

abstract class BaseWidgetProvider(private val kind: WidgetKind) : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // the music widget depends on the media listener; reconnect it if the phone dropped it
        if (kind === MusicKind || kind is MusicTilesKind) com.captechomar.widgets.music.MediaAccess.requestRebind(context)
        appWidgetIds.forEach { WidgetUpdater.update(context, kind, it) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle,
    ) {
        WidgetUpdater.update(context, kind, appWidgetId)
    }

    override fun onReceive(context: Context, intent: android.content.Intent) {
        super.onReceive(context, intent)
        // a widget added from a shape picker page starts with the settings of the shape that was tapped
        if (intent.action == WidgetVariants.ACTION_VARIANT_ADDED) WidgetVariants.onAdded(context, kind, intent)
        // a folder added from the app starts with the apps that were picked first
        if (intent.action == FolderWidgets.ACTION_ADDED && kind is AppPickKind) FolderWidgets.onAdded(context, kind, intent)
    }

    override fun onEnabled(context: Context) {
        UpdateWorker.schedule(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetPrefs.delete(context, it) }
    }
}

class BatteryWidgetProvider : BaseWidgetProvider(BatteryKind)

class BatteryWatchWidgetProvider : BaseWidgetProvider(BatteryWatchKind) {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WatchClock.schedule(context)
    }

    override fun onReceive(context: Context, intent: android.content.Intent) {
        super.onReceive(context, intent)
        if (intent.action == WatchClock.ACTION_TICK) WatchClock.onTick(context)
    }

    override fun onDisabled(context: Context) {
        WatchClock.cancel(context)
    }
}

class BatteryBudsWidgetProvider : BaseWidgetProvider(BatteryBudsKind)

class MusicWidgetProvider : BaseWidgetProvider(MusicKind)

class MusicBlobWidgetProvider : BaseWidgetProvider(MusicBlobKind)

class MusicBandWidgetProvider : BaseWidgetProvider(MusicBandKind)

class MusicDuoWidgetProvider : BaseWidgetProvider(MusicDuoKind)

class MusicPlayerWidgetProvider : BaseWidgetProvider(MusicPlayerKind)

class MusicCardWidgetProvider : BaseWidgetProvider(MusicCardKind)

class MusicSlantWidgetProvider : BaseWidgetProvider(MusicSlantKind)

class MusicTallWidgetProvider : BaseWidgetProvider(MusicTallKind)

class MusicStackWidgetProvider : BaseWidgetProvider(MusicStackKind)

class WeatherPillWidgetProvider : BaseWidgetProvider(WeatherPillKind) {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WeatherRefresh.enqueue(context)
    }
}

class WeatherShapeWidgetProvider : BaseWidgetProvider(WeatherShapeKind) {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WeatherRefresh.enqueue(context)
    }
}

class WeatherCircleWidgetProvider : BaseWidgetProvider(WeatherCircleKind) {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WeatherRefresh.enqueue(context)
    }
}

class WeatherDetailsWidgetProvider : BaseWidgetProvider(WeatherDetailsKind) {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WeatherRefresh.enqueue(context)
    }
}

class SavingsWidgetProvider : BaseWidgetProvider(SavingsKind)

class ShortcutsWidgetProvider : BaseWidgetProvider(ShortcutsKind)

class DrawingWidgetProvider : BaseWidgetProvider(DrawingKind)

class NoteWidgetProvider : BaseWidgetProvider(NoteKind)

class WeatherWidgetProvider : BaseWidgetProvider(WeatherKind) {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WeatherRefresh.enqueue(context)
        scheduleDateChange(context)
    }

    override fun onReceive(context: Context, intent: android.content.Intent) {
        super.onReceive(context, intent)
        // the date is drawn into the bitmap, so redraw once the day changes
        if (intent.action == ACTION_REFRESH) {
            android.widget.Toast.makeText(context, "Updating weather…", android.widget.Toast.LENGTH_SHORT).show()
            WeatherRefresh.enqueue(context)
        }
        if (intent.action == ACTION_DATE_TICK) {
            WidgetUpdater.updateKind(context, WeatherKind)
            scheduleDateChange(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.captechomar.widgets.WEATHER_REFRESH"
        private const val ACTION_DATE_TICK = "com.captechomar.widgets.DATE_TICK"

        fun scheduleDateChange(context: Context) {
            val app = context.applicationContext
            val alarms = app.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
            val midnight = java.util.Calendar.getInstance().apply {
                add(java.util.Calendar.DAY_OF_YEAR, 1)
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 5)
            }.timeInMillis
            val pi = android.app.PendingIntent.getBroadcast(
                app, 77,
                android.content.Intent(app, WeatherWidgetProvider::class.java).setAction(ACTION_DATE_TICK),
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
            )
            alarms.setAndAllowWhileIdle(android.app.AlarmManager.RTC, midnight, pi)
        }
    }
}
