package com.captechomar.widgets.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.DisplayMetrics

/** An app that can be put in a folder. */
class LaunchableApp(val pkg: String, val label: String)

/**
 * The monochrome ("themed") icon of another app, the one launchers tint with Material You on Android 13+. An app
 * opts in by putting a `<monochrome>` layer in its adaptive icon. Apps without one (and every phone before Android
 * 13) fall back to the app's normal coloured icon, so a folder never has an empty slot.
 */
object MonoIcons {
    /** Every app with a launcher entry, sorted by name. Needs the launcher `<queries>` entry of the manifest. */
    fun launchable(context: Context): List<LaunchableApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { LaunchableApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }

    fun label(context: Context, pkg: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Throwable) {
        pkg
    }

    /** What opens the app, or null when it is gone (uninstalled) or has no launcher entry. */
    fun launchIntent(context: Context, pkg: String): Intent? =
        context.packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * The app's own launcher icon, read from the app's resources. Asking the package manager instead would give the
     * icon the phone's theme or icon pack swapped in, which has no monochrome layer and is not the app's own.
     */
    private fun iconOf(context: Context, pkg: String): Drawable? {
        val pm = context.packageManager
        try {
            val info = pm.getLaunchIntentForPackage(pkg)?.let { pm.resolveActivity(it, 0)?.activityInfo }
            val app = info?.applicationInfo ?: pm.getApplicationInfo(pkg, 0)
            val id = info?.iconResource?.takeIf { it != 0 } ?: app.icon
            if (id != 0) {
                pm.getResourcesForApplication(app).getDrawableForDensity(id, DisplayMetrics.DENSITY_XXXHIGH, null)?.let { return it }
            }
        } catch (_: Throwable) {
        }
        return try {
            pm.getApplicationIcon(pkg)
        } catch (_: Throwable) {
            null
        }
    }

    /** The app's normal coloured icon as a bitmap, for lists. */
    fun colorBitmap(context: Context, pkg: String, sizePx: Int): Bitmap? {
        val d = iconOf(context, pkg) ?: return null
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, sizePx, sizePx)
        d.draw(Canvas(bmp))
        return bmp
    }

    /** The adaptive icon's canvas is 108 dp wide with a 72 dp circle visible; the glyph is drawn this much bigger than its circle. */
    private const val CANVAS = 1.1f

    /**
     * Draws the icon of [pkg] filled with [ink], centred on ([cx], [cy]) in a circle [diameter] wide. The icon's
     * monochrome layer is used when it has one. Without one (and before Android 13) a solid silhouette is made from
     * the icon itself, so every app gets the same single-colour glyph. Returns false when the app has no icon.
     */
    fun draw(context: Context, canvas: Canvas, pkg: String, cx: Float, cy: Float, diameter: Float, ink: Int): Boolean {
        val icon = iconOf(context, pkg) ?: return false
        val half = diameter * CANVAS / 2f
        val mono = if (Build.VERSION.SDK_INT >= 33 && icon is AdaptiveIconDrawable) icon.monochrome else null
        if (mono != null) {
            val d = (mono.constantState?.newDrawable() ?: mono).mutate()
            d.setTint(ink)
            d.setBounds((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt())
            d.draw(canvas)
            return true
        }
        val mask = silhouette(icon, ink)
        canvas.drawBitmap(mask, null, RectF(cx - half, cy - half, cx + half, cy + half), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return true
    }

    /**
     * A single-colour version of an icon with no monochrome layer, on the same 108 dp canvas as one. The shape is the
     * foreground layer's own outline; when that fills the whole icon (a full-bleed picture) the shape is whatever
     * differs from the icon's background colour instead.
     */
    private fun silhouette(icon: Drawable, ink: Int): Bitmap {
        val size = 216
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (icon is AdaptiveIconDrawable) {
            val layer = icon.foreground ?: icon
            layer.setBounds(0, 0, size, size)
            layer.draw(canvas)
        } else {
            // an icon without layers is drawn in the middle 72/108 of the canvas, like the visible part of an adaptive one
            val pad = size / 6
            icon.setBounds(pad, pad, size - pad, size - pad)
            icon.draw(canvas)
        }
        val px = IntArray(size * size)
        bmp.getPixels(px, 0, size, 0, 0, size, size)

        // how much of the visible circle's square the picture covers
        val lo = size / 6
        val hi = size - lo
        var opaque = 0
        var total = 0
        for (y in lo until hi) for (x in lo until hi) {
            total++
            if (px[y * size + x] ushr 24 > 230) opaque++
        }
        val ring = IntArray(size * size)
        val ink3 = ink and 0x00FFFFFF
        if (opaque.toFloat() / total < 0.8f) {
            for (i in px.indices) ring[i] = ink3 or (((px[i] ushr 24) * (ink ushr 24) / 255) shl 24)
        } else {
            // the background is the most common colour along the edge of the visible area
            val counts = HashMap<Int, Int>()
            for (t in lo until hi step 2) for (q in 0 until 4) {
                val c = intArrayOf(px[(lo + q) * size + t], px[(hi - 1 - q) * size + t], px[t * size + lo + q], px[t * size + hi - 1 - q])
                for (v in c) { val k = quantize(v); counts[k] = (counts[k] ?: 0) + 1 }
            }
            val bg = counts.maxByOrNull { it.value }?.key ?: 0
            val br = bg shr 16 and 0xFF
            val bgG = bg shr 8 and 0xFF
            val bb = bg and 0xFF
            for (i in px.indices) {
                val c = px[i]
                val dr = (c shr 16 and 0xFF) - br
                val dg = (c shr 8 and 0xFF) - bgG
                val db = (c and 0xFF) - bb
                val dist = Math.sqrt((dr * dr + dg * dg + db * db).toDouble()).toFloat()
                val a = ((dist - 30f) / 90f).coerceIn(0f, 1f) * (c ushr 24) / 255f
                ring[i] = ink3 or ((a * (ink ushr 24)).toInt().coerceIn(0, 255) shl 24)
            }
        }
        bmp.setPixels(ring, 0, size, 0, 0, size, size)
        return bmp
    }

    /** Groups similar colours so that anti-aliasing and gradients don't split the background into many. */
    private fun quantize(c: Int): Int = ((c shr 16 and 0xFF) / 16 * 16 shl 16) or ((c shr 8 and 0xFF) / 16 * 16 shl 8) or (c and 0xFF) / 16 * 16

    /** The glyph on its own, for Compose: a [sizePx] square with the icon centred in it. */
    fun glyph(context: Context, pkg: String, sizePx: Int, ink: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        draw(context, Canvas(bmp), pkg, sizePx / 2f, sizePx / 2f, sizePx.toFloat(), ink)
        return bmp
    }
}
