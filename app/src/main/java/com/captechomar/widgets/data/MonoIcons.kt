package com.captechomar.widgets.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build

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

    private fun iconOf(context: Context, pkg: String): Drawable? = try {
        val pm = context.packageManager
        val launch = pm.getLaunchIntentForPackage(pkg)
        (launch?.let { pm.getActivityIcon(it) }) ?: pm.getApplicationIcon(pkg)
    } catch (_: Throwable) {
        null
    }

    /** The app's normal coloured icon as a bitmap, for lists. */
    fun colorBitmap(context: Context, pkg: String, sizePx: Int): Bitmap? {
        val d = iconOf(context, pkg) ?: return null
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, sizePx, sizePx)
        d.draw(Canvas(bmp))
        return bmp
    }

    /**
     * Draws the icon of [pkg] centred on ([cx], [cy]) for a circle [diameter] wide. The monochrome layer is tinted
     * with [ink]; without one the normal icon is drawn clipped to a circle. Returns false when the app has no icon.
     */
    fun draw(context: Context, canvas: Canvas, pkg: String, cx: Float, cy: Float, diameter: Float, ink: Int): Boolean {
        val icon = iconOf(context, pkg) ?: return false
        val mono = if (Build.VERSION.SDK_INT >= 33 && icon is AdaptiveIconDrawable) icon.monochrome else null
        if (mono != null) {
            // the layer is drawn on the adaptive icon's 108 dp canvas; glyphs stay inside its 66 dp safe zone
            val d = (mono.constantState?.newDrawable() ?: mono).mutate()
            d.setTint(ink)
            val half = diameter / 2f
            d.setBounds((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt())
            d.draw(canvas)
            return true
        }
        val half = diameter * 0.34f
        val save = canvas.save()
        canvas.clipPath(Path().apply { addCircle(cx, cy, half, Path.Direction.CW) })
        icon.setBounds((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt())
        icon.draw(canvas)
        canvas.restoreToCount(save)
        return true
    }

    /** The glyph on its own, for Compose: a [sizePx] square with the icon centred in it. */
    fun glyph(context: Context, pkg: String, sizePx: Int, ink: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        draw(context, Canvas(bmp), pkg, sizePx / 2f, sizePx / 2f, sizePx.toFloat(), ink)
        return bmp
    }
}
