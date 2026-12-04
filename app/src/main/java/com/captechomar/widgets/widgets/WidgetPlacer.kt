package com.captechomar.widgets.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.view.View
import android.widget.RemoteViews
import com.captechomar.widgets.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Puts views at a spot of a widget, given in dp of a [w] x [h] dp widget.
 *
 * The launcher that shows a widget may use a different screen density from this app, and before Android 12 a
 * RemoteViews can only be given pixels, so any padding worked out here lands in the wrong place. Instead the spot is
 * made from transparent images whose width:height proportions are set to the wanted margins; the launcher sizes
 * them from the real widget, so the result is right at any density. See widget_place.xml.
 */
internal class WidgetPlacer(private val context: Context, private val w: Float, private val h: Float) {
    private val cache = HashMap<Long, Bitmap>()

    /** A blank image with the proportions a:b. */
    private fun blank(a: Float, b: Float): Bitmap {
        val m = max(a, b)
        val bw = (a / m * SIDE).roundToInt().coerceAtLeast(1)
        val bh = (b / m * SIDE).roundToInt().coerceAtLeast(1)
        return cache.getOrPut((bw.toLong() shl 32) or bh.toLong()) { Bitmap.createBitmap(bw, bh, Bitmap.Config.ALPHA_8) }
    }

    private fun RemoteViews.margin(id: Int, a: Float, b: Float) {
        if (a < 0.5f || b < 0.5f) setViewVisibility(id, View.GONE) else setImageViewBitmap(id, blank(a, b))
    }

    /** Adds [content] to the view [overlay] of [parent], covering the rectangle [r] (dp). */
    fun place(parent: RemoteViews, overlay: Int, r: RectF, content: RemoteViews) {
        val l = max(r.left, 0f)
        val t = max(r.top, 0f)
        val rt = min(r.right, w)
        val b = min(r.bottom, h)
        if (rt - l < 1f || b - t < 1f) return
        val v = RemoteViews(context.packageName, R.layout.widget_place)
        val rowH = b - t
        v.margin(R.id.sp_top, w, t)
        v.margin(R.id.sp_bottom, w, h - b)
        v.margin(R.id.sp_left, l, rowH)
        v.margin(R.id.sp_right, w - rt, rowH)
        v.addView(R.id.place_slot, content)
        parent.addView(overlay, v)
    }

    private companion object {
        const val SIDE = 400f
    }
}
