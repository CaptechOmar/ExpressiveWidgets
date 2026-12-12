package com.captechomar.widgets.widgets

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.captechomar.widgets.R
import com.captechomar.widgets.data.WidgetConfig
import com.captechomar.widgets.music.ArtFallback
import com.captechomar.widgets.music.MusicState
import com.captechomar.widgets.music.MusicStore
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** What tapping a tile of a music layout does. */
enum class Part { NONE, ART, PLAY, BAND, PREV, NEXT }

/** One shape of a music layout. A tile that is not [visible] only takes taps (and shows its glyph). */
class MTile(val tile: Tile, val part: Part, val visible: Boolean = true)

/**
 * The square music layouts (blob, band, duo and player). Shapes and spacing were measured from the reference
 * pictures: a 2 x 2 grid with a gap of 0.082 of the side, scalloped circles with 12 lobes 3.35 % deep, and the
 * Material You shades of the palette. Everything is laid out in a square in the middle of the widget.
 */
abstract class MusicTilesKind(
    providerClass: Class<*>, title: String, description: String,
) : SlotKind(providerClass, title, description) {
    override val iconRes = R.drawable.kind_music
    override val customizable = false
    override val needsNotificationAccess = true
    override val supportsArt = true
    override val defaultConfig = WidgetConfig(roundness = 1f, artRoundness = 1f, artColors = false)

    /** The tiles in a square of side [s] whose corner is at 0,0, drawn in this order. */
    abstract fun layout(s: Float): List<MTile>

    /** With colours from the album art, a layout can give a tile the colours of another role. */
    open fun adaptiveRole(role: Role): Role = role


    /** Extra drawing on top of the tiles (the player's progress line and time). */
    open fun drawExtras(context: Context, canvas: Canvas, s: Float, state: MusicState?, cfg: WidgetConfig, ink: (Role) -> Pair<Int, Int>) {}

    /** The text on the band tile, for layouts that have one. */
    open val hasBandText: Boolean get() = false

    /** Tapping the empty parts of the widget opens the player that is playing. */
    open val blankOpensPlayer: Boolean get() = false

    /** Tapping the band opens the player instead of playing and pausing (the card with the title on its cover). */
    open val bandOpensPlayer: Boolean get() = false

    /** Only the blob layout lets the shape of its scalloped circles be changed in the settings. */
    open val shapeable: Boolean get() = false

    /** Width over height of the layout; it sits in the middle of the widget at the largest size that fits. */
    open val aspect: Float get() = 1f

    private fun box(w: Float, h: Float): RectF {
        val bw = min(w, h * aspect)
        val bh = bw / aspect
        return RectF((w - bw) / 2f, (h - bh) / 2f, (w + bw) / 2f, (h + bh) / 2f)
    }

    /** Drawn under the tiles (a tilted pill, say), in the layout's own coordinates. */
    /** How many tiles are drawn before [drawUnder] (a card goes first, then the tilted pill, then the buttons). */
    open val underAfter: Int get() = 0

    open fun drawUnder(context: Context, canvas: Canvas, s: Float, state: MusicState?, cfg: WidgetConfig, ink: (Role) -> Pair<Int, Int>) {}

    protected fun text(canvas: Canvas, str: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean, align: Paint.Align, maxWidth: Float, shadow: Boolean = false) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = color
        p.textAlign = align
        p.typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        p.textSize = size
        if (shadow) p.setShadowLayer(size * 0.25f, 0f, 0f, 0x99000000.toInt())
        var shown = str
        while (shown.length > 3 && p.measureText(shown) > maxWidth) shown = shown.dropLast(2)
        if (shown != str) shown = shown.trimEnd() + "…"
        canvas.drawText(shown, x, y - (p.ascent() + p.descent()) / 2f, p)
    }

    private fun placed(w: Float, h: Float, cfg: WidgetConfig? = null): List<MTile> {
        val b = box(w, h)
        return layout(b.width()).map { m ->
            val r = RectF(m.tile.rect).apply { offset(b.left, b.top) }
            // the scalloped circles take the shape picked in the settings
            val shape = if (m.tile.shape == "scallop" && cfg != null && shapeable) cfg.cookieShape else m.tile.shape
            MTile(Tile(r, shape, m.tile.role), m.part, m.visible)
        }
    }

    override fun tiles(w: Float, h: Float): List<Tile> = placed(w, h).map { it.tile }
    override fun iconIds(cfg: WidgetConfig): List<String?> = emptyList()
    override fun launchers(context: Context, index: Int): List<Intent> = emptyList()

    override fun render(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int): Bitmap =
        draw(context, cfg, widthPx, heightPx, MusicStore.load(context))

    /** The picture on the Music page: a sample time when no track is known. */
    fun renderPreview(context: Context, cfg: WidgetConfig, w: Int, h: Int): Bitmap {
        val live = MusicStore.load(context)
        val base = if (live != null && live.durationMs > 0) live
        else (live ?: MusicState("", "", null, false, null)).copy(positionMs = 125_000L, durationMs = 204_000L)
        val state = base.copy(title = base.title.ifBlank { "Seasons" }, artist = base.artist.ifBlank { "Rival" })
        return draw(context, cfg, w, h, state)
    }

    private fun draw(context: Context, cfg: WidgetConfig, widthPx: Int, heightPx: Int, state: MusicState?): Bitmap {
        val w = max(widthPx, 1)
        val h = max(heightPx, 1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val art = state?.art ?: ArtFallback.load(context, cfg.noArtMode)
        val adaptive = cfg.artColors && art != null
        val col = if (adaptive) ArtColors.fromArt(art!!, Palettes.isDark(context)) else Palettes.resolve(context, cfg.palette)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val playing = state?.playing == true
        val tiles = placed(w.toFloat(), h.toFloat(), cfg)
        val origin = box(w.toFloat(), h.toFloat())
        val s = origin.width()
        canvas.save()
        canvas.translate(origin.left, origin.top)
        canvas.restore()
        val under = { canvas.save(); canvas.translate(origin.left, origin.top); drawUnder(context, canvas, s, state?.copy(art = art), cfg) { role -> look(context, role, col, cfg.palette, adaptive) }; canvas.restore() }
        if (underAfter == 0) under()

        tiles.forEachIndexed { index, m ->
            if (index == underAfter && underAfter > 0) under()
            val t = m.tile
            val (fill, ink) = look(context, if (adaptive) adaptiveRole(t.role) else t.role, col, cfg.palette, adaptive)
            val p: Path = path(t, t.rect)
            if (m.visible) {
                paint.color = fill
                canvas.drawPath(p, paint)
            }
            when (m.part) {
                Part.ART -> if (m.visible) drawArt(context, canvas, art, p, t.rect, col, fill, ink)
                // the cover fills the whole band, with a light scrim so the controls on it read
                Part.BAND -> {
                    drawArt(context, canvas, art, p, t.rect, col, fill, ink)
                    if (art != null) {
                        paint.color = 0x59000000
                        canvas.drawPath(p, paint)
                    }
                }
                Part.PLAY -> drawGlyph(context, canvas, if (playing) R.drawable.ic_pause else R.drawable.ic_play, t.rect, ink, t.shape, glyphScale(t.shape))
                Part.PREV -> drawGlyph(context, canvas, R.drawable.ic_skip_previous, t.rect, ink, t.shape, glyphScale(t.shape))
                Part.NEXT -> drawGlyph(context, canvas, R.drawable.ic_skip_next, t.rect, ink, t.shape, glyphScale(t.shape))
                Part.NONE -> Unit
            }
        }
        canvas.save()
        canvas.translate(origin.left, origin.top)
        drawExtras(context, canvas, s, state?.copy(art = art), cfg) { role -> look(context, role, col, cfg.palette, adaptive) }
        canvas.restore()
        return bmp
    }

    /** Keeps a glyph inside spiky or narrow shapes. */
    private fun glyphScale(shape: String): Float {
        val e = BarShapes.all.firstOrNull { it.id == shape } ?: return 0.5f
        return 0.5f * min(1f, BarShapes.innerRadius(e.polygon) / 0.46f)
    }

    protected fun drawArt(context: Context, canvas: Canvas, art: Bitmap?, shape: Path, r: RectF, col: WidgetColors, fill: Int, ink: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (art != null) {
            val shader = BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val side = max(r.width(), r.height())
            val scale = max(r.width() / art.width, r.height() / art.height).coerceAtLeast(side / max(art.width, art.height) * 0f)
            val m = Matrix()
            m.setScale(scale, scale)
            m.postTranslate(r.left + (r.width() - art.width * scale) / 2f, r.top + (r.height() - art.height * scale) / 2f)
            shader.setLocalMatrix(m)
            paint.shader = shader
            canvas.drawPath(shape, paint)
        } else {
            // no cover: the tile's own colour with a headphones glyph
            drawGlyph(context, canvas, R.drawable.ms_headphones_fill, r, ink, "circle", 0.42f)
        }
    }

    protected fun drawGlyph(context: Context, canvas: Canvas, @DrawableRes res: Int, r: RectF, color: Int, shape: String, scale: Float = 0.5f) {
        val d = ContextCompat.getDrawable(context, res)?.mutate() ?: return
        d.setTint(color)
        val size = min(r.width(), r.height()) * scale
        d.setBounds(
            (r.centerX() - size / 2f).toInt(), (r.centerY() - size / 2f).toInt(),
            (r.centerX() + size / 2f).toInt(), (r.centerY() + size / 2f).toInt(),
        )
        d.draw(canvas)
    }

    override fun bindClicks(context: Context, views: RemoteViews, widgetId: Int, cfg: WidgetConfig, widthDp: Float, heightDp: Float) {
        views.removeAllViews(R.id.overlay)
        if (blankOpensPlayer) views.setOnClickPendingIntent(R.id.widget_root, openPlayer(context, widgetId, 19))
        val placer = WidgetPlacer(context, widthDp, heightDp)
        placed(widthDp, heightDp, cfg).forEachIndexed { i, m ->
            val tap = when (m.part) {
                Part.BAND -> if (bandOpensPlayer) openPlayer(context, widgetId, i) else mediaAction(context, MediaActionReceiver.ACTION_PLAY_PAUSE, widgetId, i)
                Part.PLAY -> mediaAction(context, MediaActionReceiver.ACTION_PLAY_PAUSE, widgetId, i)
                Part.PREV -> mediaAction(context, MediaActionReceiver.ACTION_PREVIOUS, widgetId, i)
                Part.NEXT -> mediaAction(context, MediaActionReceiver.ACTION_NEXT, widgetId, i)
                Part.ART -> openPlayer(context, widgetId, i)
                Part.NONE -> null
            } ?: return@forEachIndexed
            val button = RemoteViews(context.packageName, R.layout.widget_hit_shape)
            button.setImageViewBitmap(R.id.hit_shape, mask(m.tile))
            button.setOnClickPendingIntent(R.id.hit_button, tap)
            placer.place(views, R.id.overlay, m.tile.rect, button)
        }
    }

    private fun mediaAction(context: Context, action: String, widgetId: Int, index: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, widgetId * 20 + index, Intent(context, MediaActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** Opens the player that is playing, or this app when nothing is known yet. */
    private fun openPlayer(context: Context, widgetId: Int, index: Int): PendingIntent {
        val pkg = MusicStore.load(context)?.packageName
        val launch = pkg?.let { context.packageManager.getLaunchIntentForPackage(it) }
        return if (launch != null) PendingIntent.getActivity(context, widgetId * 20 + index, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        else openAppIntent(context, widgetId * 20 + index)
    }

    protected companion object {
        const val GAP = 0.082f
        fun pad(r: RectF, f: Float) = RectF(r.left + f, r.top + f, r.right - f, r.bottom - f)
    }
}

/** A scalloped circle with the cover, a pill with previous and next on it and a play circle (first picture). */
object MusicBlobKind : MusicTilesKind(MusicBlobWidgetProvider::class.java, "Music blob", "A scalloped cover with previous, next and play on top.") {
    override val shapeable = true

    override fun layout(s: Float): List<MTile> {
        val pill = RectF(0.507f * s, 0.056f * s, 0.948f * s, 0.280f * s)
        val mid = pill.centerX()
        return listOf(
            MTile(Tile(RectF(0f, 0f, s, s), "scallop", Role.BASE), Part.ART),
            MTile(Tile(pill, "stadium", Role.GREEN), Part.NONE),
            MTile(Tile(RectF(pill.left, pill.top, mid, pill.bottom), "stadium", Role.GREEN), Part.PREV, visible = false),
            MTile(Tile(RectF(mid, pill.top, pill.right, pill.bottom), "stadium", Role.GREEN), Part.NEXT, visible = false),
            MTile(Tile(RectF(0.052f * s, 0.634f * s, 0.382f * s, 0.951f * s).square(), "circle", Role.BLUE), Part.PLAY),
        )
    }
}

/** A wide band with the cover and play on top, previous and next as scalloped circles under it (second picture). */
object MusicBandKind : MusicTilesKind(MusicBandWidgetProvider::class.java, "Music band", "A wide play band with previous and next under it.") {
    override fun layout(s: Float): List<MTile> {
        val g = GAP * s
        val c = (s - g) / 2f
        return listOf(
            MTile(Tile(RectF(0f, 0f, s, c), "stadium", Role.BASE), Part.BAND),
            MTile(Tile(RectF(0f, c + g, c, s), "scallop", Role.BLUE), Part.PREV),
            MTile(Tile(RectF(c + g, c + g, s, s), "scallop", Role.BLUE), Part.NEXT),
        )
    }

    override fun drawExtras(context: Context, canvas: Canvas, s: Float, state: MusicState?, cfg: WidgetConfig, ink: (Role) -> Pair<Int, Int>) {
        // the big outlined play (or pause) of the reference, bare on the cover and right of the middle
        val c = (s - GAP * s) / 2f
        val d = c * 0.8f
        val r = RectF(s / 2f - d / 2f, c / 2f - d / 2f, s / 2f + d / 2f, c / 2f + d / 2f)
        val adaptive = cfg.artColors && state?.art != null
        val color = if (adaptive) ink(Role.BLUE).first else if (state?.art != null) 0xFFFFFFFF.toInt() else ink(Role.BASE).second
        drawGlyph(context, canvas, if (state?.playing == true) R.drawable.ic_pause else R.drawable.ic_play, r, color, "circle", 1f)
    }
}

/** Cover in a circle, play in a green circle, previous and next as scalloped circles (third picture). */
object MusicDuoKind : MusicTilesKind(MusicDuoWidgetProvider::class.java, "Music duo", "Cover and play on top, previous and next under them.") {
    override fun layout(s: Float): List<MTile> {
        val g = GAP * s
        val c = (s - g) / 2f
        return listOf(
            MTile(Tile(RectF(0f, 0f, c, c), "circle", Role.BASE), Part.ART),
            MTile(Tile(RectF(c + g, 0f, s, c), "circle", Role.GREEN), Part.PLAY),
            MTile(Tile(RectF(0f, c + g, c, s), "scallop", Role.BLUE), Part.PREV),
            MTile(Tile(RectF(c + g, c + g, s, s), "scallop", Role.BLUE), Part.NEXT),
        )
    }
}

/** A card with a play band, previous, play and next buttons, a wavy progress line and the time (fourth picture). */
object MusicPlayerKind : MusicTilesKind(MusicPlayerWidgetProvider::class.java, "Music player", "A card with the controls, progress and time.") {
    // with colours from the album art the play button matches previous and next, so it can't vanish into the card
    override fun adaptiveRole(role: Role) = if (role == Role.GREEN) Role.BLUE else role
    override val blankOpensPlayer get() = true
    override val bandOpensPlayer get() = true

    override fun layout(s: Float): List<MTile> {
        fun circle(cx: Float, cy: Float, d: Float) = RectF(cx - d / 2f, cy - d / 2f, cx + d / 2f, cy + d / 2f)
        val cy = 0.638f * s
        return listOf(
            MTile(Tile(RectF(0f, 0f, s, s), "card", Role.BASE), Part.NONE),
            MTile(Tile(RectF(0.066f * s, 0.077f * s, 0.926f * s, 0.483f * s), "stadium", Role.PILL), Part.BAND),
            MTile(Tile(circle(0.279f * s, cy, 0.144f * s), "circle", Role.BLUE), Part.PREV),
            MTile(Tile(circle(0.498f * s, cy, 0.185f * s), "scallop", Role.GREEN), Part.PLAY),
            MTile(Tile(circle(0.718f * s, cy, 0.144f * s), "circle", Role.BLUE), Part.NEXT),
        )
    }

    private fun clock(ms: Long): String {
        val t = (ms / 1000).coerceAtLeast(0)
        return "${t / 60}:${(t % 60).toString().padStart(2, '0')}"
    }

    override fun drawExtras(context: Context, canvas: Canvas, s: Float, state: MusicState?, cfg: WidgetConfig, ink: (Role) -> Pair<Int, Int>) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val band = RectF(0.066f * s, 0.077f * s, 0.926f * s, 0.483f * s)
        val (bandFill, bandInk) = ink(Role.PILL)
        val adaptive = cfg.artColors && state?.art != null
        val accent = if (adaptive) ink(Role.BLUE).first else ink(Role.BASE).second
        // "Tap to play" or the title, centred on the cover that fills the band
        paint.color = if (state?.art != null) 0xFFFFFFFF.toInt() else bandInk
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        paint.textSize = s * 0.066f
        if (state?.art != null) paint.setShadowLayer(s * 0.012f, 0f, 0f, 0x99000000.toInt())
        val label = state?.title?.takeIf { it.isNotBlank() } ?: "Tap to play"
        val room = band.width() * 0.8f
        var shown = label
        while (shown.length > 3 && paint.measureText(shown) > room) shown = shown.dropLast(2)
        if (shown != label) shown = shown.trimEnd() + "…"
        canvas.drawText(shown, band.centerX(), band.centerY() - (paint.ascent() + paint.descent()) / 2f, paint)
        paint.clearShadowLayer()

        // wavy progress up to the thumb, a plain track after it
        val x0 = 0.11f * s
        val x1 = 0.874f * s
        val y = 0.815f * s
        val pos = state?.positionNow() ?: 0L
        val dur = state?.durationMs ?: 0L
        val f = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val tx = x0 + (x1 - x0) * f
        val stroke = s * 0.014f
        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND
            color = ColorUtilsBlend.track(ink(Role.BASE).first, accent)
        }
        canvas.drawLine(tx, y, x1, y, track)
        val line = Paint(track).apply { color = accent }
        val wave = Path()
        val amp = s * 0.012f
        val lam = s * 0.07f
        var x = x0
        wave.moveTo(x0, y)
        while (x < tx) {
            x = min(x + 1f, tx)
            wave.lineTo(x, y + amp * sin(2.0 * PI * (x - x0) / lam).toFloat())
        }
        canvas.drawPath(wave, line)
        paint.color = accent
        paint.color = accent
        canvas.drawCircle(tx, y, s * 0.022f, paint)

        paint.textSize = s * 0.058f
        paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        canvas.drawText("${clock(pos)} / ${clock(dur)}", s * 0.5f, 0.935f * s - (paint.ascent() + paint.descent()) / 2f, paint)
    }
}

private fun RectF.square(): RectF {
    val d = min(width(), height())
    return RectF(centerX() - d / 2f, centerY() - d / 2f, centerX() + d / 2f, centerY() + d / 2f)
}

/** A colour between a tile and its ink, for the quiet parts (a cover placeholder, the unplayed track). */
private object ColorUtilsBlend {
    fun track(base: Int, ink: Int): Int = androidx.core.graphics.ColorUtils.blendARGB(base, ink, 0.22f)
}

private fun circleAt(cx: Float, cy: Float, d: Float) = RectF(cx - d / 2f, cy - d / 2f, cx + d / 2f, cy + d / 2f)

private fun Canvas.tilted(cx: Float, cy: Float, degrees: Float, draw: Canvas.() -> Unit) {
    save()
    rotate(degrees, cx, cy)
    draw()
    restore()
}

private fun Canvas.fillPill(rect: RectF, color: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    drawRoundRect(rect, min(rect.width(), rect.height()) / 2f, min(rect.width(), rect.height()) / 2f, p)
}

/** A rounded card: the cover and the title on the left, a tilted pill with play, previous and next on the right. */
object MusicCardKind : MusicTilesKind(MusicCardWidgetProvider::class.java, "Music card", "A cover and title with a tilted pill of controls.") {
    override val blankOpensPlayer get() = true
    override val aspect = 349f / 193f
    override val underAfter = 1

    override fun layout(s: Float): List<MTile> {
        val k = s / 349f
        return listOf(
            MTile(Tile(RectF(0f, 0f, s, 193f * k), "card19", Role.BASE), Part.NONE),
            MTile(Tile(RectF(13f * k, 13f * k, 161f * k, 98f * k), "stadium", Role.BASE), Part.ART),
            MTile(Tile(circleAt(214.2f * k, 136f * k, 64f * k), "circle", Role.BASE), Part.PLAY),
            MTile(Tile(circleAt(262.4f * k, 87.6f * k, 48f * k), "circle", Role.LIGHT), Part.PREV, visible = false),
            MTile(Tile(circleAt(299.4f * k, 53.5f * k, 48f * k), "circle", Role.LIGHT), Part.NEXT, visible = false),
        )
    }

    override fun adaptiveRole(role: Role) = role

    override fun drawUnder(context: Context, canvas: Canvas, s: Float, state: MusicState?, cfg: WidgetConfig, ink: (Role) -> Pair<Int, Int>) {
        val k = s / 349f
        val cx = 253.6f * k
        val cy = 96.3f * k
        // the tilted pill goes under the buttons, and is cut off by the card
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, s, 193f * k), 0.19f * 193f * k, 0.19f * 193f * k, Path.Direction.CW) })
        canvas.tilted(cx, cy, -45f) { fillPill(RectF(cx - 94.5f * k, cy - 39f * k, cx + 94.5f * k, cy + 39f * k), ink(Role.LIGHT).first) }
        canvas.restore()
    }

    override fun drawExtras(context: Context, canvas: Canvas, s: Float, state: MusicState?, cfg: WidgetConfig, ink: (Role) -> Pair<Int, Int>) {
        val k = s / 349f
        val title = state?.title?.ifBlank { null } ?: "Not playing"
        text(canvas, title, 87f * k, 125f * k, 14.5f * k, ink(Role.LIGHT).first, true, Paint.Align.CENTER, 140f * k)
        text(canvas, state?.artist.orEmpty(), 87f * k, 144f * k, 13.5f * k, ink(Role.BASE).second and 0x00FFFFFF or 0xCC000000.toInt(), false, Paint.Align.CENTER, 140f * k)
    }
}

