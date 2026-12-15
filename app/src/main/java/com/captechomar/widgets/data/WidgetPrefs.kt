package com.captechomar.widgets.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** An icon picked for a block of the battery widget. */
data class IconChoice(val id: String, val filled: Boolean = false)

/** Per-widget configuration. Add new fields here (with defaults) when new options are needed. */
data class WidgetConfig(
    val palette: String = "dynamic",
    /** Corner roundness of the widget background, 0..1. */
    val roundness: Float = 1f,
    /** Devices to show next to the phone, in order. Empty means automatic: the first connected audio device. */
    val deviceAddresses: List<String> = emptyList(),
    /** Corner roundness of the album art, 0..1 (music widget). */
    val artRoundness: Float = 1f,
    /** The shape of the scalloped circles of the square music widgets: "scallop" (the traced default) or a Material shape id. */
    val cookieShape: String = "scallop",
    /** Take the widget colors from the album art when there is one (music widget). */
    val artColors: Boolean = true,
    /** Height multiplier for the music widget, 0.6..1.6. */
    val heightScale: Float = 1f,
    /** Tap action per block of the battery widget: [TapAction.PHONE], a device address, or [TapAction.AUTO]. */
    /** What the music widget shows when there is no album art: "icon", "wallpaper" or "picture". */
    val noArtMode: String = "icon",
    /** The note widget: the weight of the Playpen Sans font (100..800) and the size of the text in percent. */
    val noteWeight: Int = 400,
    val noteSize: Int = 100,
    /** Settings of the savings widget. */
    val savings: SavingsConfig = SavingsConfig(),
    /** Settings of the counter widget. */
    val counter: CounterConfig = CounterConfig(),
    /** Settings of the weather widget. */
    val weather: WeatherConfig = WeatherConfig(),
    /** Tiles of the shortcuts widget. */
    val shortcuts: ShortcutsConfig = ShortcutsConfig(),
    /** Apps of a folder widget. */
    val folder: FolderConfig = FolderConfig(),
    /** Apps bar: the background shape (a [BarShapes] id) of each app, by package name. */
    val barShapes: Map<String, String> = emptyMap(),
    val tapActions: Map<String, TapAction> = emptyMap(),
    /** True once the devices were picked by hand. Until then an empty list means the automatic pick. */
    val manualDevices: Boolean = false,
    /** Every device in the order shown in the settings; [deviceAddresses] is the enabled part of it. */
    val deviceOrder: List<String> = emptyList(),
    /** Icon per block: [TapAction.PHONE] or a device address. */
    val icons: Map<String, IconChoice> = emptyMap(),
    /** The watch and earbuds widgets: [FIT_STRETCH] fills the whole widget, [FIT_UNIFORM] keeps a square in the middle of it. */
    val fit: String = FIT_STRETCH,
    /** The widget this config was loaded for (not saved); the drawing widget finds its strokes with it. */
    val widgetId: Int = -1,
)

const val FIT_STRETCH = "stretch"
const val FIT_UNIFORM = "uniform"

object WidgetPrefs {
    private fun sp(context: Context) =
        context.applicationContext.getSharedPreferences("widget_config", Context.MODE_PRIVATE)

    private fun readShapes(json: String?): Map<String, String> = try {
        val o = JSONObject(json ?: "{}")
        o.keys().asSequence().associateWith { o.getString(it) }
    } catch (_: Throwable) {
        emptyMap()
    }

    /** Reads the device list, falling back to the single device that older versions saved. */
    private fun readDevices(sp: SharedPreferences, widgetId: Int): List<String> {
        val json = sp.getString("${widgetId}_devices", null)
        if (json != null) {
            try {
                val arr = JSONArray(json)
                return (0 until arr.length()).map { arr.getString(it) }
            } catch (_: Throwable) {
            }
        }
        return listOfNotNull(sp.getString("${widgetId}_device", null))
    }

    private fun readActions(sp: SharedPreferences, widgetId: Int): Map<String, TapAction> = try {
        val o = JSONObject(sp.getString("${widgetId}_actions", "{}") ?: "{}")
        o.keys().asSequence().associateWith { TapAction.fromJson(o.getJSONObject(it)) }
    } catch (_: Throwable) {
        emptyMap()
    }

    private fun readList(sp: SharedPreferences, name: String): List<String> = try {
        val arr = JSONArray(sp.getString(name, "[]") ?: "[]")
        (0 until arr.length()).map { arr.getString(it) }
    } catch (_: Throwable) {
        emptyList()
    }

    private fun readIcons(sp: SharedPreferences, widgetId: Int): Map<String, IconChoice> = try {
        val o = JSONObject(sp.getString("${widgetId}_icons", "{}") ?: "{}")
        o.keys().asSequence().associateWith {
            val c = o.getJSONObject(it)
            IconChoice(c.getString("id"), c.optBoolean("filled"))
        }
    } catch (_: Throwable) {
        emptyMap()
    }

