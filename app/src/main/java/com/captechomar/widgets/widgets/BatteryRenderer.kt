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
        val col = Palettes.resolve(context, cfg.palette)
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

    /** The device a card of [kinds] shows: the first chosen device of that kind, else the first device, else the phone. */
    fun single(context: Context, cfg: WidgetConfig, kinds: Set<DeviceKind>): Single {
        val devices = BatteryReader.devices(context, cfg.deviceAddresses, cfg.manualDevices)
        val d = devices.firstOrNull { it.kind in kinds } ?: devices.firstOrNull()
        if (d != null) return Single(d.name, d.percent)
        return Single(Build.MODEL ?: "Phone", BatteryReader.phone(context).percent)
    }

    val WATCH_KINDS = setOf(DeviceKind.WATCH)
    val BUDS_KINDS = setOf(DeviceKind.EARBUDS, DeviceKind.HEADPHONES, DeviceKind.EARBUD_LEFT, DeviceKind.EARBUD_RIGHT, DeviceKind.EARBUD_CASE)

    /** Sample devices for the pictures on the picker page: a watch and earbuds next to the phone. */
    val SAMPLE_OTHERS = listOf(
        BtBattery("Watch", "sample-watch", 64, false, DeviceKind.WATCH),
        BtBattery("Earbuds", "sample-buds", 90, true, DeviceKind.EARBUDS),
    )

    // sizes and positions below are measured from the reference pictures, as fractions of the card's side
    private fun cardRadius(s: Float, roundness: Float) = s * (0.02f + 0.12f * roundness.coerceIn(0f, 1f))

    private fun drawName(canvas: Canvas, text: String, x: Float, firstBaseline: Float, width: Float, size: Float, pitch: Float, color: Int) {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, width.toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(3).setEllipsize(android.text.TextUtils.TruncateAt.END)
            .setLineSpacing(pitch - (tp.fontMetrics.descent - tp.fontMetrics.ascent), 1f).build()
        canvas.save()
        canvas.translate(x, firstBaseline - layout.getLineBaseline(0))
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawPercent(canvas: Canvas, percent: Int, x: Float, baseline: Float, size: Float, color: Int, right: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
        }
        canvas.drawText(if (percent >= 0) "$percent%" else "--", x, baseline, p)
    }

    private fun drawOutline(canvas: Canvas, paint: Paint, points: FloatArray, ox: Float, oy: Float, u: Float) {
        val path = Path()
        for (i in 0 until points.size / 2) {
            val x = ox + points[2 * i] * u
            val y = oy + points[2 * i + 1] * u
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun mix(a: Int, b: Int, t: Float) = ColorUtils.blendARGB(a, b, t)

    /** A card with a watch on the right, the device name top left and the charge bottom left. */
    fun renderWatch(context: Context, cfg: WidgetConfig, w: Int, h: Int, device: Single = single(context, cfg, WATCH_KINDS)): Bitmap {
        val bmp = Bitmap.createBitmap(max(w, 1), max(h, 1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val col = Palettes.resolve(context, cfg.palette)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val u = min(w, h).toFloat()
        val ox = (w - u) / 2f
        val oy = (h - u) / 2f
        val r = cardRadius(u, cfg.roundness)
        paint.color = col.container
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, paint)

        val darkCard = ColorUtils.calculateLuminance(col.container) < 0.5
        val strap = col.accentText
        val ring = mix(col.container, strap, 0.22f)
        val face = if (darkCard) mix(col.container, Color.BLACK, 0.4f) else col.content
        val faceText = if (darkCard) col.content else col.container

        paint.pathEffect = CornerPathEffect(0.006f * u)
        paint.color = strap
        CardShapes.WATCH_STRAP.forEach { drawOutline(canvas, paint, it, ox, oy, u) }
        paint.color = ring
        CardShapes.WATCH_RING.forEach { drawOutline(canvas, paint, it, ox, oy, u) }
        paint.color = face
        CardShapes.WATCH_FACE.forEach { drawOutline(canvas, paint, it, ox, oy, u) }
        paint.pathEffect = null

        // the time, in the handwriting font: two lines, centred on the face
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = faceText
            typeface = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.mrs_sheppards) ?: Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            textSize = 100f
        }
        val bounds = android.graphics.Rect()
        tp.getTextBounds("12", 0, 2, bounds)
        tp.textSize = 100f * (0.113f * u) / max(bounds.height(), 1)
        val faceX = ox + 0.6667f * u
        canvas.drawText("12", faceX, oy + 0.491f * u, tp)
        canvas.drawText("30", faceX, oy + 0.622f * u, tp)

        drawName(canvas, device.name, ox + 0.105f * u, oy + 0.157f * u, 0.36f * u, 0.078f * u, 0.092f * u, col.content)
        drawPercent(canvas, device.percent, ox + 0.097f * u, oy + 0.906f * u, 0.162f * u, strap, right = false)
        return bmp
    }

    /** A card with two earbuds, the device name top left and the charge bottom right. */
    fun renderBuds(context: Context, cfg: WidgetConfig, w: Int, h: Int, device: Single = single(context, cfg, BUDS_KINDS)): Bitmap {
        val bmp = Bitmap.createBitmap(max(w, 1), max(h, 1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val col = Palettes.resolve(context, cfg.palette)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val u = min(w, h).toFloat()
        val ox = (w - u) / 2f
        val oy = (h - u) / 2f
        val r = cardRadius(u, cfg.roundness)
        paint.color = col.container
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, paint)

        val darkCard = ColorUtils.calculateLuminance(col.container) < 0.5
        val bud = col.accentText
        val blob = mix(col.container, bud, 0.3f)
        val slit = if (darkCard) mix(col.container, Color.BLACK, 0.4f) else col.content

        paint.pathEffect = CornerPathEffect(0.006f * u)
        paint.color = blob
        CardShapes.BUDS_BLOB.forEach { drawOutline(canvas, paint, it, ox, oy, u) }
        paint.color = bud
        CardShapes.BUDS_BUD.forEach { drawOutline(canvas, paint, it, ox, oy, u) }
        paint.color = slit
        CardShapes.BUDS_SLIT.forEach { drawOutline(canvas, paint, it, ox, oy, u) }
        paint.pathEffect = null

        drawName(canvas, device.name, ox + 0.127f * u, oy + 0.195f * u, 0.45f * u, 0.089f * u, 0.108f * u, mix(col.container, col.content, 0.75f))
        drawPercent(canvas, device.percent, ox + 0.865f * u, oy + 0.8727f * u, 0.178f * u, bud, right = true)
        return bmp
    }
}