/** A big tilted pill with the title along it, the cover and play at its ends, previous and next in the corners. */
object MusicSlantKind : MusicTilesKind(MusicSlantWidgetProvider::class.java, "Music slant", "A tilted pill with the cover, title and controls at its ends.") {
    override val blankOpensPlayer get() = true
    override fun layout(s: Float): List<MTile> {
        val k = s / 349f
        return listOf(
            MTile(Tile(circleAt(68.4f * k, 68.1f * k, 88f * k), "circle", Role.BASE), Part.PREV),
            MTile(Tile(circleAt(278.5f * k, 278.2f * k, 87f * k), "circle", Role.BASE), Part.NEXT),
            MTile(Tile(circleAt(261.4f * k, 87.9f * k, 141f * k), "circle", Role.LIGHT), Part.PLAY),
            MTile(Tile(circleAt(89.6f * k, 260.3f * k, 141f * k), "circle", Role.BASE), Part.ART),
        )
    }

    override fun drawUnder(context: Context, canvas: Canvas, s: Float, state: MusicState?, cfg: WidgetConfig, ink: (Role) -> Pair<Int, Int>) {
        val k = s / 349f
        canvas.tilted(s / 2f, s / 2f, -45f) {
            fillPill(RectF(s / 2f - 210.5f * k, s / 2f - 88f * k, s / 2f + 210.5f * k, s / 2f + 88f * k), ink(Role.BASE).first)
        }
    }

