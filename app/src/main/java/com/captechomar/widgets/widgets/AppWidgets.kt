package com.captechomar.widgets.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.RemoteViews
import com.captechomar.widgets.R
import com.captechomar.widgets.data.FolderConfig
import com.captechomar.widgets.data.MonoIcons
import com.captechomar.widgets.data.WidgetConfig
import com.captechomar.widgets.ui.WidgetConfigActivity
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** A widget whose apps are picked in the app before it is put on the home screen. */
interface AppPickKind : WidgetKind {
    /** Most apps it can hold. */
    val maxApps: Int get() = Int.MAX_VALUE
    fun appsOf(cfg: WidgetConfig): List<String>
    fun withApps(cfg: WidgetConfig, apps: List<String>): WidgetConfig
}

private fun configIntent(context: Context, widgetId: Int, flags: Int): PendingIntent {
    val settings = Intent(context, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
    return PendingIntent.getActivity(context, widgetId * 100, settings, flags)
}

private fun Canvas.hint(col: com.captechomar.widgets.widgets.WidgetColors, w: Float, h: Float, line1: String, line2: String) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = col.content
    paint.textAlign = Paint.Align.CENTER
    paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    paint.textSize = min(w, h) * 0.17f
    val y = h / 2f - (paint.ascent() + paint.descent()) / 2f
    drawText(line1, w / 2f, y - paint.textSize * 0.6f, paint)
    drawText(line2, w / 2f, y + paint.textSize * 0.6f, paint)
}

/**
 * One app as a stadium that fills the widget, whatever its size: a pill when it is narrow or wide, a rounder blob
 * as it nears a square (measured from the launcher examples: corner radius is half the short side). The app's
 * themed icon sits in the middle at 0.41 of the short side.
 */
object AppShortcutKind : AppPickKind {
    override val providerClass: Class<*> = AppShortcutWidgetProvider::class.java
    override val title = "App shortcut"
    override val description = "One app as a shape that stretches to any size."
    override val iconRes = R.drawable.kind_shortcuts
    override val layoutRes = R.layout.widget_folder
    override val defaultConfig = WidgetConfig(roundness = 1f)
    override val maxApps = 1

    override fun appsOf(cfg: WidgetConfig) = cfg.folder.apps.take(1)
    override fun withApps(cfg: WidgetConfig, apps: List<String>) = cfg.copy(folder = FolderConfig(apps.take(1)))

    private fun app(context: Context, cfg: WidgetConfig): String? =
        appsOf(cfg).firstOrNull { MonoIcons.launchIntent(context, it) != null }

    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        render(context, cfg, widthPx, heightPx, app(context, cfg), null)

    /** [iconRes] stands in for the app in pictures that must not depend on what is installed. */
    fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int, pkg: String?, iconRes: Int?): Bitmap {
        val w = max(widthPx, 1)
        val h = max(heightPx, 1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val col = Palettes.resolve(context, cfg.palette)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = col.container
        val radius = min(w, h) / 2f
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, paint)
        if (pkg != null) {
            // the icon canvas is 1.1x the diameter given and its glyph about 0.55 of that canvas
            MonoIcons.draw(context, canvas, pkg, w / 2f, h / 2f, min(w, h) * 0.72f, col.content)
        } else if (iconRes != null) {
            androidx.core.content.ContextCompat.getDrawable(context, iconRes)?.mutate()?.let { d ->
                d.setTint(col.content)
                val half = min(w, h) * 0.205f
                d.setBounds((w / 2f - half).toInt(), (h / 2f - half).toInt(), (w / 2f + half).toInt(), (h / 2f + half).toInt())
                d.draw(canvas)
            }
        } else {
            canvas.hint(col, w.toFloat(), h.toFloat(), "Tap to", "choose")
        }
        return bmp
    }

    override fun bindClicks(context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float) {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        views.removeAllViews(R.id.overlay)
        val pkg = app(context, cfg)
        val launch = pkg?.let { MonoIcons.launchIntent(context, it) }
        views.setOnClickPendingIntent(
            R.id.widget_root,
            if (launch != null) PendingIntent.getActivity(context, widgetId * 100, launch, flags) else configIntent(context, widgetId, flags),
        )
    }
}

class AppShortcutWidgetProvider : BaseWidgetProvider(AppShortcutKind)

/**
 * Any number of apps, each a separate icon on a background shape of its own. The icons are laid out in a grid whose
 * columns are whatever makes them biggest for the widget's size and the number of apps, and are spaced evenly (with the
 * same space round the edge) so they never touch.
 */
object AppsBarKind : AppPickKind {
    override val providerClass: Class<*> = AppsBarWidgetProvider::class.java
    override val title = "Apps bar"
    override val description = "Any number of apps, each on a shape you choose."
    override val iconRes = R.drawable.kind_shortcuts
    override val layoutRes = R.layout.widget_folder
    override val defaultConfig = WidgetConfig(roundness = 1f)

