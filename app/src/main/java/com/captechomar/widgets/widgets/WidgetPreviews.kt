package com.captechomar.widgets.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build

/**
 * The picture the launcher shows when you pick a widget to add is the simplified drawing named by
 * `android:previewImage` in each provider file (tinted from the system colours, with a light and a dark version),
 * on every Android version. Android 15 and later let an app set a picture of the real widget instead, and that one
 * wins over the drawing, so an earlier version of the app that set them left them behind: they are removed once.
 */
object WidgetPreviews {
    private const val PREFS = "widget_previews"
    private const val CLEARED = "generated_cleared"

    fun clearGenerated(context: Context) {
        if (Build.VERSION.SDK_INT < 35) return
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(CLEARED, false)) return
        try {
            val awm = AppWidgetManager.getInstance(app)
            for (kind in WidgetKinds.all + WidgetKinds.extra) {
                awm.removeWidgetPreview(ComponentName(app, kind.providerClass), AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
            }
            prefs.edit().putBoolean(CLEARED, true).apply()
        } catch (_: Throwable) {
            // try again next time the app is opened
        }
    }
}
