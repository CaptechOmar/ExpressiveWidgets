package com.captechomar.widgets.widgets

import android.graphics.Path
import android.graphics.RectF
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.graphics.shapes.RoundedPolygon

/** The Material Expressive shapes an app of the Apps bar can have as its background. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object BarShapes {
    class Entry(val id: String, val name: String, val polygon: RoundedPolygon)

    const val DEFAULT = "circle"

    val all: List<Entry> by lazy {
        listOf(
            Entry("circle", "Circle", MaterialShapes.Circle),
            Entry("square", "Square", MaterialShapes.Square),
            Entry("slanted", "Slanted", MaterialShapes.Slanted),
            Entry("arch", "Arch", MaterialShapes.Arch),
            Entry("fan", "Fan", MaterialShapes.Fan),
            Entry("arrow", "Arrow", MaterialShapes.Arrow),
            Entry("semicircle", "Semicircle", MaterialShapes.SemiCircle),
            Entry("oval", "Oval", MaterialShapes.Oval),
            Entry("pill", "Pill", MaterialShapes.Pill),
            Entry("triangle", "Triangle", MaterialShapes.Triangle),
            Entry("diamond", "Diamond", MaterialShapes.Diamond),
            Entry("clamshell", "Clamshell", MaterialShapes.ClamShell),
            Entry("pentagon", "Pentagon", MaterialShapes.Pentagon),
            Entry("gem", "Gem", MaterialShapes.Gem),
            Entry("sunny", "Sunny", MaterialShapes.Sunny),
            Entry("very_sunny", "Very sunny", MaterialShapes.VerySunny),
            Entry("cookie4", "Cookie 4", MaterialShapes.Cookie4Sided),
            Entry("cookie6", "Cookie 6", MaterialShapes.Cookie6Sided),
            Entry("cookie7", "Cookie 7", MaterialShapes.Cookie7Sided),
            Entry("cookie9", "Cookie 9", MaterialShapes.Cookie9Sided),
            Entry("cookie12", "Cookie 12", MaterialShapes.Cookie12Sided),
            Entry("ghostish", "Ghostish", MaterialShapes.Ghostish),
            Entry("clover4", "Clover 4", MaterialShapes.Clover4Leaf),
            Entry("clover8", "Clover 8", MaterialShapes.Clover8Leaf),
            Entry("burst", "Burst", MaterialShapes.Burst),
            Entry("soft_burst", "Soft burst", MaterialShapes.SoftBurst),
            Entry("boom", "Boom", MaterialShapes.Boom),
            Entry("soft_boom", "Soft boom", MaterialShapes.SoftBoom),
            Entry("flower", "Flower", MaterialShapes.Flower),
            Entry("puffy", "Puffy", MaterialShapes.Puffy),
            Entry("puffy_diamond", "Puffy diamond", MaterialShapes.PuffyDiamond),
            Entry("pixel_circle", "Pixel circle", MaterialShapes.PixelCircle),
            Entry("pixel_triangle", "Pixel triangle", MaterialShapes.PixelTriangle),
            Entry("bun", "Bun", MaterialShapes.Bun),
            Entry("heart", "Heart", MaterialShapes.Heart),
        )
    }

    fun byId(id: String?): Entry = all.firstOrNull { it.id == id } ?: all.first()

    /**
     * How far from its centre the shape's outline comes, as a fraction of its longer side: the radius of the biggest
     * circle that fits inside. Spiky shapes (boom, burst) are small here, round ones are 0.5.
     */
    fun innerRadius(polygon: RoundedPolygon): Float {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        val pts = ArrayList<FloatArray>()
        for (c in polygon.cubics) {
            for (i in 0..8) {
                val u = i / 8f; val v = 1f - u
                val x = v * v * v * c.anchor0X + 3 * v * v * u * c.control0X + 3 * v * u * u * c.control1X + u * u * u * c.anchor1X
                val y = v * v * v * c.anchor0Y + 3 * v * v * u * c.control0Y + 3 * v * u * u * c.control1Y + u * u * u * c.anchor1Y
                pts += floatArrayOf(x, y)
                if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y
            }
        }
        val cx = (l + r) / 2f; val cy = (t + b) / 2f
        var best = Float.MAX_VALUE
        for (p in pts) best = minOf(best, kotlin.math.hypot(p[0] - cx, p[1] - cy))
        return best / maxOf(r - l, b - t, 1e-4f)
    }

    /** The outline of [polygon] as a path that fits [box] (kept in proportion, centred in it). */
    fun path(polygon: RoundedPolygon, box: RectF): Path {
        val cubics = polygon.cubics
        // bounds from points along the curves: control points alone would overshoot
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (c in cubics) {
            for (i in 0..8) {
                val u = i / 8f; val v = 1f - u
                val x = v * v * v * c.anchor0X + 3 * v * v * u * c.control0X + 3 * v * u * u * c.control1X + u * u * u * c.anchor1X
                val y = v * v * v * c.anchor0Y + 3 * v * v * u * c.control0Y + 3 * v * u * u * c.control1Y + u * u * u * c.anchor1Y
                if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y
            }
        }
        val bw = (r - l).coerceAtLeast(1e-4f)
        val bh = (b - t).coerceAtLeast(1e-4f)
        val scale = minOf(box.width() / bw, box.height() / bh)
        val ox = box.centerX() - (l + r) / 2f * scale
        val oy = box.centerY() - (t + b) / 2f * scale
        val path = Path()
        var first = true
        for (c in cubics) {
            if (first) { path.moveTo(c.anchor0X * scale + ox, c.anchor0Y * scale + oy); first = false }
            path.cubicTo(
                c.control0X * scale + ox, c.control0Y * scale + oy,
                c.control1X * scale + ox, c.control1Y * scale + oy,
                c.anchor1X * scale + ox, c.anchor1Y * scale + oy,
            )
        }
        path.close()
        return path
    }
}
