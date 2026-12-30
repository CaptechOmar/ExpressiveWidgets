package com.captechomar.widgets.widgets

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.captechomar.widgets.R
import com.captechomar.widgets.data.ShortcutItem
import com.captechomar.widgets.data.ShortcutsConfig
import com.captechomar.widgets.data.WidgetConfig
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Which colour a tile of a [SlotKind] widget has. */
enum class Role { BASE, PILL, GREEN, BLUE, RED, STRONG, SOFT, TERT, LIGHT, DEEP, BLUEDARK }

/** One shape of a [SlotKind] widget: where it is, its shape ("stadium" or a [BarShapes] id) and its colour. */
class Tile(val rect: RectF, val shape: String, val role: Role)

/**
 * A widget made of a few separate shapes that each open something. Positions were measured from the reference
 * screenshots (equal tiles with a gap of 0.0772 of the short side, or the bar's 0.2167-high margins) and stretch
 * with the widget. Taps have a pressed highlight in the tile's own shape.
 */
abstract class SlotKind(
    override val providerClass: Class<*>, override val title: String, override val description: String,
) : WidgetKind {
    override val iconRes: Int get() = R.drawable.kind_shortcuts
    override val layoutRes = R.layout.widget_folder
    abstract fun tiles(w: Float, h: Float): List<Tile>

    /** A shape drawn behind the tiles that does nothing when tapped (the search bar). */
    open fun background(w: Float, h: Float): Tile? = null

    /** The icon of each tile, by [com.captechomar.widgets.data.ShortcutIcons] id; null for none. */
    abstract fun iconIds(cfg: WidgetConfig): List<String?>

    /** What tile [index] opens when no action was picked for it. */
    abstract fun launchers(context: Context, index: Int): List<Intent>

    /** True when a start that silently does nothing should fall through to the next launcher (checked by watching for the page to lose focus). */
    open fun verifyLaunch(index: Int): Boolean = false

    /** True when the icons and actions can be changed in the settings. */
    open val customizable: Boolean get() = true

    /** The text drawn on the first tile, if any. */
    open val label: String? get() = null

    fun itemsOf(items: List<String>) = ShortcutsConfig(items.map { ShortcutItem(it) })

    /** Fill of a tile and the colour of what is drawn on it. On the wallpaper palette these are the exact shades of the references. */
    internal fun look(context: Context, role: Role, col: WidgetColors, palette: String, adaptive: Boolean = false): Pair<Int, Int> {
        val dark = Palettes.isDark(context)
        if (adaptive) when (role) {
            // colours made from the cover define only container, track and content; these roles are built from them
            Role.LIGHT -> return col.content to col.container
            Role.DEEP, Role.BLUEDARK -> return col.track to col.content
            Role.BASE -> return col.container to col.content
            else -> Unit
        }
        if (!adaptive && Palettes.isMaterialYou(context, palette)) {
            fun sys(id: Int) = context.getColor(id)
            return when (role) {
                Role.BASE -> col.container to col.accentText
                Role.PILL -> ColorUtils.blendARGB(col.container, col.content, 0.14f) to col.content
                Role.GREEN -> sys(android.R.color.system_accent1_300) to col.face
                Role.BLUE -> sys(android.R.color.system_accent3_300) to col.face
                Role.RED -> RED to col.face
                // the app's own tertiary colour, as on the Shortcuts card in the widget list
                Role.TERT ->
                    appScheme(context, dark).let { it.tertiary.toArgb() to it.onTertiary.toArgb() }
                Role.LIGHT -> col.accentText to col.container
                Role.DEEP ->
                    if (dark) sys(android.R.color.system_accent1_800) to sys(android.R.color.system_accent1_200)
                    else sys(android.R.color.system_accent1_200) to sys(android.R.color.system_accent1_900)
                Role.BLUEDARK ->
                    if (dark) sys(android.R.color.system_accent3_800) to sys(android.R.color.system_accent3_100)
                    else sys(android.R.color.system_accent3_200) to sys(android.R.color.system_accent3_900)
                Role.STRONG ->
                    if (dark) sys(android.R.color.system_accent1_600) to sys(android.R.color.system_accent1_200)
                    else sys(android.R.color.system_accent1_300) to sys(android.R.color.system_accent1_900)
                Role.SOFT -> sys(android.R.color.system_accent1_100) to sys(if (dark) android.R.color.system_accent1_700 else android.R.color.system_accent1_800)
            }
        }
        return when (role) {
            Role.BASE -> col.container to col.accentText
            Role.PILL -> ColorUtils.blendARGB(col.container, col.content, 0.14f) to col.content
            Role.GREEN, Role.STRONG -> col.bar to col.onBar
            Role.BLUE -> col.soft to col.face
            Role.RED -> RED to col.face
            Role.SOFT, Role.TERT -> col.accent to col.onAccent
            Role.LIGHT -> col.accentText to col.container
            Role.DEEP, Role.BLUEDARK -> col.container to col.accentText
        }
    }

    /** Diamond and cookie outlines traced from the references: a radius that varies round the centre. */
    internal fun path(tile: Tile, r: RectF): Path = when (tile.shape) {
        "stadium" -> Path().apply {
            val k = min(r.width(), r.height()) / 2f
            addRoundRect(r, k, k, Path.Direction.CW)
        }
        "card19" -> Path().apply {
            val k = min(r.width(), r.height()) * 0.19f
            addRoundRect(r, k, k, Path.Direction.CW)
        }
        "rsquare" -> Path().apply {
            val k = min(r.width(), r.height()) * 0.26f
            addRoundRect(r, k, k, Path.Direction.CW)
        }
        "card" -> Path().apply {
            val k = min(r.width(), r.height()) * 0.14f
            addRoundRect(r, k, k, Path.Direction.CW)
        }
        "diamond" -> polar(r) { a -> 1f + 0.0793f * cos(4 * a) - 0.004f * cos(12 * a) }
        // the music widgets' scalloped circle, measured from the reference: 12 lobes, 3.35 % deep
        "scallop" -> polar(r) { a -> 1f + 0.0335f * cos(12 * a) }
        "cookie" -> polar(r) { a -> 1f + 0.0607f * cos(8 * a) - 0.0045f * cos(16 * a) }
        else -> BarShapes.path(BarShapes.byId(tile.shape).polygon, r)
    }

    private fun polar(r: RectF, radius: (Float) -> Float): Path {
        val n = 360
        val rs = FloatArray(n) { radius((it * 2 * Math.PI / n).toFloat()) }
        val k = min(r.width(), r.height()) / 2f / rs.max()
        return Path().apply {
            for (i in 0 until n) {
                val a = (i * 2 * Math.PI / n).toFloat()
                val x = r.centerX() + rs[i] * k * cos(a)
                val y = r.centerY() + rs[i] * k * sin(a)
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }

    open override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap {
        val w = max(widthPx, 1)
        val h = max(heightPx, 1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val col = Palettes.resolve(context, cfg.palette)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val tiles = tiles(w.toFloat(), h.toFloat())
        val icons = iconIds(cfg)
        background(w.toFloat(), h.toFloat())?.let { b ->
            paint.color = look(context, b.role, col, cfg.palette).first
            canvas.drawPath(path(b, b.rect), paint)
        }
        tiles.forEachIndexed { i, t ->
            val (fill, ink) = look(context, t.role, col, cfg.palette)
            paint.color = fill
            canvas.drawPath(path(t, t.rect), paint)
            val text = if (i == 0) label else null
            if (text != null) {
                paint.color = ink
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                paint.textSize = t.rect.height() * 0.34f
                val tw = paint.measureText(text)
                if (tw > t.rect.width() * 0.86f) paint.textSize *= t.rect.width() * 0.86f / tw
                canvas.drawText(text, t.rect.centerX(), t.rect.centerY() - (paint.ascent() + paint.descent()) / 2f, paint)
            } else {
                icons.getOrNull(i)?.let { ShortcutsRenderer.drawIcon(context, canvas, it, true, ink, t.rect) }
            }
        }
        return bmp
    }

    /** A picture of tile [t] in white, used for its pressed highlight. */
    internal fun mask(t: Tile): Bitmap {
        val ratio = t.rect.width() / t.rect.height()
        val bw = if (ratio >= 1f) 128 else max((128 * ratio).toInt(), 8)
        val bh = if (ratio >= 1f) max((128 / ratio).toInt(), 8) else 128
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawPath(path(t, RectF(0f, 0f, bw.toFloat(), bh.toFloat())), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() })
        return bmp
    }

    open override fun bindClicks(context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float) {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        views.removeAllViews(R.id.overlay)
        val placer = WidgetPlacer(context, widthDp, heightDp)
        tiles(widthDp, heightDp).forEachIndexed { i, t ->
            val button = RemoteViews(context.packageName, R.layout.widget_hit_shape)
            button.setImageViewBitmap(R.id.hit_shape, mask(t))
            // a screenless page gives a haptic tick, then opens what the tile points at
            val tap = Intent(context, com.captechomar.widgets.ui.ShortcutTapActivity::class.java)
                .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .putExtra("index", i)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            button.setOnClickPendingIntent(R.id.hit_button, PendingIntent.getActivity(context, widgetId * 10 + i, tap, flags))
            placer.place(views, R.id.overlay, t.rect, button)
        }
    }
}

private val RED = 0xFFE46660.toInt()

/** The colour scheme the app itself shows, so a tile can match the cards in the widget list exactly. */
private fun appScheme(context: Context, dark: Boolean) =
    if (dark) androidx.compose.material3.dynamicDarkColorScheme(context) else androidx.compose.material3.dynamicLightColorScheme(context)


/** The apps the default buttons open. */
object SearchIntents {
    private const val GOOGLE = "com.google.android.googlequicksearchbox"
    private const val GEMINI = "com.google.android.apps.bard"
    private const val FRESH = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK

    private fun launch(context: Context, pkg: String): Intent? = context.packageManager.getLaunchIntentForPackage(pkg)

    /** Search apps that are offered first when the search pill is tapped. */
    val searchApps = listOf(
        GOOGLE, "com.duckduckgo.mobile.android", "ai.perplexity.app.android", "com.brave.browser",
        "com.openai.chatgpt", "com.microsoft.bing", "org.mozilla.firefox", "com.android.chrome",
    )

    /** An app that can search: what it is called, its icon, and the intent that opens it. */
    class Candidate(val key: String, val label: String, val icon: android.graphics.drawable.Drawable, val intent: Intent)

    /** Every app that can search: the ones that take a web search, then the known search apps that don't. */
    fun candidates(context: Context): List<Candidate> {
        val pm = context.packageManager
        val out = LinkedHashMap<String, Candidate>()
        fun add(pkg: String, label: CharSequence, icon: android.graphics.drawable.Drawable, intent: Intent) {
            out.getOrPut(pkg) { Candidate(pkg, label.toString(), icon, intent) }
        }
        try {
            // known search apps first, in their order
            val handlers = pm.queryIntentActivities(Intent(Intent.ACTION_WEB_SEARCH), 0).associateBy { it.activityInfo.packageName }
            for (pkg in searchApps) {
                val h = handlers[pkg]
                if (h != null) add(pkg, h.loadLabel(pm), h.loadIcon(pm), Intent(Intent.ACTION_WEB_SEARCH).setClassName(pkg, h.activityInfo.name))
                else launch(context, pkg)?.let { l ->
                    val info = pm.getApplicationInfo(pkg, 0)
                    add(pkg, info.loadLabel(pm), info.loadIcon(pm), l)
                }
            }
            handlers.forEach { (pkg, h) ->
                add(pkg, h.loadLabel(pm), h.loadIcon(pm), Intent(Intent.ACTION_WEB_SEARCH).setClassName(pkg, h.activityInfo.name))
            }
        } catch (_: Throwable) {
        }
        return out.values.toList()
    }

    private fun prefs(context: Context) = context.getSharedPreferences("search_default", Context.MODE_PRIVATE)

    /** The app the user chose to always search with, or null to ask each time (also when it is no longer installed). */
    fun defaultCandidate(context: Context): Candidate? {
        val key = prefs(context).getString("pkg", null) ?: return null
        val found = candidates(context).firstOrNull { it.key == key }
        if (found == null) prefs(context).edit().remove("pkg").apply()
        return found
    }

    fun setDefault(context: Context, key: String?) {
        prefs(context).edit().apply { if (key == null) remove("pkg") else putString("pkg", key) }.apply()
    }

    /** The chosen search app, or our own list of search apps to choose from (where one can be made the default). */
    fun search(context: Context): List<Intent> =
        defaultCandidate(context)?.let { listOf(it.intent) }
            ?: listOf(Intent(context, com.captechomar.widgets.ui.SearchPickActivity::class.java))

    /** The assistant overlay first (the one the power button opens), then Gemini, then Google's AI Mode. */
    fun assistant(context: Context): List<Intent> = listOfNotNull(
        Intent(Intent.ACTION_ASSIST),
        Intent("android.intent.action.VOICE_ASSIST"),
        launch(context, GEMINI),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?udm=50")).setPackage(GOOGLE).addFlags(FRESH),
    )

    fun voice(): List<Intent> = listOf(Intent(Intent.ACTION_VOICE_COMMAND), Intent(Intent.ACTION_ASSIST))

    /** The Lens app; the Google app (17.82) ignores links to its own Lens from other apps, so if Lens isn't installed its Play Store page opens. */
    fun lens(context: Context): List<Intent> = listOfNotNull(
        launch(context, "com.google.ar.lens"),
        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.ar.lens")).setPackage("com.android.vending"),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.google.ar.lens")),
    )

    private fun defaultBrowser(context: Context): String? {
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        return try {
            val def = pm.resolveActivity(probe, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            if (def != null && def != "android" && !def.startsWith("com.android.internal")) def
            else pm.queryIntentActivities(probe, 0).firstOrNull()?.activityInfo?.packageName
        } catch (_: Throwable) {
            null
        }
    }

    /** An incognito tab in the default browser. Chrome-family browsers have an exported "new incognito tab" launcher. */
    fun incognito(context: Context): List<Intent> {
        val page = Uri.parse("https://www.google.com")
        val pkg = defaultBrowser(context)
        val list = ArrayList<Intent>()
        if (pkg != null) {
            if (pkg.startsWith("org.mozilla.")) {
                list += Intent(Intent.ACTION_VIEW, page).setPackage(pkg).putExtra("private_browsing_mode", true)
            } else {
                val action = "org.chromium.chrome.browser.incognito.OPEN_PRIVATE_TAB"
                list += Intent(action).setPackage(pkg).addFlags(FRESH)
                for (cls in listOf("org.chromium.chrome.browser.incognito.IncognitoTabLauncher", "org.chromium.chrome.browser.incognito.IncognitoLauncherActivity", "com.google.android.apps.chrome.incognito.IncognitoTabLauncher")) {
                    list += Intent(action).setClassName(pkg, cls).addFlags(FRESH)
                }
            }
        }
        list += Intent(Intent.ACTION_VIEW, page)
        return list
    }
}

private fun equalCells(w: Float, h: Float): Triple<Float, Float, Float> {
    val g = 0.0772f * min(w, h)
    return Triple(g, (w - g) / 2f, (h - g) / 2f)
}

/** The Search widget: a search pill and three round buttons (assistant, incognito, Lens), measured from the reference. */
object SearchBarKind : SlotKind(SearchBarWidgetProvider::class.java, "Search", "A search bar with assistant, incognito and Lens buttons.") {
    override val defaultConfig = WidgetConfig(roundness = 1f)
    override val customizable = false
    override val label = "Search"

    /** The bar keeps the reference's proportions (588 x 120) and sits in the middle when the widget is taller. */
    private fun bar(w: Float, h: Float): RectF {
        val bh = min(h, w / (588f / 120f))
        return RectF(0f, (h - bh) / 2f, w, (h + bh) / 2f)
    }

    override fun background(w: Float, h: Float) = Tile(bar(w, h), "stadium", Role.BASE)

    override fun tiles(w: Float, h: Float): List<Tile> {
        val b = bar(w, h)
        val bh = b.height()
        val p = 0.2167f * bh
        val d = 0.5667f * bh
        val gc = 0.2042f * bh
        val top = b.top + p
        val bottom = b.bottom - p
        val c3 = RectF(w - p - d, top, w - p, bottom)
        val c2 = RectF(c3.left - gc - d, top, c3.left - gc, bottom)
        val c1 = RectF(c2.left - gc - d, top, c2.left - gc, bottom)
        val avail = max(c1.left - p, d)
        val pillW = min(0.73f * avail, max(avail - gc, d))
        return listOf(
            Tile(RectF(p, top, p + pillW, bottom), "stadium", Role.PILL),
            Tile(c1, "circle", Role.GREEN), Tile(c2, "circle", Role.BLUE), Tile(c3, "circle", Role.RED),
        )
    }

    override fun verifyLaunch(index: Int) = index == 1

    override fun iconIds(cfg: WidgetConfig) = listOf(null, "g:sparkle", "g:incognito", "g:lens")

    override fun launchers(context: Context, index: Int) = when (index) {
        0 -> SearchIntents.search(context)
        1 -> SearchIntents.assistant(context)
        2 -> SearchIntents.incognito(context)
        else -> SearchIntents.lens(context)
    }
}

/** What a tile with no action picked opens, by the job its default icon stands for. */
private fun tileLaunchers(context: Context, job: String) = when (job) {
    "search" -> SearchIntents.search(context)
    "voice" -> SearchIntents.voice()
    else -> SearchIntents.lens(context)
}

/** Two columns of tiles: a tall pill on the left, a diamond and a cookie on the right. */
object TilesTallKind : SlotKind(TilesTallWidgetProvider::class.java, "Quick tiles", "A tall pill, a diamond and a cookie, each opening what you choose.") {
    override val defaultConfig = WidgetConfig(roundness = 1f, shortcuts = ShortcutsConfig(listOf("lucide:search", "g:waveform", "g:lens").map { ShortcutItem(it) }))
    private val jobs = listOf("search", "voice", "lens")

    override fun tiles(w: Float, h: Float): List<Tile> {
        val (g, cw, ch) = equalCells(w, h)
        return listOf(
            Tile(RectF(0f, 0f, cw, h), "stadium", Role.STRONG),
            Tile(RectF(cw + g, 0f, w, ch), "diamond", Role.TERT),
            Tile(RectF(cw + g, ch + g, w, h), "cookie", Role.SOFT),
        )
    }

    override fun iconIds(cfg: WidgetConfig) = cfg.shortcuts.items.map { it.icon }
    override fun launchers(context: Context, index: Int) = tileLaunchers(context, jobs.getOrElse(index) { "lens" })
}

/** A diamond-free variant: a circle and a cookie on top and a wide pill underneath. */
object TilesWideKind : SlotKind(TilesWideWidgetProvider::class.java, "Quick tiles wide", "A circle, a cookie and a wide pill, each opening what you choose.") {
    override val defaultConfig = WidgetConfig(roundness = 1f, shortcuts = ShortcutsConfig(listOf("g:waveform", "g:lens", "lucide:search").map { ShortcutItem(it) }))
    private val jobs = listOf("voice", "lens", "search")

    override fun tiles(w: Float, h: Float): List<Tile> {
        val (g, cw, ch) = equalCells(w, h)
        return listOf(
            Tile(RectF(0f, 0f, cw, ch), "circle", Role.TERT),
            Tile(RectF(cw + g, 0f, w, ch), "cookie", Role.SOFT),
            Tile(RectF(0f, ch + g, w, h), "stadium", Role.STRONG),
        )
    }

    override fun iconIds(cfg: WidgetConfig) = cfg.shortcuts.items.map { it.icon }
    override fun launchers(context: Context, index: Int) = tileLaunchers(context, jobs.getOrElse(index) { "lens" })
}

class SearchBarWidgetProvider : BaseWidgetProvider(SearchBarKind)
class TilesTallWidgetProvider : BaseWidgetProvider(TilesTallKind)
class TilesWideWidgetProvider : BaseWidgetProvider(TilesWideKind)
