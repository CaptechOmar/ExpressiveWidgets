package com.captechomar.widgets.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.captechomar.widgets.data.CounterConfig
import com.captechomar.widgets.data.CounterFormat
import com.captechomar.widgets.data.CounterTimer
import com.captechomar.widgets.data.SavingsStore
import com.captechomar.widgets.data.WidgetConfig
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Draws the counter widget into a bitmap, laid out like the savings widget: everything is relative to the widget
 * height, so the card keeps its look when it is resized. The big value sits in a band ([VALUE_TOP]..[VALUE_BOTTOM])
 * that the widget also uses as its tap target, and for the live timer as the spot of the ticking text.
 */
object CounterRenderer {
    const val VALUE_CY = 0.57f
    const val VALUE_TOP = 0.47f
    const val VALUE_BOTTOM = 0.67f
    const val VALUE_SIZE = 0.14f

    /** The timer to show live (a Chronometer over the picture), or null when the value is plain text. */
    fun liveTimer(c: CounterConfig): CounterTimer? =
        if (c.format == CounterFormat.TIMER) c.timer().takeIf { it.running } else null

    /** The widget's colours: from its picture when it has one (the way Material You takes them from a wallpaper), else its palette. */
    fun colors(context: Context, cfg: WidgetConfig, w: Float, h: Float): WidgetColors {
        val bg = SavingsStore.loadBackground(context, cfg.counter.bgFile)
        return if (bg != null) PictureColors.fromPicture(bg, w, h, Palettes.isDark(context)) else Palettes.resolve(context, cfg.palette)
    }

