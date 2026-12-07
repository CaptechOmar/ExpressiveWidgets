package com.captechomar.widgets.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.captechomar.widgets.data.WidgetConfig
import com.captechomar.widgets.data.WidgetPrefs
import kotlin.math.ceil

/** One shape of a widget that its picker page offers: the settings a new widget starts with. */
class WidgetVariant(val id: String, val title: String, val description: String, val config: WidgetConfig)

/** The shapes each widget comes in. A widget with shapes gets a picker page behind its card on the Widgets tab. */
object WidgetVariants {
    fun of(kind: WidgetKind): List<WidgetVariant> = when (kind) {
        MusicKind -> music
        BatteryKind -> battery
        SavingsKind -> savings
        else -> emptyList()
    }

    fun hasPicker(kind: WidgetKind) = of(kind).isNotEmpty()

    private val music: List<WidgetVariant> = MusicKind.defaultConfig.let { base ->
        listOf(
            WidgetVariant("rounded", "Rounded", "The classic bar with soft corners.", base),
            WidgetVariant("pill", "Pill", "Fully round ends and a round album art.", base.copy(roundness = 1f, artRoundness = 1f)),
            WidgetVariant("soft", "Soft square", "Gently rounded corners all around.", base.copy(roundness = 0.3f, artRoundness = 0.4f)),
            WidgetVariant("square", "Square", "Sharp corners, like a strip of tiles.", base.copy(roundness = 0f, artRoundness = 0f)),
        )
    }

    private val battery: List<WidgetVariant> = BatteryKind.defaultConfig.let { base ->
        listOf(
            WidgetVariant("pill", "Pill", "Fully round bars, one for each battery.", base.copy(roundness = 1f)),
            WidgetVariant("rounded", "Rounded", "Bars with soft corners.", base.copy(roundness = 0.6f)),
            WidgetVariant("soft", "Soft square", "Gently rounded corners all around.", base.copy(roundness = 0.3f)),
            WidgetVariant("square", "Square", "Sharp corners, like a strip of tiles.", base.copy(roundness = 0f)),
        )
    }

    private val savings: List<WidgetVariant> = SavingsKind.defaultConfig.let { base ->
        val plain = base.savings.copy(expressive = false)
        listOf(
            WidgetVariant("wavy", "Wavy", "Round corners and a wavy progress line.", base),
            WidgetVariant("rounded", "Rounded", "Softer corners with the wavy line.", base.copy(roundness = 0.6f)),
            WidgetVariant("flat", "Flat", "A plain progress bar instead of the wave.", base.copy(savings = plain)),
            WidgetVariant("square", "Square", "Sharp corners and a plain progress bar.", base.copy(roundness = 0f, savings = plain)),
        )
    }

    /** Height in pixels of a preview of [kind] that is [width] pixels wide. */
    fun previewHeight(kind: WidgetKind, config: WidgetConfig, width: Int): Int =
        when (kind) {
            MusicKind -> ceil(width * MusicRenderer.HEIGHT_RATIO * config.heightScale).toInt()
            SavingsKind -> ceil(width * 110f / 250f).toInt()
            else -> ceil(width * 56f / 250f).toInt()
        }

    const val ACTION_VARIANT_ADDED = "com.captechomar.widgets.VARIANT_ADDED"
    private const val EXTRA_VARIANT = "variant"

    /** Asks the launcher to put a widget on the home screen; once it is there it gets the shape's settings. */
    fun requestAdd(context: Context, kind: WidgetKind, variant: WidgetVariant) {
        val awm = AppWidgetManager.getInstance(context)
        if (!awm.isRequestPinAppWidgetSupported) {
            Toast.makeText(context, "Long-press your home screen, open Widgets and pick Warsha.", Toast.LENGTH_LONG).show()
            return
        }
        // the system adds the new widget's id to this intent, so it has to be mutable (and explicit)
        val callback = PendingIntent.getBroadcast(
            context, 5000 + WidgetKinds.all.indexOf(kind) * 10 + of(kind).indexOf(variant),
            Intent(context, kind.providerClass).setAction(ACTION_VARIANT_ADDED).putExtra(EXTRA_VARIANT, variant.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        awm.requestPinAppWidget(ComponentName(context, kind.providerClass), null, callback)
    }

    /** The launcher placed a widget asked for with [requestAdd]: give it the settings of the shape that was picked. */
    fun onAdded(context: Context, kind: WidgetKind, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val variant = of(kind).firstOrNull { it.id == intent.getStringExtra(EXTRA_VARIANT) }
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID || variant == null) return
        WidgetPrefs.save(context, id, variant.config)
        WidgetUpdater.update(context, kind, id)
    }
}