    fun load(context: Context, widgetId: Int, defaults: WidgetConfig = WidgetConfig()): WidgetConfig {
        val sp = sp(context)
        return WidgetConfig(
            palette = sp.getString("${widgetId}_palette", defaults.palette) ?: defaults.palette,
            roundness = sp.getFloat("${widgetId}_roundness", defaults.roundness),
            deviceAddresses = readDevices(sp, widgetId),
            artRoundness = sp.getFloat("${widgetId}_art_roundness", defaults.artRoundness),
            cookieShape = sp.getString("${widgetId}_cookie_shape", defaults.cookieShape) ?: defaults.cookieShape,
            artColors = sp.getBoolean("${widgetId}_art_colors", defaults.artColors),
            heightScale = sp.getFloat("${widgetId}_height_scale", defaults.heightScale),
            noArtMode = sp.getString("${widgetId}_no_art", defaults.noArtMode) ?: defaults.noArtMode,
            noteWeight = sp.getInt("${widgetId}_note_weight", defaults.noteWeight),
            noteSize = sp.getInt("${widgetId}_note_size", defaults.noteSize),
            savings = SavingsConfig.fromJson(sp.getString("${widgetId}_savings", null)),
            counter = CounterConfig.fromJson(sp.getString("${widgetId}_counter", null)),
            weather = WeatherConfig.fromJson(sp.getString("${widgetId}_weather", null)),
            shortcuts = sp.getString("${widgetId}_shortcuts", null)?.let { ShortcutsConfig.fromJson(it) } ?: defaults.shortcuts,
            folder = FolderConfig.fromJson(sp.getString("${widgetId}_folder", null)),
            barShapes = readShapes(sp.getString("${widgetId}_barshapes", null)),
            tapActions = readActions(sp, widgetId),
            manualDevices = sp.getBoolean("${widgetId}_manual", false),
            deviceOrder = readList(sp, "${widgetId}_order"),
            icons = readIcons(sp, widgetId),
            fit = sp.getString("${widgetId}_fit", defaults.fit) ?: defaults.fit,
            widgetId = widgetId,
        )
    }

    fun save(context: Context, widgetId: Int, cfg: WidgetConfig) {
        val e = sp(context).edit()
            .putString("${widgetId}_palette", cfg.palette)
            .putFloat("${widgetId}_roundness", cfg.roundness)
            .putFloat("${widgetId}_art_roundness", cfg.artRoundness)
            .putString("${widgetId}_cookie_shape", cfg.cookieShape)
            .putBoolean("${widgetId}_art_colors", cfg.artColors)
            .putFloat("${widgetId}_height_scale", cfg.heightScale)
            .putString("${widgetId}_no_art", cfg.noArtMode)
            .putInt("${widgetId}_note_weight", cfg.noteWeight)
            .putInt("${widgetId}_note_size", cfg.noteSize)
            .putString("${widgetId}_fit", cfg.fit)
            .putString("${widgetId}_savings", cfg.savings.toJson())
            .putString("${widgetId}_counter", cfg.counter.toJson())
            .putString("${widgetId}_weather", cfg.weather.toJson())
            .putString("${widgetId}_shortcuts", cfg.shortcuts.toJson())
            .putString("${widgetId}_folder", cfg.folder.toJson())
            .putString("${widgetId}_barshapes", JSONObject(cfg.barShapes as Map<*, *>).toString())
        val actions = JSONObject()
        cfg.tapActions.filterValues { it.type != TapAction.Type.DEFAULT }.forEach { (k, v) -> actions.put(k, v.toJson()) }
        e.putString("${widgetId}_actions", actions.toString())
        e.putBoolean("${widgetId}_manual", cfg.manualDevices)
        e.putString("${widgetId}_order", JSONArray(cfg.deviceOrder).toString())
        val icons = JSONObject()
        cfg.icons.forEach { (k, v) -> icons.put(k, JSONObject().put("id", v.id).put("filled", v.filled)) }
        e.putString("${widgetId}_icons", icons.toString())
        e.remove("${widgetId}_device")
        if (cfg.deviceAddresses.isEmpty()) e.remove("${widgetId}_devices")
        else e.putString("${widgetId}_devices", JSONArray(cfg.deviceAddresses).toString())
        e.apply()
    }

    fun delete(context: Context, widgetId: Int) {
        DrawingStore.delete(context, widgetId)
        NoteStore.delete(context, widgetId)
        SavingsStore.deleteBackground(context, SavingsConfig.fromJson(sp(context).getString("${widgetId}_savings", null)).bgFile)
        SavingsStore.deleteBackground(context, CounterConfig.fromJson(sp(context).getString("${widgetId}_counter", null)).bgFile)
        ShortcutsConfig.fromJson(sp(context).getString("${widgetId}_shortcuts", null)).items.forEach { ShortcutFiles.delete(context, it.icon) }
        sp(context).edit()
            .remove("${widgetId}_shortcuts")
            .remove("${widgetId}_folder")
            .remove("${widgetId}_barshapes")
            .remove("${widgetId}_palette")
            .remove("${widgetId}_roundness")
            .remove("${widgetId}_device")
            .remove("${widgetId}_devices")
            .remove("${widgetId}_art_roundness")
            .remove("${widgetId}_art_colors")
            .remove("${widgetId}_height_scale")
            .remove("${widgetId}_no_art")
            .remove("${widgetId}_note_weight")
            .remove("${widgetId}_note_size")
            .remove("${widgetId}_fit")
            .remove("${widgetId}_savings")
            .remove("${widgetId}_counter")
            .remove("${widgetId}_weather")
            .remove("${widgetId}_actions")
            .remove("${widgetId}_manual")
            .remove("${widgetId}_order")
            .remove("${widgetId}_icons")
            .apply()
    }
}
