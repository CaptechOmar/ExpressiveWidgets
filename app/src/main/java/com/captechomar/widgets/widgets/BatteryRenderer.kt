package com.captechomar.widgets.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.CornerPathEffect
import android.graphics.Path
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.ColorUtils
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.captechomar.widgets.R
import com.captechomar.widgets.data.BatteryReader
import com.captechomar.widgets.data.BtBattery
import com.captechomar.widgets.data.DeviceKind
import com.captechomar.widgets.data.PhoneBattery
import com.captechomar.widgets.data.TapAction
import com.captechomar.widgets.data.WidgetConfig
import kotlin.math.max
import kotlin.math.min

/**
 * Draws the battery widget into a bitmap: the phone on the left, then one bar for every connected device
 * that was chosen (earphones, Gadgetbridge devices...). With nothing connected, the phone bar fills the
 * whole widget. All bars are the same width.
 */
object BatteryRenderer {

    // sizes relative to the bar height
    private const val ICON_SIZE = 0.30f
    private const val TEXT_SIZE = 0.185f
    private const val ICON_MARGIN = 0.11f
    private const val TEXT_MARGIN = 0.03f

    fun render(
        context: Context,
        cfg: WidgetConfig,
        w: Int,
        h: Int,
        phone: PhoneBattery = BatteryReader.phone(context),
        others: List<BtBattery> = BatteryReader.devices(context, cfg.deviceAddresses, cfg.manualDevices),
    ): Bitmap {
        val bmp = Bitmap.createBitmap(max(w, 1), max(h, 1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val base = Palettes.resolve(context, cfg.palette)
        // outside Material You the bars take the colour of the savings emoji tile and the shortcuts pill, and its icon colour
        val col = if (Palettes.isMaterialYou(context, cfg.palette)) base else base.copy(bar = base.accent, onBar = base.onAccent)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val k = 0.2f + 0.8f * cfg.roundness.coerceIn(0f, 1f)
        val pad = h * 0.10f
        val gap = h * 0.07f
        val trackH = h - 2 * pad
        val bars = 1 + others.size
        val trackW = (w - 2 * pad - gap * (bars - 1)) / bars
        val trackR = trackH * 0.5f * k
        val outerR = min(trackR + pad, h / 2f)

        paint.color = col.container
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), outerR, outerR, paint)

        drawBar(
            context, canvas, paint, RectF(pad, pad, pad + trackW, pad + trackH), trackR, col,
            percent = phone.percent,
            icon = DeviceIcons.res(cfg.icons[TapAction.PHONE] ?: DeviceIcons.defaultChoice(TapAction.PHONE, DeviceKind.OTHER)), charging = phone.charging,
        )
        others.forEachIndexed { i, device ->
            val icon = DeviceIcons.res(cfg.icons[device.address] ?: DeviceIcons.defaultChoice(device.address, device.kind))
            val left = pad + (i + 1) * (trackW + gap)
            drawBar(
                context, canvas, paint, RectF(left, pad, left + trackW, pad + trackH), trackR, col,
                percent = device.percent, icon = icon, charging = false,
            )
        }
        return bmp
    }

