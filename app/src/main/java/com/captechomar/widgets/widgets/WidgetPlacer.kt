package com.captechomar.widgets.widgets

import android.content.Context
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
 * Neither the launcher's density nor the size it reports can be trusted (a tablet launcher can run at another
 * density from this app, and the reported height can be a few percent off the real one), and before Android 12 a
 * RemoteViews can't be given anything but pixels. So the spot is expressed as fractions of the widget's real width
 * and height, which is exactly how the bitmap behind it is stretched: the margins around the slot in
 * widget_place.xml are sums of power-of-two layout weights, and the cells that add up to each margin are switched on.
 */
internal class WidgetPlacer(private val context: Context, private val w: Float, private val h: Float) {
    private fun RemoteViews.cells(ids: IntArray, n: Int) {
        ids.forEachIndexed { i, id -> if ((n shr i) and 1 == 1) setViewVisibility(id, View.VISIBLE) }
    }

    /** Adds [content] to the view [overlay] of [parent], covering the rectangle [r] (dp). */
    fun place(parent: RemoteViews, overlay: Int, r: RectF, content: RemoteViews) {
        val l = max(r.left, 0f)
        val t = max(r.top, 0f)
        val rt = min(r.right, w)
        val b = min(r.bottom, h)
        if (rt - l < 1f || b - t < 1f) return
        val v = RemoteViews(context.packageName, R.layout.widget_place)
        // margin weights, with the slot at SLOT: weight = fraction / slot fraction * SLOT
        val fw = (rt - l) / w
        val fh = (b - t) / h
        fun weight(margin: Float, size: Float, slot: Float) = (margin / size / slot * SLOT).roundToInt().coerceIn(0, MAX)
        v.cells(TOP, weight(t, h, fh))
        v.cells(BOTTOM, weight(h - b, h, fh))
        v.cells(LEFT, weight(l, w, fw))
        v.cells(RIGHT, weight(w - rt, w, fw))
        v.addView(R.id.place_slot, content)
        parent.addView(overlay, v)
    }

    private companion object {
        const val SLOT = 128f
        const val MAX = 1023
        val TOP = intArrayOf(R.id.pl_t0, R.id.pl_t1, R.id.pl_t2, R.id.pl_t3, R.id.pl_t4, R.id.pl_t5, R.id.pl_t6, R.id.pl_t7, R.id.pl_t8, R.id.pl_t9)
        val BOTTOM = intArrayOf(R.id.pl_b0, R.id.pl_b1, R.id.pl_b2, R.id.pl_b3, R.id.pl_b4, R.id.pl_b5, R.id.pl_b6, R.id.pl_b7, R.id.pl_b8, R.id.pl_b9)
        val LEFT = intArrayOf(R.id.pl_l0, R.id.pl_l1, R.id.pl_l2, R.id.pl_l3, R.id.pl_l4, R.id.pl_l5, R.id.pl_l6, R.id.pl_l7, R.id.pl_l8, R.id.pl_l9)
        val RIGHT = intArrayOf(R.id.pl_r0, R.id.pl_r1, R.id.pl_r2, R.id.pl_r3, R.id.pl_r4, R.id.pl_r5, R.id.pl_r6, R.id.pl_r7, R.id.pl_r8, R.id.pl_r9)
    }
}
