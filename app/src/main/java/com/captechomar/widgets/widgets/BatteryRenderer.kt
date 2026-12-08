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

    private fun cardRadius(s: Float, roundness: Float) = s * (0.04f + 0.14f * roundness.coerceIn(0f, 1f))

    private fun drawName(canvas: Canvas, text: String, x: Float, y: Float, width: Float, size: Float, color: Int) {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, width.toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(3).setEllipsize(android.text.TextUtils.TruncateAt.END)
            .setLineSpacing(0f, 1.05f).build()
        canvas.save()
        canvas.translate(x, y)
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

    /** A card with a watch on the right, the device name top left and the charge bottom left. */
    fun renderWatch(context: Context, cfg: WidgetConfig, w: Int, h: Int, device: Single = single(context, cfg, WATCH_KINDS)): Bitmap {
        val bmp = Bitmap.createBitmap(max(w, 1), max(h, 1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val col = Palettes.resolve(context, cfg.palette)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val s = min(w, h).toFloat()
        val r = cardRadius(s, cfg.roundness)
        paint.color = col.container
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, paint)

        val darkCard = ColorUtils.calculateLuminance(col.container) < 0.5
        val face = if (darkCard) ColorUtils.blendARGB(col.container, Color.BLACK, 0.4f) else col.content
        val faceText = if (darkCard) col.bar else col.container

        val cx = w - s * 0.34f
        val cy = h / 2f
        // strap: narrow at the ends, wider at the case
        val strap = Path().apply {
            moveTo(cx - 0.115f * s, cy - 0.41f * s); lineTo(cx + 0.115f * s, cy - 0.41f * s)
            lineTo(cx + 0.15f * s, cy - 0.18f * s); lineTo(cx + 0.15f * s, cy + 0.18f * s)
            lineTo(cx + 0.115f * s, cy + 0.41f * s); lineTo(cx - 0.115f * s, cy + 0.41f * s)
            lineTo(cx - 0.15f * s, cy + 0.18f * s); lineTo(cx - 0.15f * s, cy - 0.18f * s); close()
        }
        paint.color = col.bar
        paint.pathEffect = CornerPathEffect(0.05f * s)
        canvas.drawPath(strap, paint)
        paint.pathEffect = null
        // crown
        paint.color = col.track
        canvas.drawRoundRect(RectF(cx + 0.17f * s, cy - 0.07f * s, cx + 0.235f * s, cy + 0.07f * s), 0.02f * s, 0.02f * s, paint)
        // case ring and face
        canvas.drawCircle(cx, cy, 0.2f * s, paint)
        paint.color = face
        canvas.drawCircle(cx, cy, 0.165f * s, paint)
        // time
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = faceText
            textSize = 0.125f * s
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD_ITALIC)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("12", cx, cy - 0.0135f * s, tp)
        canvas.drawText("30", cx, cy + 0.0965f * s, tp)

        val pad = s * 0.09f
        drawName(canvas, device.name, pad, pad, (cx - 0.2f * s) - pad * 1.4f, s * 0.075f, col.content)
        drawPercent(canvas, device.percent, pad, h - pad, s * 0.19f, col.bar, right = false)
        return bmp
    }

    /** A card with two earbuds, the device name top left and the charge bottom right. */
    fun renderBuds(context: Context, cfg: WidgetConfig, w: Int, h: Int, device: Single = single(context, cfg, BUDS_KINDS)): Bitmap {
        val bmp = Bitmap.createBitmap(max(w, 1), max(h, 1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val col = Palettes.resolve(context, cfg.palette)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val s = min(w, h).toFloat()
        val r = cardRadius(s, cfg.roundness)
        paint.color = col.container
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, paint)

        val darkCard = ColorUtils.calculateLuminance(col.container) < 0.5
        val slit = if (darkCard) ColorUtils.blendARGB(col.container, Color.BLACK, 0.4f) else col.content

        // a soft blob behind each bud, nudged off to one side
        fun blob(cx: Float, cy: Float, rx: Float, ry: Float, angle: Float) {
            paint.color = col.track
            canvas.save()
            canvas.rotate(angle, cx, cy)
            canvas.drawOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), paint)
            canvas.drawCircle(cx + rx * 0.45f, cy - ry * 0.55f, ry * 0.8f, paint)
            canvas.restore()
        }
        fun bud(cx: Float, top: Float, bottom: Float, width: Float) {
            paint.color = col.bar
            canvas.drawRoundRect(RectF(cx - width / 2, top, cx + width / 2, bottom), width / 2, width / 2, paint)
            val len = bottom - top
            val sw = width * 0.13f
            paint.color = slit
            canvas.drawRoundRect(RectF(cx - sw / 2, top + len * 0.2f, cx + sw / 2, top + len * 0.72f), sw / 2, sw / 2, paint)
            canvas.drawCircle(cx, top + len * 0.86f, sw * 0.6f, paint)
        }
        val bw = s * 0.15f
        blob(w * 0.725f, h * 0.45f, s * 0.115f, s * 0.085f, 25f)
        bud(w * 0.79f, h * 0.04f, h * 0.49f, bw)
        blob(w * 0.225f, h * 0.60f, s * 0.115f, s * 0.085f, -25f)
        bud(w * 0.23f, h * 0.56f, h * 0.96f, bw)

        val pad = s * 0.12f
        drawName(canvas, device.name, pad, pad * 0.85f, w * 0.4f, s * 0.075f, col.content)
        drawPercent(canvas, device.percent, w - s * 0.09f, h - s * 0.09f, s * 0.17f, col.bar, right = true)
        return bmp
    }
}
