package com.captechomar.widgets.widgets

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import com.captechomar.widgets.R
import com.captechomar.widgets.data.BatteryReader
import com.captechomar.widgets.data.TapAction
import com.captechomar.widgets.data.WeatherStore
import com.captechomar.widgets.data.WidgetConfig
import com.captechomar.widgets.music.MusicStore
import com.captechomar.widgets.ui.MainActivity
import kotlin.math.max
import kotlin.math.min

/**
 * A widget type. To add a new widget (weather, savings...):
 *  1. write a renderer and a [WidgetKind] implementation,
 *  2. add an AppWidgetProvider subclass of [BaseWidgetProvider], its appwidget-provider xml,
 *     layout and manifest entry,
 *  3. add the kind to [WidgetKinds.all].
 */
interface WidgetKind {
    val providerClass: Class<*>
    val title: String
    val description: String
    @get:androidx.annotation.DrawableRes val iconRes: Int

    @get:LayoutRes
    val layoutRes: Int
    val usesEarphones: Boolean get() = false
    val needsNotificationAccess: Boolean get() = false
    val supportsArt: Boolean get() = false
    val defaultConfig: WidgetConfig get() = WidgetConfig()

    fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap

    /** The picture put on the home screen; the same as [render] unless the widget draws part of itself in layers. */
    fun renderWidget(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap = render(context, cfg, widthPx, heightPx)
    fun bindClicks(context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float)
}

internal fun openAppIntent(context: Context, requestCode: Int): PendingIntent =
    PendingIntent.getActivity(
        context, requestCode, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

object BatteryKind : WidgetKind {
    override val providerClass: Class<*> = BatteryWidgetProvider::class.java
    override val iconRes = R.drawable.kind_battery
    override val title = "Batteries"
    override val description = "Phone battery, plus Bluetooth earphones or a Gadgetbridge device."
    override val layoutRes = R.layout.widget_image
    override val usesEarphones = true

    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        BatteryRenderer.render(context, cfg, widthPx, heightPx)

    override fun bindClicks(
        context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float,
    ) {
        val ids = intArrayOf(R.id.block0, R.id.block1, R.id.block2, R.id.block3, R.id.block4)
        val devices = BatteryReader.devices(context, cfg.deviceAddresses, cfg.manualDevices)
        val keys = listOf(TapAction.PHONE) + devices.map { it.address }
        ids.forEachIndexed { i, id ->
            if (i >= keys.size) {
                views.setViewVisibility(id, View.GONE)
                return@forEachIndexed
            }
            views.setViewVisibility(id, View.VISIBLE)
            val action = cfg.tapActions[keys[i]] ?: TapAction()
            val intent = when (action.type) {
                TapAction.Type.NONE -> null
                TapAction.Type.INTENT -> action.intent()?.let { openable(context, it) }
                TapAction.Type.DEFAULT -> Intent(context, MainActivity::class.java)
            } ?: Intent(context, MainActivity::class.java).takeIf { action.type != TapAction.Type.NONE }
            if (intent == null) {
                views.setOnClickPendingIntent(id, null)
            } else {
                views.setOnClickPendingIntent(
                    id,
                    PendingIntent.getActivity(
                        context, widgetId * 10 + i, intent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
            }
        }
    }
}

/** Shared by the watch and earbuds widgets: they are shapes of the battery widget that come as their own widget (a square). */
abstract class BatteryCardKind(
    override val providerClass: Class<*>, override val title: String, override val description: String,
) : WidgetKind {
    override val iconRes = R.drawable.kind_battery
    override val layoutRes = R.layout.widget_battery_card
    override val usesEarphones = true

    /** Whether the widget shows the time (the watch): a live clock is put over the face. */
    open val showsTime = false

    override fun bindClicks(
        context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float,
    ) {
        views.setOnClickPendingIntent(R.id.widget_root, openAppIntent(context, widgetId))
        // a resize applies this update to the widget already on screen, so what was added before must go first
        views.removeAllViews(R.id.overlay)
        if (!showsTime) return
        val g = BatteryRenderer.Geo(widthDp, heightDp, cfg.fit == com.captechomar.widgets.data.FIT_UNIFORM)
        val size = BatteryRenderer.WatchTime.textSize(context, g.u)
        val toBaseline = BatteryRenderer.WatchTime.boxCentreToBaseline(context, size)
        val color = Palettes.resolve(context, cfg.palette).timeText
        val placer = WidgetPlacer(context, widthDp, heightDp)
        val cx = g.xr(BatteryRenderer.WatchTime.FACE_X)
        fun line(layout: Int, baselineAt: Float) {
            val v = RemoteViews(context.packageName, layout)
            v.setTextViewTextSize(R.id.card_time, TypedValue.COMPLEX_UNIT_DIP, size)
            v.setTextColor(R.id.card_time, color)
            val cy = g.y(baselineAt) - toBaseline
            val half = size * 0.75f
            placer.place(views, R.id.overlay, RectF(cx - 0.3f * g.u, cy - half, cx + 0.3f * g.u, cy + half), v)
        }
        line(R.layout.widget_card_hour, BatteryRenderer.WatchTime.BASELINE_1)
        line(R.layout.widget_card_minute, BatteryRenderer.WatchTime.BASELINE_2)
    }
}

object BatteryWatchKind : BatteryCardKind(BatteryWatchWidgetProvider::class.java, "Watch battery", "A watch with its name and charge.") {
    override val showsTime = true

    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        BatteryRenderer.renderWatch(context, cfg, widthPx, heightPx)

    /** The live clock sits over the face, so the picture has none. */
    override fun renderWidget(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        BatteryRenderer.renderWatch(context, cfg, widthPx, heightPx, drawTime = false)
}

object BatteryBudsKind : BatteryCardKind(BatteryBudsWidgetProvider::class.java, "Buds battery", "Earbuds with their name and charge.") {
    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        BatteryRenderer.renderBuds(context, cfg, widthPx, heightPx)
}

object MusicKind : WidgetKind {
    override val providerClass: Class<*> = MusicWidgetProvider::class.java
    override val iconRes = R.drawable.kind_music
    override val title = "Music"
    override val description = "Album art with play, previous and next controls for whatever is playing."
    override val layoutRes = R.layout.widget_music
    override val needsNotificationAccess = true
    override val supportsArt = true
    override val defaultConfig = WidgetConfig(roundness = 0.6f, artRoundness = 1f, artColors = true, heightScale = 1f)

    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        MusicRenderer.render(context, cfg, widthPx, heightPx)

    override fun bindClicks(
        context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float,
    ) {
        // tap targets over the drawn bar: play, previous, next and the art, as wide as MusicRenderer's cells
        val bar = min(heightDp, widthDp * MusicRenderer.HEIGHT_RATIO * cfg.heightScale.coerceIn(0.6f, 1.6f))
        val top = (heightDp - bar * 0.8f) / 2f
        val bottom = top + bar * 0.8f
        val placer = WidgetPlacer(context, widthDp, heightDp)
        // a resize applies this update to the widget already on screen, so what was added before must go first
        views.removeAllViews(R.id.overlay)
        fun target(from: Float, to: Float, background: Int, description: Int, tap: PendingIntent) {
            val button = RemoteViews(context.packageName, R.layout.widget_hit_button)
            button.setInt(R.id.hit_button, "setBackgroundResource", background)
            button.setContentDescription(R.id.hit_button, context.getString(description))
            button.setOnClickPendingIntent(R.id.hit_button, tap)
            placer.place(views, R.id.overlay, RectF(widthDp * from, top, widthDp * to, bottom), button)
        }

        // Art opens the player that is playing, or this app when nothing is known yet.
        val pkg = MusicStore.load(context)?.packageName
        val launch = pkg?.let { context.packageManager.getLaunchIntentForPackage(it) }
        val open = if (launch != null) {
            PendingIntent.getActivity(context, widgetId, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        } else openAppIntent(context, widgetId)
        target(0f, 0.20f, 0, R.string.music_play_pause, mediaAction(context, MediaActionReceiver.ACTION_PLAY_PAUSE, widgetId))
        target(0.20f, 0.36f, R.drawable.widget_press, R.string.music_previous, mediaAction(context, MediaActionReceiver.ACTION_PREVIOUS, widgetId))
        target(0.36f, 0.52f, R.drawable.widget_press, R.string.music_next, mediaAction(context, MediaActionReceiver.ACTION_NEXT, widgetId))
        target(0.52f, 1f, 0, R.string.music_open_player, open)
    }

    private fun mediaAction(context: Context, action: String, widgetId: Int): PendingIntent {
        val intent = Intent(context, MediaActionReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context, widgetId * 10 + action.hashCode().and(0x7), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

object WidgetKinds {
    val all: List<WidgetKind> = listOf(BatteryKind, MusicKind, SavingsKind, WeatherKind, DrawingKind, ShortcutsKind)

    /** Widgets that are offered on another widget's picker page instead of having a card of their own. */
    val extra: List<WidgetKind> = listOf(BatteryWatchKind, BatteryBudsKind)

    fun byProvider(className: String?): WidgetKind? = (all + extra).firstOrNull { it.providerClass.name == className }
}

object SavingsKind : WidgetKind {
    override val providerClass: Class<*> = SavingsWidgetProvider::class.java
    override val iconRes = R.drawable.kind_savings
    override val title = "Savings"
    override val description = "A savings goal with progress, monthly change and estimated time."
    override val layoutRes = R.layout.widget_savings
    override val defaultConfig = WidgetConfig(roundness = 1f)

    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        SavingsRenderer.render(context, cfg, widthPx, heightPx)

    override fun bindClicks(
        context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float,
    ) {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        // tapping the card opens its settings
        val settings = Intent(context, com.captechomar.widgets.ui.WidgetConfigActivity::class.java)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, widgetId * 10 + 1, settings, flags))

        // the emoji tile opens the quick calculator
        val pad = SavingsRenderer.PAD * heightDp
        val tile = SavingsRenderer.TILE * heightDp
        val top = SavingsRenderer.TILE_TOP * heightDp
        val tap = if (cfg.savings.quickCalc) {
            val adjust = Intent(context, com.captechomar.widgets.ui.SavingsAdjustActivity::class.java)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            PendingIntent.getActivity(context, widgetId * 10 + 2, adjust, flags)
        } else PendingIntent.getActivity(context, widgetId * 10 + 1, settings, flags)
        val button = RemoteViews(context.packageName, R.layout.widget_hit_button)
        button.setContentDescription(R.id.hit_button, context.getString(R.string.savings_quick_adjust))
        button.setOnClickPendingIntent(R.id.hit_button, tap)
        views.removeAllViews(R.id.overlay)
        WidgetPlacer(context, widthDp, heightDp).place(views, R.id.overlay, RectF(widthDp - pad - tile, top, widthDp - pad, top + tile), button)
    }
}

object WeatherKind : WidgetKind {
    override val providerClass: Class<*> = WeatherWidgetProvider::class.java
    override val iconRes = R.drawable.kind_weather
    override val title = "Weather"
    override val description = "The time and date, current weather, humidity and wind. Uses Open-Meteo."
    override val layoutRes = R.layout.widget_weather
    override val defaultConfig = WidgetConfig(roundness = 1f)

    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        WeatherRenderer.render(context, cfg, widthPx, heightPx)

    override fun bindClicks(
        context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float,
    ) {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val settings = Intent(context, com.captechomar.widgets.ui.WidgetConfigActivity::class.java)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)

        // the clock fills the tile drawn in the bitmap
        val f = WeatherRenderer.frame(widthDp, heightDp)
        val tile = f.tile()
        val placer = WidgetPlacer(context, widthDp, heightDp)
        // a resize applies this update to the widget already on screen, so what was added before must go first
        views.removeAllViews(R.id.overlay)
        // tap targets with the pressed highlight, laid over the time, the date and the condition icon
        fun hit(r: RectF, pi: PendingIntent?, background: Int, description: String) {
            if (pi == null) return
            val button = RemoteViews(context.packageName, R.layout.widget_hit_button)
            button.setInt(R.id.hit_button, "setBackgroundResource", background)
            button.setContentDescription(R.id.hit_button, description)
            button.setOnClickPendingIntent(R.id.hit_button, pi)
            placer.place(views, R.id.overlay, r, button)
        }
        fun tapIntent(action: TapAction, fallback: Intent, code: Int): PendingIntent? {
            val intent = when (action.type) {
                TapAction.Type.NONE -> return null
                TapAction.Type.INTENT -> action.intent()?.let { openable(context, it) } ?: fallback
                TapAction.Type.DEFAULT -> fallback
            }
            return PendingIntent.getActivity(context, widgetId * 10 + code, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags)
        }
        // the live clock, sitting a little above the middle of its tile
        val clock = RemoteViews(context.packageName, R.layout.widget_clock_content)
        clock.setTextViewTextSize(R.id.clock_time, TypedValue.COMPLEX_UNIT_DIP, 98f * f.k)
        clock.setTextColor(R.id.clock_time, Palettes.resolve(context, cfg.palette).onTile)
        placer.place(views, R.id.overlay, RectF(tile.left, tile.top, tile.right, tile.bottom - 60f * f.k), clock)

        views.setOnClickPendingIntent(R.id.widget_root, tapIntent(cfg.weather.widgetTap, settings, 1))
        val cx = tile.centerX()
        hit(
            RectF(cx - 128f * f.k, f.y(58f), cx + 128f * f.k, f.y(170f)),
            tapIntent(cfg.weather.clockTap, Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS), 2),
            R.drawable.widget_press_clock, "Time",
        )
        hit(
            RectF(cx - 125f * f.k, f.y(174f), cx + 125f * f.k, f.y(232f)),
            tapIntent(
                cfg.weather.dateTap,
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR), 3,
            ),
            R.drawable.widget_press_round, "Date",
        )
        val icon = WeatherRenderer.iconBounds(f, WeatherRenderer.tempText(cfg.weather, WeatherStore.cached(context, cfg.weather)))
        icon.inset(-8f * f.k, -8f * f.k)
        val refresh = Intent(context, com.captechomar.widgets.ui.WeatherRefreshActivity::class.java)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        // with all-the-time location the refresh runs in the background; otherwise a screenless page
        // opens for a moment so the app is in the foreground while it reads the location
        val iconTap = if (WeatherStore.hasBackgroundLocation(context)) {
            PendingIntent.getBroadcast(
                context, widgetId * 10 + 5,
                Intent(context, WeatherWidgetProvider::class.java).setAction(WeatherWidgetProvider.ACTION_REFRESH), flags,
            )
        } else PendingIntent.getActivity(context, widgetId * 10 + 4, refresh, flags)
        hit(icon, iconTap, R.drawable.widget_press_round, "Update weather")

    }
}

object DrawingKind : WidgetKind {
    override val providerClass: Class<*> = DrawingWidgetProvider::class.java
    override val iconRes = R.drawable.kind_drawing
    override val title = "Drawing"
    override val description = "A canvas to doodle on. Tap it to draw with your finger."
    override val layoutRes = R.layout.widget_drawing
    override val defaultConfig = WidgetConfig(roundness = 1f)

    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        DrawingRenderer.render(context, cfg, widthPx, heightPx)

    override fun bindClicks(
        context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float,
    ) {
        val draw = Intent(context, com.captechomar.widgets.ui.DrawActivity::class.java)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        views.setOnClickPendingIntent(
            R.id.widget_root,
            PendingIntent.getActivity(context, widgetId * 10 + 6, draw, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
        )
    }
}

/**
 * An app picked for a block is opened on the screen asked for (the alarms, the calendar). Some apps, Samsung's clock
 * for one, list an activity for that but refuse to start it from a widget, so when the intent can't be resolved the
 * app's normal launch screen is used instead and the tap still does something.
 */
internal fun openable(context: Context, intent: Intent): Intent {
    val pm = context.packageManager
    val pkg = intent.component?.packageName ?: intent.`package` ?: return intent
    if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) return intent
    // a screen an app lists is only usable if it is exported and open to everyone; resolving alone says yes to hidden ones
    fun startable(i: Intent): Boolean = try {
        val info = pm.resolveActivity(i, 0)?.activityInfo
        info != null && info.exported && info.permission == null
    } catch (_: Throwable) {
        false
    }
    if (startable(intent)) return intent
    intent.action?.takeIf { it != Intent.ACTION_MAIN }?.let { action ->
        Intent(action).setPackage(pkg).takeIf(::startable)?.let { return it }
    }
    return pm.getLaunchIntentForPackage(pkg) ?: intent
}

object ShortcutsKind : WidgetKind {
    override val providerClass: Class<*> = ShortcutsWidgetProvider::class.java
    override val iconRes = R.drawable.kind_shortcuts
    override val title = "Shortcuts"
    override val description = "A row of icons that open an app, a shortcut or a screen."
    override val layoutRes = R.layout.widget_shortcuts
    override val defaultConfig = WidgetConfig(roundness = 1f)

    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        ShortcutsRenderer.render(context, cfg, widthPx, heightPx)

    // the card and tiles go in the background; the icons are drawn above the tap highlights so those never hide them
    override fun renderWidget(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        ShortcutsRenderer.render(context, cfg, widthPx, heightPx, ShortcutsRenderer.Part.BASE)

    override fun bindClicks(
        context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float,
    ) {
        val (wPx, hPx) = WidgetUpdater.bitmapSize(context, widthDp, heightDp)
        views.setImageViewBitmap(R.id.widget_icons, ShortcutsRenderer.render(context, cfg, wPx, hPx, ShortcutsRenderer.Part.ICONS))

        val rects = ShortcutsRenderer.tiles(cfg.shortcuts.items.size, widthDp, heightDp)
        val col = Palettes.resolve(context, cfg.palette)
        val placer = WidgetPlacer(context, widthDp, heightDp)
        // a resize applies this update to the widget already on screen, so what was added before must go first
        views.removeAllViews(R.id.overlay)
        cfg.shortcuts.items.forEachIndexed { i, item ->
            if (item.action.type == TapAction.Type.NONE) return@forEachIndexed
            // while a finger is down the tile is covered by a copy of itself with tighter corners
            val block = RemoteViews(context.packageName, R.layout.widget_hit_block)
            if (i == 0) block.setImageViewResource(R.id.hit_block, R.drawable.shortcut_press_pill)
            block.setInt(R.id.hit_block, "setColorFilter", ShortcutsRenderer.tileColor(col, i, cfg.palette))
            // a screenless page gives a haptic tick, then opens what was picked
            val tap = Intent(context, com.captechomar.widgets.ui.ShortcutTapActivity::class.java)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .putExtra("index", i)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            block.setOnClickPendingIntent(
                R.id.hit_block,
                PendingIntent.getActivity(
                    context, widgetId * 10 + i, tap,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            placer.place(views, R.id.overlay, rects[i], block)
        }
    }
}
