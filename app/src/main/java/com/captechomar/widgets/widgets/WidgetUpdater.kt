package com.captechomar.widgets.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.widget.RemoteViews
import com.captechomar.widgets.R
import com.captechomar.widgets.data.WidgetPrefs
import kotlin.math.max
import kotlin.math.min

object WidgetUpdater {

    fun updateAll(context: Context) {
        WidgetKinds.all.forEach { updateKind(context, it) }
    }

    fun updateKind(context: Context, kind: WidgetKind) {
        val app = context.applicationContext
        val awm = AppWidgetManager.getInstance(app)
        for (id in awm.getAppWidgetIds(ComponentName(app, kind.providerClass))) {
            update(app, awm, kind, id)
        }
        // the watch and earbuds widgets show battery levels too
        if (kind === BatteryKind) WidgetKinds.extra.forEach { if (it !is MusicTilesKind && it !is WeatherTilesKind) updateKind(app, it) }
        // the other music layouts show the same track
        if (kind === MusicKind) WidgetKinds.musicTiles.forEach { updateKind(app, it) }
        // and the other weather layouts the same forecast
        if (kind === WeatherKind) WidgetKinds.weatherTiles.forEach { updateKind(app, it) }
    }

    fun update(context: Context, kind: WidgetKind, widgetId: Int) {
        val app = context.applicationContext
        update(app, AppWidgetManager.getInstance(app), kind, widgetId)
    }

    private fun update(context: Context, awm: AppWidgetManager, kind: WidgetKind, widgetId: Int) {
        // If the system refuses a picture (too big for the launcher), a smaller one is tried: a refused update leaves the
        // old picture on the home screen for good, which looks like a widget that is stuck.
        var error: Throwable? = null
        for (scale in floatArrayOf(1f, 0.6f, 0.35f)) {
            try {
                val size = sizeOf(context, awm, widgetId)
                val cfg = WidgetPrefs.load(context, widgetId, kind.defaultConfig)
                val bitmap = kind.renderWidget(context, cfg, (size.wPx * scale).toInt().coerceAtLeast(1), (size.hPx * scale).toInt().coerceAtLeast(1))
                val views = RemoteViews(context.packageName, kind.layoutRes)
                views.setImageViewBitmap(R.id.widget_image, bitmap)
                kind.bindClicks(context, views, widgetId, cfg, size.wDp, size.hDp)
                awm.updateAppWidget(widgetId, views)
                return
            } catch (t: Throwable) {
                error = t
            }
        }
        // never let one widget crash the receiver
        error?.let { com.captechomar.widgets.music.MusicDiag.error(context, "${kind.title} widget", it) }
    }

    /** The size in pixels of the picture drawn for a placed widget. */
    fun pixelSize(context: Context, widgetId: Int): Pair<Int, Int> {
        val s = sizeOf(context, AppWidgetManager.getInstance(context.applicationContext), widgetId)
        return s.wPx to s.hPx
    }

    /** Height divided by width of a placed widget. */
    fun aspect(context: Context, widgetId: Int): Float {
        val s = sizeOf(context, AppWidgetManager.getInstance(context.applicationContext), widgetId)
        return (s.hDp / s.wDp).coerceIn(0.3f, 2f)
    }

    /**
     * Bitmap size in pixels for a widget of the given size in dp. The launcher that shows the widget can run at a
     * different density from this app (tablets in particular), so the app's own density can't be trusted to give a
     * sharp picture: draw at no less than 3 pixels per dp and let the ImageView scale it down. Capped to keep the
     * bitmap well under RemoteViews' memory limit.
     */
    fun bitmapSize(context: Context, wDp: Float, hDp: Float): Pair<Int, Int> {
        val perDp = max(context.resources.displayMetrics.density, 3f)
        var w = max(wDp * perDp, 100f)
        var h = max(hDp * perDp, 40f)
        val scale = min(1f, 1600f / w)
        w *= scale
        h *= scale
        return w.toInt() to h.toInt()
    }

    private class Size(val wPx: Int, val hPx: Int, val wDp: Float, val hDp: Float)

    /** Widget size, with the bitmap size scaled down so it stays well under RemoteViews' memory limit. */
    private fun sizeOf(context: Context, awm: AppWidgetManager, widgetId: Int): Size {
        val o = awm.getAppWidgetOptions(widgetId)
        val landscape = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val wDp = if (landscape) o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 250)
        else o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
        val hDp = if (landscape) o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 56)
        else o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 56)
        val (w, h) = bitmapSize(context, wDp.toFloat(), hDp.toFloat())
        return Size(w, h, wDp.toFloat(), hDp.toFloat())
    }
}