    private fun drawBar(
        context: Context,
        canvas: Canvas,
        paint: Paint,
        track: RectF,
        trackR: Float,
        col: WidgetColors,
        percent: Int,
        @DrawableRes icon: Int,
        charging: Boolean,
    ) {
        val trackH = track.height()
        paint.style = Paint.Style.FILL
        paint.color = col.track
        canvas.drawRoundRect(track, trackR, trackR, paint)

        var fillRight = track.left
        if (percent > 0) {
            // just wide enough to stay a rounded pill, so low levels still look different from each other
            val minFill = min(trackH * 0.12f, track.width())
            val fillW = max(percent.coerceIn(0, 100) / 100f * track.width(), minFill)
            val fillR = min(trackR, min(fillW / 2f, trackH / 2f))
            paint.color = col.bar
            fillRight = track.left + fillW
            canvas.drawRoundRect(RectF(track.left, track.top, track.left + fillW, track.bottom), fillR, fillR, paint)
        }

        val text = if (percent >= 0) "$percent%" else "--"
        paint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        paint.textAlign = Paint.Align.RIGHT
        paint.textSize = trackH * TEXT_SIZE

        // With many devices the bars get narrow: scale the icon, margins and text together so they still fit.
        val baseIcon = trackH * ICON_SIZE
        val baseMargin = trackH * ICON_MARGIN
        val baseTextMargin = trackH * TEXT_MARGIN
        val needed = baseMargin + baseTextMargin + baseIcon + trackH * 0.06f + paint.measureText(text) +
            (if (charging) baseIcon * 0.85f else 0f)
        val scale = min(1f, track.width() / needed)
        val iconSize = baseIcon * scale
        val margin = baseMargin * scale
        val textMargin = baseTextMargin * scale
        paint.textSize = trackH * TEXT_SIZE * scale

        val cy = track.centerY()
        drawIcon(context, canvas, icon, track.left + margin, cy, iconSize, if (percent > 0) col.onBar else col.content)

        val fm = paint.fontMetrics
        val textRight = track.right - textMargin
        val textY = cy - (fm.ascent + fm.descent) / 2f
        val boltSize = iconSize * 0.85f
        val boltLeft = textRight - paint.measureText(text) - boltSize - trackH * 0.04f * scale

        // The figure (and bolt) change colour exactly where the bar ends, so a figure that straddles
        // the edge stays readable on both halves.
        fun drawLabel(color: Int) {
            paint.color = color
            canvas.drawText(text, textRight, textY, paint)
            if (charging) drawIcon(context, canvas, R.drawable.ic_bolt, boltLeft, cy, boltSize, color)
        }
        if (fillRight > track.left) {
            canvas.save()
            canvas.clipRect(track.left, track.top, fillRight, track.bottom)
            drawLabel(col.onBar)
            canvas.restore()
        }
        canvas.save()
        canvas.clipRect(max(fillRight, track.left), track.top, track.right, track.bottom)
        drawLabel(col.content)
        canvas.restore()
    }

    private fun drawIcon(
        context: Context, canvas: Canvas, @DrawableRes res: Int,
        left: Float, centerY: Float, size: Float, color: Int,
    ) {
        val d = ContextCompat.getDrawable(context, res)?.mutate() ?: return
        d.setTint(color)
        d.setBounds(left.toInt(), (centerY - size / 2f).toInt(), (left + size).toInt(), (centerY + size / 2f).toInt())
        d.draw(canvas)
    }

    // ---- the watch and earbuds cards: one device, with its name and charge ----

    /** What a watch or earbuds card shows: a name and a charge level. */
    class Single(val name: String, val percent: Int)

    /**
     * The device a card of [kinds] shows. A device (or the phone) chosen in the settings is the only one shown, and a
     * chosen device that is not connected reads "Not connected". With nothing chosen it is the first chosen-by-kind
     * connected device, else the phone.
     */
    fun single(context: Context, cfg: WidgetConfig, kinds: Set<DeviceKind>): Single {
        val chosen = cfg.deviceAddresses.firstOrNull()
        if (chosen == TapAction.PHONE) return Single(Build.MODEL ?: "Phone", BatteryReader.phone(context).percent)
        if (chosen != null) {
            val d = BatteryReader.devices(context, listOf(chosen), manual = true).firstOrNull()
            return if (d != null) Single(d.name, d.percent) else Single(NOT_CONNECTED, -1)
        }
        val devices = BatteryReader.devices(context, cfg.deviceAddresses, cfg.manualDevices)
        val d = devices.firstOrNull { it.kind in kinds } ?: devices.firstOrNull()
        if (d != null) return Single(d.name, d.percent)
        return Single(Build.MODEL ?: "Phone", BatteryReader.phone(context).percent)
    }

