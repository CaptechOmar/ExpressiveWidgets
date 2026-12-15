package com.captechomar.widgets.widgets

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.widget.RemoteViews
import com.captechomar.widgets.R
import com.captechomar.widgets.data.TapAction
import com.captechomar.widgets.data.Weather
import com.captechomar.widgets.data.WeatherStore
import com.captechomar.widgets.data.WidgetConfig
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The words for a weather code ("Sunny", "Partly cloudy"), as Open-Meteo numbers them. */
internal fun conditionText(code: Int, day: Boolean): String = when (code) {
    0 -> if (day) "Sunny" else "Clear"
    1 -> if (day) "Mostly sunny" else "Mostly clear"
    2 -> if (day) "Partly sunny" else "Partly cloudy"
    3 -> "Cloudy"
    45, 48 -> "Foggy"
    51, 53, 55, 56, 57 -> "Drizzle"
    61, 63, 65, 66, 67 -> "Rain"
    71, 73, 75, 77 -> "Snow"
    80, 81, 82 -> "Showers"
    85, 86 -> "Snow showers"
    95, 96, 99 -> "Thunderstorm"
    else -> "Unknown"
}

/**
 * The square weather layouts (pill, shape, weather and details). Every number below is a fraction of the side of the
 * square, measured from the reference pictures (all four fill a 2 x 2 square): the tilted pill is 1.087 x 0.797 at 45
 * degrees, the scalloped circle has 12 lobes 3.4 % deep, the weather circle fills the square with a tile in two
 * corners, and the card has corners of 0.149. Texts are placed by the top of their letters and sized by their height.
 */
