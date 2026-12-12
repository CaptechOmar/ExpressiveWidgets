package com.captechomar.widgets.music

import android.app.Notification
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.graphics.drawable.toBitmap
import com.captechomar.widgets.data.GadgetbridgeStore
import com.captechomar.widgets.data.OpenScq30Store
import com.captechomar.widgets.widgets.MusicKind
import com.captechomar.widgets.widgets.WidgetUpdater
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Notification access is what lets an app read other apps' media sessions.
 * While it is enabled the system keeps this service alive, so the widget updates live.
 */
class MediaListenerService : NotificationListenerService() {

    companion object {
        /** True while the system has this listener bound; false means the widget gets no updates. */
        @Volatile var alive = false
    }

    private var manager: MediaSessionManager? = null
    private var tracked: List<MediaController> = emptyList()
    private var currentKey = ""
    private var lastPkg: String? = null
    /** Identity of the cover that is saved right now (a fingerprint of the bitmap, or its address). */
    private var artSig: String? = null
    /** The track the saved cover belongs to, and the track whose "no cover" timer is already running. */
    private var artOwnerKey = ""
    private var pendingClearKey = ""
    private val clearRunnable = Runnable {
        if (pendingClearKey == currentKey) {
            MusicStore.saveArt(this, null)
            artSig = null
            artOwnerKey = currentKey
            WidgetUpdater.updateKind(this, MusicKind)
        }
        pendingClearKey = ""
    }
    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    /** The cover address that is being downloaded right now. */
    private var downloading: String? = null

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
        override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
        override fun onSessionDestroyed() = refresh()
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        track(controllers.orEmpty())
    }

    // ---- Gadgetbridge: its connection notification carries each device's battery level ----

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        GadgetbridgeStore.onPosted(this, sbn)
        OpenScq30Store.onPosted(this, sbn)
        // some players only put the cover in their notification: look again when the player's notification changes
        if (sbn != null && sbn.packageName == lastPkg && isMediaNotification(sbn)) handler.post { refresh() }
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification?,
        rankingMap: NotificationListenerService.RankingMap?,
        reason: Int,
    ) {
        // swiping the notification away or tapping it does not mean the device went away
        if (reason == NotificationListenerService.REASON_CANCEL || reason == NotificationListenerService.REASON_CLICK) return
        GadgetbridgeStore.onRemoved(this, sbn)
        OpenScq30Store.onRemoved(this, sbn, try { activeNotifications } catch (_: Throwable) { null })
    }

    override fun onListenerConnected() {
        alive = true
        MusicDiag.listener(this, "connected")
        try {
            GadgetbridgeStore.rescan(this, activeNotifications)
            OpenScq30Store.rescan(this, activeNotifications)
        } catch (_: Throwable) {
        }
        val m = getSystemService(MediaSessionManager::class.java) ?: return
        manager = m
        val component = ComponentName(this, MediaListenerService::class.java)
        try {
            m.addOnActiveSessionsChangedListener(sessionsListener, component)
            track(m.getActiveSessions(component))
        } catch (_: SecurityException) {
        }
    }

    override fun onListenerDisconnected() {
        alive = false
        MusicDiag.listener(this, "disconnected by the system")
        release()
        // some phones unbind the listener to save battery; ask the system to connect it again
        MediaAccess.requestRebind(this)
    }

    override fun onDestroy() {
        alive = false
        release()
        super.onDestroy()
    }

    private fun release() {
        tracked.forEach { it.unregisterCallback(callback) }
        tracked = emptyList()
        try {
            manager?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Throwable) {
        }
    }

    private fun track(controllers: List<MediaController>) {
        tracked.forEach { it.unregisterCallback(callback) }
        tracked = controllers
        tracked.forEach { it.registerCallback(callback) }
        refresh()
    }

    private fun isPlaying(c: MediaController): Boolean = when (c.playbackState?.state) {
        PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING,
        PlaybackState.STATE_FAST_FORWARDING, PlaybackState.STATE_REWINDING,
        PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
        PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM -> true
        else -> false
    }

    /** A cheap fingerprint of the cover in [md], so a changed cover is noticed even when the title is the same. */
    private fun artSignature(md: MediaMetadata): String? {
        val bitmap = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        if (bitmap != null && !bitmap.isRecycled) return "bmp:${fingerprint(bitmap)}"
        val uri = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: md.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
        return uri?.let { "uri:$it" }
    }

    private fun fingerprint(bitmap: Bitmap): Int = try {
        var h = bitmap.width * 31 + bitmap.height
        for (i in 0 until 8) {
            h = h * 31 + bitmap.getPixel((bitmap.width - 1) * i / 7, (bitmap.height - 1) * ((i * 5) % 8) / 7)
        }
        h
    } catch (_: Throwable) {
        // a bitmap whose pixels can't be read (hardware bitmaps): tell covers apart by identity instead
        System.identityHashCode(bitmap)
    }

    private fun isMediaNotification(sbn: StatusBarNotification): Boolean =
        sbn.notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION) || sbn.notification.category == Notification.CATEGORY_TRANSPORT

    /** The cover in the player's own notification (its large icon), for players that don't put one in the media session. */
    @Suppress("DEPRECATION")
    private fun notificationArt(pkg: String): Bitmap? = try {
        activeNotifications.orEmpty().firstOrNull { it.packageName == pkg && isMediaNotification(it) }?.let { sbn ->
            val n = sbn.notification
            val bmp = n.getLargeIcon()?.loadDrawable(this)?.toBitmap() ?: (n.extras.getParcelable(Notification.EXTRA_LARGE_ICON) as? Bitmap)
            bmp?.takeIf { it.width >= 96 && it.height >= 96 }
        }
    } catch (_: Throwable) {
        null
    }

    private fun useArt(art: Bitmap, sig: String, key: String) {
        MusicStore.saveArt(this, art)
        artSig = sig
        artOwnerKey = key
        handler.removeCallbacks(clearRunnable)
        pendingClearKey = ""
    }

    /** A cover given as a web address: downloaded in the background and shown if the track is still the same. */
    private fun fetchRemoteArt(uri: String, key: String) {
        if (downloading == uri) return
        downloading = uri
        executor.execute {
            val bmp = download(uri)
            handler.post {
                downloading = null
                if (currentKey != key) return@post
                MusicDiag.cover(this, if (bmp != null) "web link downloaded" else "web link could not be downloaded")
                if (bmp != null) {
                    useArt(bmp, "uri:$uri", key)
                } else if (artOwnerKey != key) {
                    // it can't be fetched: don't keep showing the cover of an earlier track
                    MusicStore.saveArt(this, null)
                    artSig = null
                    artOwnerKey = key
                }
                WidgetUpdater.updateKind(this, MusicKind)
            }
        }
    }

    private fun download(uri: String): Bitmap? {
        // https first (cleartext traffic is blocked on newer Android), then the address as it was given
        val candidates = listOfNotNull(if (uri.startsWith("http://")) "https://" + uri.removePrefix("http://") else null, uri)
        for (address in candidates) {
            try {
                val c = URL(address).openConnection() as HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 8000
                try {
                    if (c.responseCode != 200 || c.contentLengthLong > 12_000_000L) continue
                    val bmp = c.inputStream.use { BitmapFactory.decodeStream(it) }
                    if (bmp != null) return bmp
                } finally {
                    c.disconnect()
                }
            } catch (_: Throwable) {
            }
        }
        return null
    }

    /** While something plays, the player widget's time and progress line are redrawn every few seconds. */
    private var ticking = false
    private val tickRunnable = Runnable {
        ticking = false
        if (tracked.any { isPlaying(it) }) {
            WidgetUpdater.updateKind(this, com.captechomar.widgets.widgets.MusicPlayerKind)
            scheduleTick(true)
        }
    }

    private fun scheduleTick(playing: Boolean) {
        if (!playing || ticking) return
        val awm = android.appwidget.AppWidgetManager.getInstance(this)
        val any = awm.getAppWidgetIds(android.content.ComponentName(this, com.captechomar.widgets.widgets.MusicPlayerKind.providerClass)).isNotEmpty()
        if (!any) return
        ticking = true
        handler.postDelayed(tickRunnable, 3000)
    }

    private fun refresh() {
        try {
            refreshNow()
        } catch (t: Throwable) {
            MusicDiag.error(this, "refresh", t)
        }
    }

    private fun refreshNow() {
        // the session that is playing wins; otherwise the most recent one that actually has metadata
        val controller = tracked.firstOrNull { isPlaying(it) }
            ?: tracked.firstOrNull { it.metadata != null }
            ?: tracked.firstOrNull()
        if (controller == null) {
            // nothing is running any more: keep the last track on show, but not as playing
            MusicStore.markStopped(this)
            WidgetUpdater.updateKind(this, MusicKind)
            return
        }
        val md = controller.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
        val pkg = controller.packageName

        val key = "$pkg|$title|$artist"
        if (key != currentKey) {
            // a new track: forget any "no cover" timer that belonged to the old one
            handler.removeCallbacks(clearRunnable)
            pendingClearKey = ""
        }
        currentKey = key
        val appChanged = pkg != lastPkg
        lastPkg = pkg

        val sig = md?.let { artSignature(it) }
        var artFound = sig != null && sig == artSig && artOwnerKey == key
        var source = if (artFound) "same cover as before" else "no cover"
        if (!artFound && md != null && sig != null) {
            val art = loadArt(md)
            if (art != null) {
                useArt(art, sig, key)
                artFound = true
                source = "image from the player"
            } else {
                val remote = remoteArtUri(md)
                if (remote != null) {
                    // a web address: another app's old cover can't be right while the new one is on its way
                    if (appChanged && artOwnerKey != key) {
                        MusicStore.saveArt(this, null)
                        artSig = null
                    }
                    fetchRemoteArt(remote, key)
                    artFound = true
                    source = "web link, downloading"
                }
            }
        }
        if (!artFound) {
            val fromNotification = notificationArt(pkg)
            if (fromNotification != null) {
                val nsig = "notif:${fingerprint(fromNotification)}"
                if (nsig != artSig || artOwnerKey != key) useArt(fromNotification, nsig, key)
                artFound = true
                source = "notification image"
            }
        }
        // no cover anywhere: never keep the cover of an earlier track on show for good
        if (!artFound && artOwnerKey != key) {
            if (appChanged) {
                // another app: the old cover can't be right, so drop it at once
                MusicStore.saveArt(this, null)
                artSig = null
                artOwnerKey = key
            } else if (pendingClearKey != key) {
                // same app, next track: keep the old cover (and its colors) for a moment in case the new one is on its way
                pendingClearKey = key
                handler.postDelayed(clearRunnable, 3000)
            }
        }
        MusicDiag.refresh(this, "$pkg · \"$title\" · ${if (isPlaying(controller)) "playing" else "not playing"}")
        MusicDiag.cover(this, source)
        MusicStore.save(this, title, artist, pkg, isPlaying(controller))
        MusicStore.saveProgress(
            this, controller.playbackState?.position?.takeIf { it >= 0 } ?: 0L,
            md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
        )
        WidgetUpdater.updateKind(this, MusicKind)
        scheduleTick(isPlaying(controller))
    }

    private fun artUri(md: MediaMetadata): String? =
        md.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: md.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)

    private fun remoteArtUri(md: MediaMetadata): String? =
        artUri(md)?.takeIf { it.startsWith("http://") || it.startsWith("https://") }

    private fun loadArt(md: MediaMetadata): Bitmap? {
        val bitmap = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        if (bitmap != null) return bitmap
        val uri = artUri(md) ?: return null
        if (uri.startsWith("http://") || uri.startsWith("https://")) return null
        return try {
            // content://, file:// and android.resource:// all open through the content resolver
            contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) }
        } catch (_: Throwable) {
            null
        }
    }
}
