package com.captechomar.widgets.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.captechomar.widgets.data.MonoIcons
import com.captechomar.widgets.data.WidgetConfig
import kotlin.math.max
import kotlin.math.min

/** The three shapes a folder widget comes in. */
enum class FolderShape(val title: String) {
    TRIANGLE("Folder triangle"), SQUARE("Folder square"), FLOWER("Folder flower");

    /** How many apps are drawn in the folder; the 4 dots open the rest. */
    val capacity: Int get() = FolderRenderer.spec(this).slots.size
}

/**
 * Draws a folder widget: a big soft shape with a circle for each app (the app's monochrome icon in it) and four dots
 * that open the whole folder. The slots are measured from the reference pictures.
 */
object FolderRenderer {
    /** One thing in a folder: an app, or (for the pictures in the app) a built-in icon. */
    class Entry(val pkg: String? = null, @DrawableRes val iconRes: Int = 0)

    /** Positions as fractions of the shape's box, which is [aspect] wide for every 1 high; [diameter] is a fraction of its width. */
    class Spec(val aspect: Float, val slots: List<Pair<Float, Float>>, val dots: Pair<Float, Float>, val diameter: Float)

    private val TRIANGLE = Spec(
        aspect = 1.09f,
        slots = listOf(0.495f to 0.211f, 0.34f to 0.52f, 0.65f to 0.52f, 0.19f to 0.80f, 0.80f to 0.80f),
        dots = 0.495f to 0.80f, diameter = 0.252f,
    )
    private val SQUARE = Spec(
        aspect = 1.03f,
        slots = listOf(
            0.196f to 0.18f, 0.50f to 0.18f, 0.81f to 0.18f,
            0.196f to 0.49f, 0.50f to 0.49f, 0.81f to 0.49f,
            0.196f to 0.82f, 0.50f to 0.82f,
        ),
        dots = 0.81f to 0.82f, diameter = 0.254f,
    )
    // clockwise from the top
    private val FLOWER = Spec(
        aspect = 0.94f,
        slots = listOf(0.497f to 0.183f, 0.795f to 0.337f, 0.795f to 0.656f, 0.497f to 0.817f, 0.205f to 0.656f, 0.205f to 0.337f),
        dots = 0.497f to 0.50f, diameter = 0.27f,
    )

    fun spec(shape: FolderShape): Spec = when (shape) {
        FolderShape.TRIANGLE -> TRIANGLE
        FolderShape.SQUARE -> SQUARE
        FolderShape.FLOWER -> FLOWER
    }

    /** Where everything is in a widget [w] x [h] (any unit: pixels for drawing, dp for the tap targets). */
    class Placement(val box: RectF, val slots: List<RectF>, val dots: RectF)

    fun place(shape: FolderShape, w: Float, h: Float): Placement {
        val s = spec(shape)
        val bw = min(w, h * s.aspect) * 0.98f
        val bh = bw / s.aspect
        val left = (w - bw) / 2f
        val top = (h - bh) / 2f
        val d = s.diameter * bw
        fun at(p: Pair<Float, Float>): RectF {
            val cx = left + p.first * bw
            val cy = top + p.second * bh
            return RectF(cx - d / 2f, cy - d / 2f, cx + d / 2f, cy + d / 2f)
        }
        return Placement(RectF(left, top, left + bw, top + bh), s.slots.map(::at), at(s.dots))
    }

    fun render(context: Context, shape: FolderShape, cfg: WidgetConfig, w: Int, h: Int, entries: List<Entry>): Bitmap {
        val W = max(w, 1).toFloat()
        val H = max(h, 1).toFloat()
        val bmp = Bitmap.createBitmap(W.toInt(), H.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val col = Palettes.resolve(context, cfg.palette)
        val p = place(shape, W, H)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val box = p.box

        // the shape behind everything
        paint.color = col.container
        when (shape) {
            FolderShape.SQUARE -> canvas.drawRoundRect(box, box.width() * 0.12f, box.width() * 0.12f, paint)
            FolderShape.TRIANGLE -> {
                // a triangle a little bigger than its box: the rounded corners eat the difference
                val path = Path().apply {
                    moveTo(box.left + box.width() * 0.5f, box.top - box.height() * 0.07f)
                    lineTo(box.right + box.width() * 0.05f, box.bottom + box.height() * 0.045f)
                    lineTo(box.left - box.width() * 0.05f, box.bottom + box.height() * 0.045f)
                    close()
                }
                paint.pathEffect = CornerPathEffect(box.width() * 0.17f)
                canvas.drawPath(path, paint)
                paint.pathEffect = null
            }
            FolderShape.FLOWER -> {
                // six petals, one behind each slot, joined by a disc in the middle
                val petal = p.slots[0].width() / 2f + box.width() * 0.06f
                p.slots.forEach { canvas.drawCircle(it.centerX(), it.centerY(), petal, paint) }
                canvas.drawCircle(p.dots.centerX(), p.dots.centerY(), box.width() * 0.31f, paint)
            }
        }

        // a circle and the app's icon for each slot
        entries.take(p.slots.size).forEachIndexed { i, entry ->
            val r = p.slots[i]
            paint.color = col.track
            canvas.drawCircle(r.centerX(), r.centerY(), r.width() / 2f, paint)
            drawEntry(context, canvas, entry, r, col.content)
        }

        if (entries.isEmpty()) {
            paint.color = col.content
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            paint.textSize = box.width() * 0.085f
            val y = box.centerY() - (paint.ascent() + paint.descent()) / 2f
            canvas.drawText("Tap to", box.centerX(), y - paint.textSize * 0.6f, paint)
            canvas.drawText("choose apps", box.centerX(), y + paint.textSize * 0.6f, paint)
        } else {
            // the four dots that open the whole folder
            paint.color = col.fill
            val dot = p.dots.width() * 0.13f
            val off = p.dots.width() * 0.16f
            for (dx in intArrayOf(-1, 1)) for (dy in intArrayOf(-1, 1)) {
                canvas.drawCircle(p.dots.centerX() + dx * off, p.dots.centerY() + dy * off, dot, paint)
            }
        }
        return bmp
    }

    private fun drawEntry(context: Context, canvas: Canvas, entry: Entry, r: RectF, ink: Int) {
        if (entry.pkg != null) {
            MonoIcons.draw(context, canvas, entry.pkg, r.centerX(), r.centerY(), r.width(), ink)
        } else if (entry.iconRes != 0) {
            val d = ContextCompat.getDrawable(context, entry.iconRes)?.mutate() ?: return
            d.setTint(ink)
            val half = r.width() * 0.26f
            d.setBounds((r.centerX() - half).toInt(), (r.centerY() - half).toInt(), (r.centerX() + half).toInt(), (r.centerY() + half).toInt())
            d.draw(canvas)
        }
    }
}
