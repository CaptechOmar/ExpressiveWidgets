package com.captechomar.widgets.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.app.NotificationManagerCompat
import java.io.File
import kotlin.math.max

data class MusicState(
    val title: String,
    val artist: String,
    val packageName: String?,
    val playing: Boolean,
    val art: Bitmap?,
    /** Where the track was when it was last saved, how long it is, and when that was (the position moves on from there while playing). */
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val savedAt: Long = 0,
) {
    /** The position now, moved on by the time since it was saved when the track is playing. */
    fun positionNow(): Long {
        val p = positionMs + if (playing && savedAt > 0) System.currentTimeMillis() - savedAt else 0L
        return if (durationMs > 0) p.coerceIn(0L, durationMs) else p.coerceAtLeast(0L)
    }
}

/** Last known playback state, written by [MediaListenerService] and read when drawing the widget. */
object MusicStore {
    private fun sp(context: Context) =
        context.applicationContext.getSharedPreferences("music_state", Context.MODE_PRIVATE)

    private fun artFile(context: Context) = File(context.applicationContext.filesDir, "music_art.png")

    fun save(context: Context, title: String, artist: String, packageName: String?, playing: Boolean) {
        sp(context).edit()
            .putBoolean("has_state", true)
            .putString("title", title)
            .putString("artist", artist)
            .putString("pkg", packageName)
            .putBoolean("playing", playing)
            .apply()
    }

    fun saveProgress(context: Context, positionMs: Long, durationMs: Long) {
        sp(context).edit().putLong("pos", positionMs).putLong("dur", durationMs).putLong("pos_at", System.currentTimeMillis()).apply()
    }

    /** Nothing is playing any more; the last track stays visible but is no longer shown as playing. */
    fun markStopped(context: Context) {
        sp(context).edit().putBoolean("playing", false).apply()
    }

    fun hasArt(context: Context) = artFile(context).exists()

    fun saveArt(context: Context, bitmap: Bitmap?) {
        val file = artFile(context)
        if (bitmap == null) {
            file.delete()
            return
        }
        try {
            val scale = 512f / max(bitmap.width, bitmap.height)
            val out = if (scale < 1f) {
                Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
            } else bitmap
            file.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } catch (_: Throwable) {
        }
    }

    fun load(context: Context): MusicState? {
        val sp = sp(context)
        if (!sp.getBoolean("has_state", false)) return null
        val art = try {
            artFile(context).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
        } catch (_: Throwable) {
            null
        }
        return MusicState(
            title = sp.getString("title", "") ?: "",
            artist = sp.getString("artist", "") ?: "",
            packageName = sp.getString("pkg", null),
            playing = sp.getBoolean("playing", false),
            art = art,
            positionMs = sp.getLong("pos", 0L),
            durationMs = sp.getLong("dur", 0L),
            savedAt = sp.getLong("pos_at", 0L),
        )
    }
}

object MediaAccess {
    private const val PREFS = "music_rebind"

    /**
     * Asks Android to bind the media listener again if notification access is on but the service isn't running. Some
     * phones and tablets ignore that, so when it is still not running (at most every 10 minutes) the service is switched
     * off and on, which makes the system bind it again.
     */
    fun requestRebind(context: Context) {
        try {
            if (!isEnabled(context)) return
            val app = context.applicationContext
            android.service.notification.NotificationListenerService.requestRebind(
                android.content.ComponentName(app, MediaListenerService::class.java),
            )
            val sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            if (!MediaListenerService.alive && now - sp.getLong("last", 0L) > 10 * 60 * 1000L) {
                sp.edit().putLong("last", now).apply()
                forceRebind(app)
            }
        } catch (_: Throwable) {
        }
    }

    /** Switches the listener component off and on again, then asks for a rebind. */
    fun forceRebind(context: Context) {
        try {
            val app = context.applicationContext
            val cn = android.content.ComponentName(app, MediaListenerService::class.java)
            val pm = app.packageManager
            pm.setComponentEnabledSetting(cn, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, android.content.pm.PackageManager.DONT_KILL_APP)
            pm.setComponentEnabledSetting(cn, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED, android.content.pm.PackageManager.DONT_KILL_APP)
            android.service.notification.NotificationListenerService.requestRebind(cn)
            MusicDiag.listener(app, "reconnect requested")
        } catch (_: Throwable) {
        }
    }

    fun isEnabled(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
}
