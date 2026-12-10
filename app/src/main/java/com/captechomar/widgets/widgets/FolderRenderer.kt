package com.captechomar.widgets.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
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

    /** The traced shape, see [FolderShapes]: its outline, the slot centres, the dots and their sizes, all fractions of the shape's box. */
    class Spec(
        val aspect: Float, val outline: FloatArray, val slots: List<Pair<Float, Float>>, val dots: Pair<Float, Float>,
        val diameter: Float, val dotRadius: Float, val dotOffset: Float,
    )

    fun spec(shape: FolderShape): Spec = when (shape) {
        FolderShape.TRIANGLE -> FolderShapes.TRIANGLE
        FolderShape.SQUARE -> FolderShapes.SQUARE
        FolderShape.FLOWER -> FolderShapes.FLOWER
    }

    /** The traced outline as a smooth closed curve (a Catmull-Rom spline through the traced points) in the box [box]. */
    fun outlinePath(shape: FolderShape, box: RectF): Path {
        val o = spec(shape).outline
        val n = o.size / 2
        fun x(i: Int) = box.left + o[2 * Math.floorMod(i, n)] * box.width()
        fun y(i: Int) = box.top + o[2 * Math.floorMod(i, n) + 1] * box.height()
        val path = Path()
        path.moveTo(x(0), y(0))
        for (i in 0 until n) {
            path.cubicTo(
                x(i) + (x(i + 1) - x(i - 1)) / 6f, y(i) + (y(i + 1) - y(i - 1)) / 6f,
                x(i + 1) - (x(i + 2) - x(i)) / 6f, y(i + 1) - (y(i + 2) - y(i)) / 6f,
                x(i + 1), y(i + 1),
            )
        }
        path.close()
        return path
    }

    /** Where everything is in a widget [w] x [h] (any unit: pixels for drawing, dp for the tap targets). */
    class Placement(val box: RectF, val slots: List<RectF>, val dots: RectF, val dotRadius: Float, val dotOffset: Float)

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
        return Placement(RectF(left, top, left + bw, top + bh), s.slots.map(::at), at(s.dots), s.dotRadius * bw, s.dotOffset * bw)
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
        canvas.drawPath(outlinePath(shape, box), paint)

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
            // Material You keeps its own dot colour; every other palette uses the savings widget's emoji tile colour
            paint.color = if (Palettes.isMaterialYou(context, cfg.palette)) col.fill else col.accent
            for (dx in intArrayOf(-1, 1)) for (dy in intArrayOf(-1, 1)) {
                canvas.drawCircle(p.dots.centerX() + dx * p.dotOffset, p.dots.centerY() + dy * p.dotOffset, p.dotRadius, paint)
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
