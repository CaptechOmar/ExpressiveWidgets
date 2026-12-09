package com.captechomar.widgets.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import com.captechomar.widgets.R
import com.captechomar.widgets.data.WidgetConfig
import com.captechomar.widgets.data.WidgetPrefs
import java.util.Calendar

object CounterKind : WidgetKind {
    override val providerClass: Class<*> = CounterWidgetProvider::class.java
    override val iconRes = R.drawable.kind_counter
    override val title = "Counter"
    override val description = "Count down to a date, or up from one, in days, months or a live timer."
    override val layoutRes = R.layout.widget_counter
    override val defaultConfig = WidgetConfig(roundness = 1f)

    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        CounterRenderer.render(context, cfg, widthPx, heightPx)

    /** On the home screen a running timer is a ticking text over the picture, so the picture leaves it out. */
    override fun renderWidget(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        CounterRenderer.render(context, cfg, widthPx, heightPx, live = true)

    override fun bindClicks(
        context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float,
    ) {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        // tapping the card opens its settings
        val settings = Intent(context, com.captechomar.widgets.ui.WidgetConfigActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, widgetId * 10 + 1, settings, flags))

        // a resize applies this update to the widget already on screen, so what was added before must go first
        views.removeAllViews(R.id.overlay)
        val placer = WidgetPlacer(context, widthDp, heightDp)
        val pad = SavingsRenderer.PAD * heightDp
        val slot = RectF(pad, heightDp * CounterRenderer.VALUE_TOP, widthDp - pad, heightDp * CounterRenderer.VALUE_BOTTOM)

        // the running timer: a Chronometer ticks by itself, without the app waking up every second
        val timer = CounterRenderer.liveTimer(cfg.counter)
        if (timer != null) {
            val chrono = RemoteViews(context.packageName, R.layout.widget_counter_timer)
            val label = "${timer.days}d %s"
            // shrink the text when the widest time of the day would not fit the card
            val size = heightDp * CounterRenderer.VALUE_SIZE
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            paint.textSize = size
            val widest = paint.measureText("${timer.days}d 23:59:59")
            val room = widthDp - 2 * pad
            val fitted = if (widest > room && widest > 0f) size * room / widest else size
            chrono.setTextViewTextSize(R.id.counter_timer, TypedValue.COMPLEX_UNIT_DIP, fitted)
            chrono.setTextColor(R.id.counter_timer, CounterRenderer.colors(context, cfg, widthDp, heightDp).content)
            val base = SystemClock.elapsedRealtime() + if (timer.countDown) timer.remainderMs else -timer.remainderMs
            chrono.setChronometerCountDown(R.id.counter_timer, timer.countDown)
            chrono.setChronometer(R.id.counter_timer, base, label, true)
            placer.place(views, R.id.overlay, slot, chrono)
        }

        // tapping the value switches to the next display format
        val button = RemoteViews(context.packageName, R.layout.widget_hit_button)
        button.setInt(R.id.hit_button, "setBackgroundResource", R.drawable.widget_press_round)
        button.setContentDescription(R.id.hit_button, context.getString(R.string.counter_switch_format))
        val cycle = Intent(context, CounterWidgetProvider::class.java)
            .setAction(CounterWidgetProvider.ACTION_CYCLE_FORMAT)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        button.setOnClickPendingIntent(R.id.hit_button, PendingIntent.getBroadcast(context, widgetId * 10 + 3, cycle, flags))
        placer.place(views, R.id.overlay, slot, button)
    }
}

class CounterWidgetProvider : BaseWidgetProvider(CounterKind) {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        scheduleDayChange(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_CYCLE_FORMAT -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (id != AppWidgetManager.INVALID_APPWIDGET_ID) cycleFormat(context, id)
            }
            // the days are drawn into the picture (and the timer text carries them), so redraw once the day changes
            ACTION_DAY_TICK -> {
                WidgetUpdater.updateKind(context, CounterKind)
                scheduleDayChange(context)
            }
        }
    }

    override fun onDisabled(context: Context) {
        val app = context.applicationContext
        (app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(dayChange(app))
    }

    companion object {
        const val ACTION_CYCLE_FORMAT = "com.captechomar.widgets.COUNTER_CYCLE_FORMAT"
        private const val ACTION_DAY_TICK = "com.captechomar.widgets.COUNTER_DAY_TICK"

        /** Moves the widget to its next display format and keeps it, so the settings show the one it ended on. */
        private fun cycleFormat(context: Context, widgetId: Int) {
            val app = context.applicationContext
            val cfg = WidgetPrefs.load(app, widgetId, CounterKind.defaultConfig)
            WidgetPrefs.save(app, widgetId, cfg.copy(counter = cfg.counter.copy(format = cfg.counter.format.next())))
            WidgetUpdater.update(app, CounterKind, widgetId)
        }

        private fun dayChange(app: Context): PendingIntent = PendingIntent.getBroadcast(
            app, 79,
            Intent(app, CounterWidgetProvider::class.java).setAction(ACTION_DAY_TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        /** Asks for a redraw just after midnight. */
        fun scheduleDayChange(context: Context) {
            val app = context.applicationContext
            val alarms = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val midnight = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 1)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            alarms.setAndAllowWhileIdle(AlarmManager.RTC, midnight, dayChange(app))
        }

        /** Keeps the midnight alarm alive (the fallback refresh calls this), but only while a counter exists. */
        fun ensureScheduled(context: Context) {
            val app = context.applicationContext
            val ids = AppWidgetManager.getInstance(app).getAppWidgetIds(ComponentName(app, CounterWidgetProvider::class.java))
            if (ids.isNotEmpty()) scheduleDayChange(app)
        }
    }
}