    const val NOT_CONNECTED = "Not connected"

    val WATCH_KINDS = setOf(DeviceKind.WATCH)
    val BUDS_KINDS = setOf(DeviceKind.EARBUDS, DeviceKind.HEADPHONES, DeviceKind.EARBUD_LEFT, DeviceKind.EARBUD_RIGHT, DeviceKind.EARBUD_CASE)

    /** Sample devices for the pictures on the picker page: a watch and earbuds next to the phone. */
    val SAMPLE_OTHERS = listOf(
        BtBattery("Watch", "sample-watch", 64, false, DeviceKind.WATCH),
        BtBattery("Earbuds", "sample-buds", 90, true, DeviceKind.EARBUDS),
    )

    // Sizes and positions below are measured from the reference widgets, as fractions of the card's side.

    private fun cardRadius(s: Float, roundness: Float) = s * (0.02f + 0.12f * roundness.coerceIn(0f, 1f))

    /**
     * Where things go on a watch or earbuds card of [w] x [h]. The picture is laid out on a square as wide as the
     * widget is tall (or as the widget is wide, when it is narrower than tall). A wider widget keeps the left pieces on
     * the left and the right ones on the right; with the uniform fit the square sits in the middle and the rest stays empty.
     */
    class Geo(val w: Float, val h: Float, val uniform: Boolean) {
        val u = min(w, h)
        private val ox = (w - u) / 2f
        private val oy = (h - u) / 2f
        fun xl(x: Float) = if (uniform) ox + x * u else x * u
        fun xr(x: Float) = if (uniform) ox + x * u else w - (1f - x) * u
        fun y(y: Float) = oy + y * u
        val card: RectF get() = if (uniform) RectF(ox, oy, ox + u, oy + u) else RectF(0f, 0f, w, h)
    }

    /** The time on the watch face is two lines of the handwriting font; these are their sizes and places (fractions of [Geo.u]). */
    object WatchTime {
        const val FACE_X = 0.667f
        const val DIGIT_HEIGHT = 0.113f
        const val BASELINE_1 = 0.4952f
        const val BASELINE_2 = 0.6238f

        fun font(context: Context): Typeface =
            androidx.core.content.res.ResourcesCompat.getFont(context, R.font.mrs_sheppards) ?: Typeface.DEFAULT_BOLD

        /** Text size (in the unit of [u]) that gives digits [DIGIT_HEIGHT] tall. */
        fun textSize(context: Context, u: Float): Float {
            val p = Paint().apply { typeface = font(context); textSize = 100f }
            val r = android.graphics.Rect()
            p.getTextBounds("12", 0, 2, r)
            return 100f * (DIGIT_HEIGHT * u) / max(r.height(), 1)
        }

        /** Distance from the middle of a line's text box to its baseline, so a box can be centred where the digits should be. */
        fun boxCentreToBaseline(context: Context, size: Float): Float {
            val p = Paint().apply { typeface = font(context); textSize = size }
            val fm = p.fontMetrics
            return -(fm.ascent + fm.descent) / 2f
        }
    }

    private fun mix(a: Int, b: Int, t: Float) = ColorUtils.blendARGB(a, b, t)

    /** The first of [options] that reads well on [bg]; if none does, the best of them or plain black or white. */
    private fun readable(bg: Int, vararg options: Int): Int {
        options.firstOrNull { ColorUtils.calculateContrast(it or 0xFF000000.toInt(), bg) >= 4.5 }?.let { return it }
        return (options.toList() + Color.WHITE + Color.BLACK).maxByOrNull { ColorUtils.calculateContrast(it or 0xFF000000.toInt(), bg) }!!
    }