abstract class WeatherTilesKind(
    providerClass: Class<*>, title: String, description: String,
) : SlotKind(providerClass, title, description) {
    override val iconRes = R.drawable.kind_weather
    override val customizable = false
    override val defaultConfig = WidgetConfig(roundness = 1f)

    override fun tiles(w: Float, h: Float): List<Tile> = emptyList()
    override fun iconIds(cfg: WidgetConfig): List<String?> = emptyList()
    override fun launchers(context: Context, index: Int): List<Intent> = emptyList()

    /** Draws the layout into the square [s] x [s] at 0,0. */
    protected abstract fun drawLayout(c: Ctx)

    /** The weather icon's square on the layout, in fractions of the side; tapping it refreshes the weather. */
    protected abstract fun iconRect(): RectF

    /** What a layout draws with: the canvas, the side, the colours and the weather to show. */
    protected class Ctx(
        val context: Context, val canvas: Canvas, val s: Float, val cfg: WidgetConfig, val weather: Weather?, val city: String,
        val fillOf: (Role) -> Int, val inkOf: (Role) -> Int, val col: WidgetColors,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val imperial get() = cfg.weather.imperial
        val temp: String get() = WeatherRenderer.tempText(cfg.weather, weather)
        val condition: String get() = weather?.let { conditionText(it.code, it.isDay) } ?: "--"
    }

    private val sampleWeather = Weather(0L, 23.0, 2, true, 17, 18.0, 270, 0)

    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        draw(context, cfg, widthPx, heightPx, WeatherStore.cached(context, cfg.weather), cfg.weather.city.ifBlank { "Set a city" })

    /** The picture on the Weather page: a sample day instead of "--°" and "Set a city". */
    fun renderPreview(context: Context, cfg: WidgetConfig, w: Int, h: Int): Bitmap =
        draw(context, cfg, w, h, WeatherStore.cached(context, cfg.weather) ?: sampleWeather, cfg.weather.city.ifBlank { "New York" })

    private fun draw(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int, weather: Weather?, city: String): Bitmap {
        val w = max(widthPx, 1)
        val h = max(heightPx, 1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val s = min(w, h).toFloat()
        val col = Palettes.resolve(context, cfg.palette)
        canvas.translate((w - s) / 2f, (h - s) / 2f)
        val c = Ctx(
            context, canvas, s, cfg, weather, city,
            { role -> look(context, role, col, cfg.palette).first }, { role -> look(context, role, col, cfg.palette).second }, col,
        )
        drawLayout(c)
        return bmp
    }

    // ---- drawing helpers, in fractions of the side ----

    protected fun Ctx.fillPath(path: Path, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawPath(path, paint)
    }

    protected fun Ctx.roundRect(x0: Float, y0: Float, x1: Float, y1: Float, radius: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawRoundRect(RectF(x0 * s, y0 * s, x1 * s, y1 * s), radius * s, radius * s, paint)
    }

    /** The weather icon, whose picture has an 8 % margin, so that what shows is [visible] of the side wide, centred at (cx, cy). */
    protected fun Ctx.icon(cx: Float, cy: Float, visible: Float) {
        val wx = weather ?: return
        val bmp = WeatherRenderer.iconBitmap(context, wx.code, wx.isDay)
        val d = visible * s / 0.8333f
        canvas.drawBitmap(bmp, null, RectF(cx * s - d / 2f, cy * s - d / 2f, cx * s + d / 2f, cy * s + d / 2f), paint)
    }

    /**
     * Draws [str] with its letters' top at [top] and [anchor] at [x] (all fractions of the side). The size makes the
     * letters of [sample] [height] high; the vertical position comes from the sample too, so it doesn't jump with the text.
     */
    protected fun Ctx.label(
        str: String, x: Float, top: Float, height: Float, color: Int, align: Paint.Align = Paint.Align.LEFT,
        bold: Boolean = false, sample: String = str, maxWidth: Float = 1f,
    ) {
        val tp = TextPaint(paint)
        tp.style = Paint.Style.FILL
        tp.typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        tp.textSize = 100f
        val b = Rect()
        tp.getTextBounds(sample, 0, sample.length, b)
        tp.textSize = 100f * height * s / max(b.height(), 1)
        tp.getTextBounds(sample, 0, sample.length, b)
        tp.color = color
        tp.textAlign = align
        val shown = TextUtils.ellipsize(str, tp, maxWidth * s, TextUtils.TruncateAt.END).toString()
        canvas.drawText(shown, x * s, top * s - b.top, tp)
    }

    // ---- taps ----

    override fun bindClicks(context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float) {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val settings = Intent(context, com.captechomar.widgets.ui.WidgetConfigActivity::class.java)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        val action = cfg.weather.widgetTap
        val rootIntent = when (action.type) {
            TapAction.Type.NONE -> null
            TapAction.Type.INTENT -> action.intent()?.let { openable(context, it) } ?: settings
            TapAction.Type.DEFAULT -> settings
        }
        views.setOnClickPendingIntent(
            R.id.widget_root,
            rootIntent?.let { PendingIntent.getActivity(context, widgetId * 10 + 1, it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags) },
        )
        views.removeAllViews(R.id.overlay)
        // the weather icon refreshes the weather (and the location), as on the first weather widget
        val side = min(widthDp, heightDp)
        val ox = (widthDp - side) / 2f
        val oy = (heightDp - side) / 2f
        val r = iconRect()
        val rect = RectF(ox + r.left * side, oy + r.top * side, ox + r.right * side, oy + r.bottom * side)
        val refresh = Intent(context, com.captechomar.widgets.ui.WeatherRefreshActivity::class.java)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        val tap = if (WeatherStore.hasBackgroundLocation(context)) {
            PendingIntent.getBroadcast(
                context, widgetId * 10 + 5,
                Intent(context, WeatherWidgetProvider::class.java).setAction(WeatherWidgetProvider.ACTION_REFRESH), flags,
            )
        } else PendingIntent.getActivity(context, widgetId * 10 + 4, refresh, flags)
        val button = RemoteViews(context.packageName, R.layout.widget_hit_button)
        button.setInt(R.id.hit_button, "setBackgroundResource", R.drawable.widget_press_round)
        button.setContentDescription(R.id.hit_button, "Update weather")
        button.setOnClickPendingIntent(R.id.hit_button, tap)
        WidgetPlacer(context, widthDp, heightDp).place(views, R.id.overlay, rect, button)
    }

    protected companion object {
        fun iconBox(cx: Float, cy: Float, visible: Float) = RectF(cx - visible / 2f, cy - visible / 2f, cx + visible / 2f, cy + visible / 2f)
    }
}

/** A tilted pill with the temperature at the top right and the weather icon at the bottom left. */
object WeatherPillKind : WeatherTilesKind(
    WeatherPillWidgetProvider::class.java, "Weather pill", "The temperature and the weather on a tilted pill.",
) {
    override fun iconRect() = iconBox(0.3675f, 0.631f, 0.42f)

    override fun drawLayout(c: Ctx) = with(c) {
        // a stadium 1.087 x 0.797 whose long side runs from the lower left to the upper right
        val len = 1.087f * s
        val wid = 0.797f * s
        canvas.save()
        canvas.rotate(-45f, s / 2f, s / 2f)
        paint.color = fillOf(Role.BASE)
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(RectF(s / 2f - len / 2f, s / 2f - wid / 2f, s / 2f + len / 2f, s / 2f + wid / 2f), wid / 2f, wid / 2f, paint)
        canvas.restore()
        label(temp, 0.828f, 0.2537f, 0.194f, inkOf(Role.BASE), Paint.Align.RIGHT, bold = true, sample = "23°")
        icon(0.3675f, 0.631f, 0.42f)
    }
}

/** The weather icon on a scalloped circle. */
object WeatherShapeKind : WeatherTilesKind(
    WeatherShapeWidgetProvider::class.java, "Weather shape", "The weather icon on a scalloped circle.",
) {
    override fun iconRect() = iconBox(0.498f, 0.496f, 0.53f)

    override fun drawLayout(c: Ctx) = with(c) {
        fillPath(path(Tile(RectF(0f, 0f, s, s), "scallop", Role.BASE), RectF(0f, 0f, s, s)), fillOf(Role.BASE))
        icon(0.498f, 0.496f, 0.53f)
    }
}

/** A big circle with the day, the city and the conditions, the temperature in a tile at the top right and the icon in one at the bottom left. */
object WeatherCircleKind : WeatherTilesKind(
    WeatherCircleWidgetProvider::class.java, "Weather circle", "The city and conditions on a circle, with the temperature and the weather icon.",
) {
    override fun iconRect() = RectF(0.049f, 0.631f, 0.369f, 0.951f)

    override fun drawLayout(c: Ctx) = with(c) {
        paint.style = Paint.Style.FILL
        paint.color = fillOf(Role.BASE)
        canvas.drawCircle(s / 2f, s / 2f, s / 2f, paint)
        // the temperature tile (top right) and the icon tile (bottom left), 0.32 with corners of 0.097
        roundRect(0.631f, 0.0485f, 0.951f, 0.3685f, 0.097f, fillOf(Role.BLUE))
        label(temp, 0.791f + 0.013f, 0.160f, 0.0971f, inkOf(Role.BLUE), Paint.Align.CENTER, bold = true, sample = "23°")
        roundRect(0.049f, 0.631f, 0.369f, 0.951f, 0.097f, fillOf(Role.GREEN))
        icon(0.209f, 0.791f, 0.1716f)
        val dim = col.textVar
        label("Today", 0.278f, 0.306f, 0.0746f, dim, Paint.Align.CENTER, maxWidth = 0.4f)
        label(city, 0.496f, 0.44f, 0.0933f, inkOf(Role.BASE), Paint.Align.CENTER, bold = true, sample = "New York", maxWidth = 0.6f)
        label(condition, 0.709f, 0.5896f, 0.078f, dim, Paint.Align.CENTER, sample = "Sunny", maxWidth = 0.42f)
    }
}

/** A card with the city and temperature, the icon at the top right, and the conditions, rain, humidity and wind in lines. */
object WeatherDetailsKind : WeatherTilesKind(
    WeatherDetailsWidgetProvider::class.java, "Weather details", "A card with the temperature, rain, humidity and wind.",
) {
    override fun iconRect() = iconBox(0.765f, 0.2685f, 0.272f)

    override fun drawLayout(c: Ctx) = with(c) {
        roundRect(0f, 0f, 1f, 1f, 0.149f, fillOf(Role.BASE))
        label(city, 0.112f, 0.127f, 0.0597f, col.text, sample = "New York", maxWidth = 0.5f)
        label(temp, 0.112f, 0.2574f, 0.1493f, inkOf(Role.BASE), bold = true, sample = "23°")
        icon(0.765f, 0.2685f, 0.272f)
        val speed = weather?.let { (if (imperial) it.windKmh * 0.621371 else it.windKmh).roundToInt().toString() } ?: "--"
        val lines = listOf(
            condition to 0.485f,
            "Precipitation: ${weather?.precip ?: "--"}%" to 0.604f,
            "Humidity: ${weather?.humidity ?: "--"}%" to 0.72f,
            "Wind: $speed ${if (imperial) "mph" else "km/h"}" to 0.836f,
        )
        // all four lines are one size: the letters of "Wind: 18 km/h" are 0.0597 high
        lines.forEach { (text, top) -> label(text, 0.104f, top, 0.0597f, col.textVar, sample = "Wind: 18 km/h", maxWidth = 0.8f) }
    }
}
