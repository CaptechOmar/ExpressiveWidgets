package com.captechomar.widgets.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.captechomar.widgets.data.WidgetConfig
import com.captechomar.widgets.data.WidgetPrefs

/** One shape of the music widget the picker page offers: the settings a new widget starts with. */
class MusicVariant(val id: String, val title: String, val description: String, val config: WidgetConfig)

object MusicVariants {
    private val base = MusicKind.defaultConfig

    val all: List<MusicVariant> = listOf(
        MusicVariant("rounded", "Rounded", "The classic bar with soft corners.", base),
        MusicVariant("pill", "Pill", "Fully round ends and a round album art.", base.copy(roundness = 1f, artRoundness = 1f)),
        MusicVariant("soft", "Soft square", "Gently rounded corners all around.", base.copy(roundness = 0.3f, artRoundness = 0.4f)),
        MusicVariant("square", "Square", "Sharp corners, like a strip of tiles.", base.copy(roundness = 0f, artRoundness = 0f)),
    )

    fun byId(id: String?): MusicVariant? = all.firstOrNull { it.id == id }

    const val ACTION_VARIANT_ADDED = "com.captechomar.widgets.MUSIC_VARIANT_ADDED"
    private const val EXTRA_VARIANT = "variant"

    /** Asks the launcher to put a music widget on the home screen; once it is there it gets the shape's settings. */
    fun requestAdd(context: Context, variant: MusicVariant) {
        val awm = AppWidgetManager.getInstance(context)
        if (!awm.isRequestPinAppWidgetSupported) {
            Toast.makeText(context, "Long-press your home screen, open Widgets and pick Warsha.", Toast.LENGTH_LONG).show()
            return
        }
        // the system adds the new widget's id to this intent, so it has to be mutable (and explicit)
        val callback = PendingIntent.getBroadcast(
            context, 5000 + all.indexOf(variant),
            Intent(context, MusicWidgetProvider::class.java).setAction(ACTION_VARIANT_ADDED).putExtra(EXTRA_VARIANT, variant.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        awm.requestPinAppWidget(ComponentName(context, MusicWidgetProvider::class.java), null, callback)
    }

    /** The launcher placed a widget asked for with [requestAdd]: give it the settings of the shape that was picked. */
    fun onAdded(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val variant = byId(intent.getStringExtra(EXTRA_VARIANT))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID || variant == null) return
        WidgetPrefs.save(context, id, variant.config)
        WidgetUpdater.update(context, MusicKind, id)
    }
}