    override fun drawExtras(context: Context, canvas: Canvas, s: Float, state: MusicState?, cfg: WidgetConfig, ink: (Role) -> Pair<Int, Int>) {
        val k = s / 349f
        // text runs up the pill, on its upper-left side, starting beside the cover
        canvas.tilted(s / 2f, s / 2f, -45f) {
            text(this, state?.title?.ifBlank { null } ?: "Not playing", s / 2f - 34.5f * k, s / 2f - 11f * k, 17f * k, ink(Role.BASE).second, true, Paint.Align.LEFT, 82f * k)
            text(this, state?.artist.orEmpty(), s / 2f - 34.5f * k, s / 2f + 10f * k, 15f * k, ink(Role.BASE).second and 0x00FFFFFF or 0xCC000000.toInt(), false, Paint.Align.LEFT, 82f * k)
        }
    }
}

/** A tall pill with the cover over most of it, the title on the cover's lower edge and play at the bottom. */
object MusicTallKind : MusicTilesKind(MusicTallWidgetProvider::class.java, "Music tall", "A tall cover with the controls around it.") {
    override val blankOpensPlayer get() = true
    override val aspect = 306f / 361f

    override fun layout(s: Float): List<MTile> {
        val k = s / 306f
        return listOf(
            MTile(Tile(circleAt(48f * k, 63f * k, 92f * k), "circle", Role.STRONG), Part.PREV),
            MTile(Tile(circleAt(258f * k, 63f * k, 92f * k), "circle", Role.STRONG), Part.NEXT),
            MTile(Tile(RectF(46f * k, 0f, 255f * k, 361f * k), "stadium", Role.BASE), Part.NONE),
            MTile(Tile(RectF(50f * k, 4f * k, 252f * k, 270f * k), "stadium", Role.BASE), Part.ART),
            MTile(Tile(circleAt(150.5f * k, 317f * k, 68f * k), "circle", Role.LIGHT), Part.PLAY),
        )
    }