    override fun appsOf(cfg: WidgetConfig) = cfg.folder.apps
    override fun withApps(cfg: WidgetConfig, apps: List<String>) = cfg.copy(folder = FolderConfig(apps))

    class Layout(val size: Float, val tiles: List<RectF>)

    /** Space between neighbouring icons as a fraction of an icon. */
    private const val MIN_GAP = 0.126f
    private const val MASK_PX = 96

    fun layout(n: Int, w: Float, h: Float): Layout {
        if (n <= 0) return Layout(0f, emptyList())
        var best = 0f
        var bestCols = 1
        for (c in 1..n) {
            val r = ceil(n / c.toFloat()).toInt()
            val s = min(w / (c + (c + 1) * MIN_GAP), h / (r + (r + 1) * MIN_GAP))
            // equally big: the squarer grid wins
            if (s > best + 0.5f) { best = s; bestCols = c }
        }
        val cols = bestCols
        val rows = ceil(n / cols.toFloat()).toInt()
        val gapY = (h - rows * best) / (rows + 1)
        val tiles = ArrayList<RectF>()
        for (i in 0 until n) {
            val row = i / cols
            val inRow = min(cols, n - row * cols)
            val gapX = (w - inRow * best) / (inRow + 1)
            val x = gapX + (i % cols) * (best + gapX)
            val y = gapY + row * (best + gapY)
            tiles += RectF(x, y, x + best, y + best)
        }
        return Layout(best, tiles)
    }

    private fun apps(context: Context, cfg: WidgetConfig) = cfg.folder.apps.filter { MonoIcons.launchIntent(context, it) != null }

    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        render(context, cfg, widthPx, heightPx, apps(context, cfg).map { it to null })

    /** [entries] pair an app with a stand-in icon for pictures that must not depend on what is installed. */
    fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int, entries: List<Pair<String, Int?>>): Bitmap {
        val w = max(widthPx, 1)
        val h = max(heightPx, 1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val col = Palettes.resolve(context, cfg.palette)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (entries.isEmpty()) {
            paint.color = col.container
            val radius = min(w, h) / 2f
            canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, paint)
            canvas.hint(col, w.toFloat(), h.toFloat(), "Tap to", "choose apps")
            return bmp
        }
        val lay = layout(entries.size, w.toFloat(), h.toFloat())
        entries.forEachIndexed { i, (pkg, iconRes) ->
            val r = lay.tiles[i]
            val shape = BarShapes.byId(cfg.barShapes[pkg] ?: BarShapes.DEFAULT)
            paint.color = col.container
            canvas.drawPath(BarShapes.path(shape.polygon, r), paint)
            if (iconRes != null) {
                androidx.core.content.ContextCompat.getDrawable(context, iconRes)?.mutate()?.let { d ->
                    d.setTint(col.content)
                    val half = r.width() * 0.23f
                    d.setBounds((r.centerX() - half).toInt(), (r.centerY() - half).toInt(), (r.centerX() + half).toInt(), (r.centerY() + half).toInt())
                    d.draw(canvas)
                }
            } else {
                // bigger icons inside the shape, but never past its edge: spiky shapes keep the old size
                val inner = BarShapes.innerRadius(shape.polygon)
                val k = (2.6f * inner).coerceIn(0.72f, 0.88f)
                MonoIcons.draw(context, canvas, pkg, r.centerX(), r.centerY(), r.width() * k, col.content)
            }
        }
        return bmp
    }

    override fun bindClicks(context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float) {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        views.removeAllViews(R.id.overlay)
        val apps = apps(context, cfg)
        if (apps.isEmpty()) {
            views.setOnClickPendingIntent(R.id.widget_root, configIntent(context, widgetId, flags))
            return
        }
        views.setOnClickPendingIntent(R.id.widget_root, null)
        val placer = WidgetPlacer(context, widthDp, heightDp)
        val lay = layout(apps.size, widthDp, heightDp)
        apps.forEachIndexed { i, pkg ->
            val launch = MonoIcons.launchIntent(context, pkg) ?: return@forEachIndexed
            // the highlight while pressed has the shape of the app's background
            val button = RemoteViews(context.packageName, R.layout.widget_hit_shape)
            val mask = Bitmap.createBitmap(MASK_PX, MASK_PX, Bitmap.Config.ARGB_8888)
            val shape = BarShapes.byId(cfg.barShapes[pkg] ?: BarShapes.DEFAULT)
            Canvas(mask).drawPath(
                BarShapes.path(shape.polygon, RectF(0f, 0f, MASK_PX.toFloat(), MASK_PX.toFloat())),
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() },
            )
            button.setImageViewBitmap(R.id.hit_shape, mask)
            button.setContentDescription(R.id.hit_button, MonoIcons.label(context, pkg))
            button.setOnClickPendingIntent(R.id.hit_button, PendingIntent.getActivity(context, widgetId * 100 + i, launch, flags))
            placer.place(views, R.id.overlay, lay.tiles[i], button)
        }
    }
}

class AppsBarWidgetProvider : BaseWidgetProvider(AppsBarKind)
