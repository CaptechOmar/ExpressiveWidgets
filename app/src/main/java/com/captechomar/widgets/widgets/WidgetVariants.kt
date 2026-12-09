package com.captechomar.widgets.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import com.captechomar.widgets.data.CounterConfig
import com.captechomar.widgets.data.IconChoice
import com.captechomar.widgets.data.SavingsConfig
import com.captechomar.widgets.data.Weather
import com.captechomar.widgets.data.WidgetConfig
import com.captechomar.widgets.data.WidgetPrefs
import java.time.LocalDate
import kotlin.math.ceil

/** One shape of a widget that its picker page offers: the settings a new widget starts with. */
class WidgetVariant(
    val id: String, val title: String, val description: String, val config: WidgetConfig,
    /** What the picker page draws for this shape, when it should show more than a new widget would (a sample goal). */
    val previewConfig: WidgetConfig = config,
    /** The widget this shape is added as, when it is not the kind whose page it is on (the watch and earbuds cards). */
    val kind: WidgetKind? = null,
)

/** The shapes each widget comes in. A widget with shapes gets a picker page behind its card on the Widgets tab. */
object WidgetVariants {
    fun of(kind: WidgetKind): List<WidgetVariant> = when (kind) {
        MusicKind -> music
        BatteryKind -> battery
        BatteryWatchKind -> battery.filter { it.kind === BatteryWatchKind }
        BatteryBudsKind -> battery.filter { it.kind === BatteryBudsKind }
        // the Goals page: the wavy savings and counter widgets side by side, nothing else for now
        SavingsKind -> listOf(savings.first(), counter.first())
        CounterKind -> counter
        DrawingKind -> drawing
        WeatherKind -> weather
        ShortcutsKind -> shortcuts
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
            WidgetVariant(
                "batteries", "Batteries", "Your phone and your devices, one bar for each.", base.copy(roundness = 0.6f),
                // the picture shows the filled watch icon
                previewConfig = base.copy(roundness = 0.6f, icons = mapOf(BatteryRenderer.SAMPLE_OTHERS[0].address to IconChoice("watch", filled = true))),
            ),
            WidgetVariant("watch", "Watch", "A watch with its name and charge.", base, kind = BatteryWatchKind),
            WidgetVariant("buds", "Buds", "Earbuds with their name and charge.", base, kind = BatteryBudsKind),
        )
    }

    private val drawing: List<WidgetVariant> = DrawingKind.defaultConfig.let { base ->
        listOf(
            WidgetVariant("round", "Round", "Big round corners, like the picture.", base),
            WidgetVariant("rounded", "Rounded", "Softer corners.", base.copy(roundness = 0.6f)),
            WidgetVariant("soft", "Soft square", "Gently rounded corners all around.", base.copy(roundness = 0.3f)),
            WidgetVariant("square", "Square", "Sharp corners, like a sheet of paper.", base.copy(roundness = 0f)),
        )
    }

    // the weather previews show a sample city and conditions, so they do not read "--°" and "Set a city"
    private val weather: List<WidgetVariant> = WeatherKind.defaultConfig.let { base ->
        fun variant(id: String, title: String, text: String, config: WidgetConfig) = WidgetVariant(
            id, title, text, config,
            previewConfig = config.copy(weather = config.weather.copy(city = "Your city")),
        )
        listOf(
            variant("round", "Round", "Big round corners, like the picture.", base),
            variant("rounded", "Rounded", "Softer corners.", base.copy(roundness = 0.6f)),
            variant("soft", "Soft square", "Gently rounded corners all around.", base.copy(roundness = 0.3f)),
            variant("square", "Square", "Sharp corners, like a weather card.", base.copy(roundness = 0f)),
        )
    }

    private val shortcuts: List<WidgetVariant> = ShortcutsKind.defaultConfig.let { base ->
        listOf(
            WidgetVariant("round", "Round", "Round tiles, like the picture.", base),
            WidgetVariant("rounded", "Rounded", "Softer tiles.", base.copy(roundness = 0.6f)),
            WidgetVariant("soft", "Soft square", "Gently rounded tiles.", base.copy(roundness = 0.3f)),
            WidgetVariant("square", "Square", "Sharp corners, like a row of keys.", base.copy(roundness = 0f)),
        )
    }

    /** Sample conditions for pictures of the weather widget (a new widget has none until it is set up). */
    private fun sampleWeather() = Weather(
        fetchedAt = System.currentTimeMillis(), tempC = 22.0, code = 2, isDay = true, humidity = 55, windKmh = 12.0, windDir = 270,
    )

    /** What a widget of [kind] looks like with [config], for the pages that show its shapes. */
    fun renderPreview(context: Context, kind: WidgetKind, config: WidgetConfig, width: Int, height: Int): Bitmap = when (kind) {
        WeatherKind -> WeatherRenderer.render(context, config, width, height, sampleWeather())
        // the pictures show a phone, a watch and earbuds, whatever is connected right now
        BatteryKind -> BatteryRenderer.render(context, config, width, height, others = BatteryRenderer.SAMPLE_OTHERS)
        BatteryWatchKind -> BatteryRenderer.renderWatch(context, config, width, height, BatteryRenderer.Single("Your watch name", 75))
        BatteryBudsKind -> BatteryRenderer.renderBuds(context, config, width, height, BatteryRenderer.Single("Your Buds Name", 75))
        else -> kind.render(context, config, width, height)
    }

    /** A savings goal with some progress, for pictures of the savings widget (a new widget starts empty). */
    fun sampleSavings(config: WidgetConfig): WidgetConfig = config.copy(
        savings = config.savings.copy(
            name = "My Goal", target = 1000.0, saved = 400.0,
            monthKey = SavingsConfig.currentMonth(), monthStart = 400.0,
        ),
    )

    // the savings shapes use the mono version of the emoji
    private val savings: List<WidgetVariant> = SavingsKind.defaultConfig.let { base ->
        val mono = base.savings.copy(monoEmoji = true)
        val plain = mono.copy(expressive = false)
        fun variant(id: String, title: String, text: String, config: WidgetConfig) =
            WidgetVariant(id, title, text, config, previewConfig = sampleSavings(config))
        listOf(
            variant("wavy", "Wavy", "Round corners and a wavy progress line.", base.copy(savings = mono)),
            variant("rounded", "Rounded", "Softer corners with the wavy line.", base.copy(roundness = 0.6f, savings = mono)),
            variant("flat", "Flat", "A plain progress bar instead of the wave.", base.copy(savings = plain)),
            variant("square", "Square", "Sharp corners and a plain progress bar.", base.copy(roundness = 0f, savings = plain)),
        )
    }

    /** A counter that is part of the way to its target, for pictures of the counter widget (a new one has no dates). */
    fun sampleCounter(config: WidgetConfig): WidgetConfig {
        val today = LocalDate.now()
        return config.copy(
            counter = config.counter.copy(
                name = "Birthday", startDate = today.minusDays(22).toString(), targetDate = today.plusDays(31).toString(),
            ),
        )
    }

    private val counter: List<WidgetVariant> = CounterKind.defaultConfig.let { base ->
        val wavy = CounterConfig()
        val plain = wavy.copy(expressive = false)
        fun variant(id: String, title: String, text: String, config: WidgetConfig) =
            WidgetVariant(id, title, text, config, previewConfig = sampleCounter(config), kind = CounterKind)
        listOf(
            variant("wavy", "Wavy", "Round corners and a wavy progress line.", base.copy(counter = wavy)),
            variant("rounded", "Rounded", "Softer corners with the wavy line.", base.copy(roundness = 0.6f, counter = wavy)),
            variant("flat", "Flat", "A plain progress bar instead of the wave.", base.copy(counter = plain)),
            variant("square", "Square", "Sharp corners and a plain progress bar.", base.copy(roundness = 0f, counter = plain)),
        )
    }

    /** Height in pixels of a preview of [kind] that is [width] pixels wide. */
    fun previewHeight(kind: WidgetKind, config: WidgetConfig, width: Int): Int =
        when (kind) {
            MusicKind -> ceil(width * MusicRenderer.HEIGHT_RATIO * config.heightScale).toInt()
            SavingsKind, CounterKind -> ceil(width * 110f / 250f).toInt()
            DrawingKind, BatteryWatchKind, BatteryBudsKind -> width
            WeatherKind -> ceil(width * 110f / 250f).toInt()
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
            Intent(context, (variant.kind ?: kind).providerClass).setAction(ACTION_VARIANT_ADDED).putExtra(EXTRA_VARIANT, variant.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        awm.requestPinAppWidget(ComponentName(context, (variant.kind ?: kind).providerClass), null, callback)
    }

    /** The launcher placed a widget asked for with [requestAdd]: give it the settings of the shape that was picked. */
    fun onAdded(context: Context, kind: WidgetKind, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val variant = of(kind).firstOrNull { it.id == intent.getStringExtra(EXTRA_VARIANT) }
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID || variant == null) return
        // a counter starts counting on the day it is added
        val config = if (kind === CounterKind) variant.config.copy(counter = variant.config.counter.stamped()) else variant.config
        WidgetPrefs.save(context, id, config)
        WidgetUpdater.update(context, kind, id)
    }
}