    override fun drawExtras(context: Context, canvas: Canvas, s: Float, state: MusicState?, cfg: WidgetConfig, ink: (Role) -> Pair<Int, Int>) {
        val k = s / 306f
        text(canvas, state?.title?.ifBlank { null } ?: "Not playing", 150.5f * k, 238f * k, 17f * k, ink(Role.LIGHT).first, true, Paint.Align.CENTER, 190f * k, shadow = true)
        text(canvas, state?.artist.orEmpty(), 150.5f * k, 259f * k, 15f * k, 0xEEFFFFFF.toInt(), false, Paint.Align.CENTER, 190f * k, shadow = true)
    }
}

/** A light tall pill, the cover as a circle over its top, the title below it and play in a rounded square. */
object MusicStackKind : MusicTilesKind(MusicStackWidgetProvider::class.java, "Music stack", "A light pill with a round cover and a square play button.") {
    override val blankOpensPlayer get() = true
    override val aspect = 319f / 352f

    override fun layout(s: Float): List<MTile> {
        val k = s / 319f
        return listOf(
            MTile(Tile(circleAt(50f * k, 55f * k, 90f * k), "circle", Role.STRONG), Part.PREV),
            // the pill runs the whole height; the cover sits over its top end and leaves a thin rim of it above
            MTile(Tile(RectF(56f * k, 2f * k, 264f * k, 350f * k), "stadium", Role.LIGHT), Part.NONE),
            MTile(Tile(circleAt(162f * k, 104f * k, 185f * k), "circle", Role.BASE), Part.ART),
            MTile(Tile(circleAt(242f * k, 45f * k, 90f * k), "circle", Role.BLUEDARK), Part.NEXT),
            MTile(Tile(RectF(2f * k, 247f * k, 108f * k, 350f * k), "rsquare", Role.DEEP), Part.PLAY),
        )
    }

    override fun drawExtras(context: Context, canvas: Canvas, s: Float, state: MusicState?, cfg: WidgetConfig, ink: (Role) -> Pair<Int, Int>) {
        val k = s / 319f
        val dark = ink(Role.LIGHT).second
        text(canvas, state?.title?.ifBlank { null } ?: "Not playing", 170f * k, 228f * k, 17f * k, dark, true, Paint.Align.CENTER, 170f * k)
        text(canvas, state?.artist.orEmpty(), 170f * k, 249f * k, 15f * k, dark and 0x00FFFFFF or 0xCC000000.toInt(), false, Paint.Align.CENTER, 170f * k)
    }
}
