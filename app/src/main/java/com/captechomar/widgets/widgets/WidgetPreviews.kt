package com.captechomar.widgets.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.widget.RemoteViews
import com.captechomar.widgets.R

/**
 * The picture the launcher shows when you pick a widget to add. On Android 15 and later the app can hand the launcher
 * a picture of the real widget: it is drawn by the widget's own renderer with the colours of the wallpaper and the
 * current light or dark mode, so the preview matches what ends up on the home screen. Older versions (and launchers
 * that ignore generated previews) use the drawables named by `android:previewImage` in the provider files, which are
 * tinted from the system colours too.
 *
 * The system limits how often previews can be set, so they are only set again when the colours or the mode change.
 */
object WidgetPreviews {
    private const val PREFS = "widget_previews"
    private const val VERSION = 1

    /** Size of the default placement of each widget, in dp. */
    private fun sizeDp(kind: WidgetKind): Pair<Float, Float> = when (kind) {
        SavingsKind, WeatherKind -> 250f to 110f
        DrawingKind -> 110f to 110f
        else -> 250f to 56f
    }

    fun refresh(context: Context) {
        if (Build.VERSION.SDK_INT < 35) return
        val app = context.applicationContext
        val accent = app.getColor(android.R.color.system_accent1_500)
        val key = "$VERSION/${Palettes.isDark(app)}/$accent"
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString("key", null) == key) return
        Thread {
            val awm = AppWidgetManager.getInstance(app)
            var allSet = true
            for (kind in WidgetKinds.all) {
                try {
                    val (w, h) = sizeDp(kind)
                    val (wPx, hPx) = WidgetUpdater.bitmapSize(app, w, h)
                    val views = RemoteViews(app.packageName, kind.layoutRes)
                    views.setImageViewBitmap(R.id.widget_image, kind.render(app, kind.defaultConfig, wPx, hPx))
                    val set = awm.setWidgetPreview(
                        ComponentName(app, kind.providerClass), AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, views,
                    )
                    if (!set) allSet = false
                } catch (_: Throwable) {
                    allSet = false
                }
            }
            // when the system refused (rate limit) or a widget failed, try again next time the app is opened
            if (allSet) prefs.edit().putString("key", key).apply()
        }.start()
    }
}