    /** Lays the name out in lines of at most [width], breaking between words only (a word longer than that stays whole). */
    private fun nameLines(text: String, paint: Paint, width: Float, maxLines: Int): List<String> {
        val lines = ArrayList<String>()
        var line = ""
        for (word in text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }) {
            val tryLine = if (line.isEmpty()) word else "$line $word"
            if (line.isEmpty() || paint.measureText(tryLine) <= width) line = tryLine
            else { lines += line; line = word }
        }
        if (line.isNotEmpty()) lines += line
        if (lines.size > maxLines) {
            val kept = lines.take(maxLines).toMutableList()
            kept[maxLines - 1] = kept[maxLines - 1].trimEnd('.', ' ') + "…"
            return kept
        }
        return lines
    }

    private fun drawName(canvas: Canvas, text: String, x: Float, firstBaseline: Float, width: Float, size: Float, pitch: Float, color: Int, maxLines: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        nameLines(text, p, width, maxLines).forEachIndexed { i, line -> canvas.drawText(line, x, firstBaseline + i * pitch, p) }
    }

    private fun drawPercent(canvas: Canvas, percent: Int, x: Float, baseline: Float, size: Float, color: Int, right: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
        }
        // nothing is shown when there is no level (device not connected)
        if (percent >= 0) canvas.drawText("$percent%", x, baseline, p)
    }

    /** A traced outline as one smooth curve through its points. */
    private fun outlinePath(points: FloatArray, g: Geo, right: Boolean): Path {
        val n = points.size / 2
        val path = Path()
        if (n < 3) return path
        fun px(i: Int) = (if (right) g.xr(points[2 * (i % n)]) else g.xl(points[2 * (i % n)]))
        fun py(i: Int) = g.y(points[2 * (i % n) + 1])
        path.moveTo((px(n - 1) + px(0)) / 2f, (py(n - 1) + py(0)) / 2f)
        for (i in 0 until n) path.quadTo(px(i), py(i), (px(i) + px(i + 1)) / 2f, (py(i) + py(i + 1)) / 2f)
        path.close()
        return path
    }

    private fun drawOutline(canvas: Canvas, paint: Paint, points: FloatArray, g: Geo, right: Boolean) {
        canvas.drawPath(outlinePath(points, g, right), paint)
    }

    private fun newCard(context: Context, cfg: WidgetConfig, w: Int, h: Int): Triple<Bitmap, Canvas, Pair<Geo, WidgetColors>> {
        val bmp = Bitmap.createBitmap(max(w, 1), max(h, 1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val col = Palettes.resolve(context, cfg.palette)
        val g = Geo(w.toFloat(), h.toFloat(), cfg.fit == com.captechomar.widgets.data.FIT_UNIFORM)
        val r = cardRadius(g.u, cfg.roundness)
        canvas.drawRoundRect(g.card, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.container })
        return Triple(bmp, canvas, g to col)
    }

    /**
     * A card with a watch on the right, the device name top left and the charge bottom left. The time is drawn only
     * when [drawTime] is set (pictures); on the home screen a live clock is put over the face instead.
     */
    fun renderWatch(
        context: Context, cfg: WidgetConfig, w: Int, h: Int,
        device: Single = single(context, cfg, WATCH_KINDS), drawTime: Boolean = true,
    ): Bitmap {
        val (bmp, canvas, gc) = newCard(context, cfg, w, h)
        val (g, col) = gc
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = col.strap
        CardShapes.WATCH_STRAP.forEach { drawOutline(canvas, paint, it, g, right = true) }
        // a straight piece behind the ring joins the two halves along their own flared edges: no gap, no tips
        val bridge = Path()
        val pts = CardShapes.WATCH_STRAP_BRIDGE
        for (i in 0 until pts.size / 2) {
            val x = g.xr(pts[2 * i])
            val y = g.y(pts[2 * i + 1])
            if (i == 0) bridge.moveTo(x, y) else bridge.lineTo(x, y)
        }
        bridge.close()
        canvas.drawPath(bridge, paint)
        paint.color = col.ring
        CardShapes.WATCH_RING.forEach { drawOutline(canvas, paint, it, g, right = true) }
        paint.color = col.face
        CardShapes.WATCH_FACE.forEach { drawOutline(canvas, paint, it, g, right = true) }

        if (drawTime) {
            val size = WatchTime.textSize(context, g.u)
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = readable(col.face, col.timeText, col.content, col.bud, col.strap)
                typeface = WatchTime.font(context)
                textAlign = Paint.Align.LEFT
                textSize = size
            }
            val now = java.util.Calendar.getInstance()
            val hour = if (android.text.format.DateFormat.is24HourFormat(context)) now.get(java.util.Calendar.HOUR_OF_DAY)
            else (now.get(java.util.Calendar.HOUR).let { if (it == 0) 12 else it })
            val lines = listOf("%02d".format(hour), "%02d".format(now.get(java.util.Calendar.MINUTE)))
            // centre what is actually drawn (the slanted digits, not their text boxes) on the middle of the ring
            val b1 = android.graphics.Rect().also { tp.getTextBounds(lines[0], 0, lines[0].length, it) }
            val b2 = android.graphics.Rect().also { tp.getTextBounds(lines[1], 0, lines[1].length, it) }
            val pitch = (WatchTime.BASELINE_2 - WatchTime.BASELINE_1) * g.u
            val cx = g.xr(WatchTime.FACE_X)
            val first = g.y(0.5f) - (b1.top + b2.bottom + pitch) / 2f
            canvas.drawText(lines[0], cx - (b1.left + b1.right) / 2f, first, tp)
            canvas.drawText(lines[1], cx - (b2.left + b2.right) / 2f, first + pitch, tp)
        }

        val nameColor = readable(col.container, col.timeText, col.content, col.soft, col.bud)
        drawName(canvas, device.name, g.xl(0.109f), g.y(0.1527f), 0.22f * g.u, 0.076f * g.u, 0.1021f * g.u, nameColor, 3)
        drawPercent(canvas, device.percent, g.xl(0.088f), g.y(0.91f), 0.166f * g.u, readable(col.container, col.soft, col.content, col.bud), right = false)
        return bmp
    }

    /** A card with two earbuds, the device name top left and the charge bottom right. */
    fun renderBuds(context: Context, cfg: WidgetConfig, w: Int, h: Int, device: Single = single(context, cfg, BUDS_KINDS)): Bitmap {
        val (bmp, canvas, gc) = newCard(context, cfg, w, h)
        val (g, col) = gc
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col.container; style = Paint.Style.STROKE; strokeWidth = 0.016f * g.u }

        fun side(blobs: List<FloatArray>, buds: List<FloatArray>, slits: List<FloatArray>, right: Boolean) {
            paint.color = col.blob
            blobs.forEach { drawOutline(canvas, paint, it, g, right) }
            // a thin gap in the card colour where a bud lies over its blob
            buds.forEach { drawOutline(canvas, rim, it, g, right) }
            paint.color = col.bud
            buds.forEach { drawOutline(canvas, paint, it, g, right) }
            paint.color = col.container
            slits.forEach { drawOutline(canvas, paint, it, g, right) }
        }
        side(CardShapes.BUDS_BLOB_RIGHT, CardShapes.BUDS_BUD_RIGHT, CardShapes.BUDS_SLIT_RIGHT, right = true)
        side(CardShapes.BUDS_BLOB_LEFT, CardShapes.BUDS_BUD_LEFT, CardShapes.BUDS_SLIT_LEFT, right = false)

        drawName(canvas, device.name, g.xl(0.124f), g.y(0.1849f), 0.42f * g.u, 0.0852f * g.u, 0.1174f * g.u, readable(col.container, col.soft, col.content, col.bud), 3)
        drawPercent(canvas, device.percent, g.xr(0.90f), g.y(0.8955f), 0.166f * g.u, mix(col.container, col.bud, 0.8f), right = true)
        return bmp
    }
}