    /**
     * With [live] the value of a running timer is left out of the picture, because a ticking text is put there.
     * Pictures drawn for the settings and the pickers are not live and draw the value themselves.
     */
    fun render(context: Context, cfg: WidgetConfig, w: Int, h: Int, live: Boolean = false): Bitmap {
        val c = cfg.counter
        val bmp = Bitmap.createBitmap(max(w, 1), max(h, 1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bg = SavingsStore.loadBackground(context, c.bgFile)
        val col = if (bg != null) PictureColors.fromPicture(bg, w.toFloat(), h.toFloat(), Palettes.isDark(context)) else Palettes.resolve(context, cfg.palette)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val W = w.toFloat()
        val H = h.toFloat()
        val padX = H * SavingsRenderer.PAD
        val k = 0.2f + 0.8f * cfg.roundness.coerceIn(0f, 1f)
        val outerR = H * 0.14f * k
        val today = LocalDate.now()

        // card, with the chosen picture behind a tint so the text stays readable
        val card = RectF(0f, 0f, W, H)
        if (bg != null) {
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(card, outerR, outerR, Path.Direction.CW) })
            val shader = BitmapShader(bg, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val scale = max(W / bg.width, H / bg.height)
            shader.setLocalMatrix(Matrix().apply {
                setScale(scale, scale)
                postTranslate((W - bg.width * scale) / 2f, (H - bg.height * scale) / 2f)
            })
            paint.shader = shader
            canvas.drawRect(card, paint)
            paint.shader = null
            paint.color = (col.container and 0x00FFFFFF) or (0xAB shl 24)
            canvas.drawRect(card, paint)
            canvas.restore()
        } else {
            paint.color = col.container
            canvas.drawRoundRect(card, outerR, outerR, paint)
        }
        val soft = (col.fill and 0x00FFFFFF) or (if (bg != null) 0xCC shl 24 else 0xFF shl 24)
        val tert = (col.accent and 0x00FFFFFF) or (if (bg != null) 0xE0 shl 24 else 0xFF shl 24)

        // header: small label, counter name, emoji tile
        val tile = RectF(
            W - padX - H * SavingsRenderer.TILE, H * SavingsRenderer.TILE_TOP,
            W - padX, H * SavingsRenderer.TILE_TOP + H * SavingsRenderer.TILE,
        )
        SavingsRenderer.text(canvas, paint, "Counter", padX, H * 0.105f, H * 0.05f, col.content, 0.85f, Paint.Align.LEFT, false, W)
        SavingsRenderer.text(canvas, paint, c.name, padX, H * 0.215f, H * 0.085f, col.content, 1f, Paint.Align.LEFT, true, tile.left - padX - H * 0.04f)
        paint.color = tert
        val tileR = tile.width() * 0.28f * (0.4f + 0.6f * k)
        canvas.drawRoundRect(tile, tileR, tileR, paint)
        if (c.emoji.isNotBlank()) SavingsRenderer.drawEmoji(context, canvas, c.emoji, tile, c.monoEmoji, col.onAccent)

        // the big value: days, years/months/days, or the timer
        val maxW = W - 2 * padX
        val timer = if (c.format == CounterFormat.TIMER) c.timer() else null
        val drawnLive = live && timer != null && timer.running
        if (!drawnLive) {
            val value = timer?.text() ?: c.valueText(today)
            SavingsRenderer.text(canvas, paint, value, padX, H * VALUE_CY, H * VALUE_SIZE, col.content, 1f, Paint.Align.LEFT, true, maxW)
        }

        // the date, with the status tag after it
        val subY = H * 0.69f
        val sub = if (c.infinite) "since ${CounterConfig.shortDate(c.start)}" else "to ${CounterConfig.shortDate(c.target)}"
        val subSize = H * 0.05f
        paint.style = Paint.Style.FILL
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        paint.textSize = subSize
        val subW = min(paint.measureText(sub), maxW * 0.62f)
        SavingsRenderer.text(canvas, paint, sub, padX, subY, subSize, col.content, 1f, Paint.Align.LEFT, true, subW)
        val status = c.status(today)
        val pillH = H * 0.085f
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        paint.textSize = H * 0.043f
        val pillW = paint.measureText(status) + H * 0.07f
        val pillX = padX + subW + H * 0.03f
        if (pillX + pillW <= W - padX) {
            paint.color = tert
            canvas.drawRoundRect(RectF(pillX, subY - pillH / 2f, pillX + pillW, subY + pillH / 2f), pillH / 2f, pillH / 2f, paint)
            SavingsRenderer.text(canvas, paint, status, pillX + H * 0.035f, subY, H * 0.043f, col.onAccent, 1f, Paint.Align.LEFT, true, pillW)
        }

        // progress from the start to the target (a full line without a target)
        val barY = H * 0.785f
        val x1End = W - padX
        val barW = x1End - padX
        val frac = c.fraction(today)
        val fillEnd = if (frac > 0f) padX + max(frac * barW, H * 0.09f) else padX
        paint.color = col.content
        if (c.expressive) {
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            // thin track after the wave, with a small dot at its end
            paint.strokeWidth = H * 0.014f
            paint.color = soft
            val trackStart = min(fillEnd + H * 0.02f, x1End)
            canvas.drawLine(trackStart, barY, x1End, barY, paint)
            paint.style = Paint.Style.FILL
            paint.color = col.content
            paint.alpha = 220
            canvas.drawCircle(x1End - H * 0.009f, barY, H * 0.0062f, paint)
            paint.alpha = 255
            paint.style = Paint.Style.STROKE
            if (frac > 0f) {
                val path = Path()
                val amp = H * 0.0095f
                val lam = H * 0.094f
                path.moveTo(padX, barY)
                var x = padX
                while (x <= fillEnd) {
                    path.lineTo(x, barY + amp * sin(2.0 * PI * (x - padX) / lam).toFloat())
                    x += 1.5f
                }
                paint.strokeWidth = H * 0.017f
                paint.color = col.content
                canvas.drawPath(path, paint)
            }
            paint.style = Paint.Style.FILL
        } else {
            val t = H * 0.04f
            paint.style = Paint.Style.FILL
            paint.color = soft
            canvas.drawRoundRect(RectF(padX, barY - t / 2f, x1End, barY + t / 2f), t / 2f, t / 2f, paint)
            if (frac > 0f) {
                paint.color = col.content
                canvas.drawRoundRect(RectF(padX, barY - t / 2f, fillEnd, barY + t / 2f), t / 2f, t / 2f, paint)
            }
        }

        // bottom row: percent (or the infinity sign) and the days that have passed
        val left = if (c.infinite) "∞" else "${c.percent(today)}%"
        SavingsRenderer.text(canvas, paint, left, padX, H * 0.895f, H * 0.056f, col.content, 1f, Paint.Align.LEFT, true, W * 0.3f)
        val passed = c.passedDays(today)
        val right = "$passed ${if (passed == 1L) "day" else "days"} passed"
        SavingsRenderer.text(canvas, paint, right, W - padX, H * 0.895f, H * 0.05f, col.content, 1f, Paint.Align.RIGHT, true, W * 0.6f)
        return bmp
    }
}
