package com.captechomar.widgets.music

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
import com.captechomar.widgets.data.GadgetbridgeStore
import com.captechomar.widgets.data.OpenScq30Store
import com.captechomar.widgets.widgets.MusicKind
import com.captechomar.widgets.widgets.WidgetUpdater

/**
 * Notification access is what lets an app read other apps' media sessions.
 * While it is enabled the system keeps this service alive, so the widget updates live.
 */
class MediaListenerService : NotificationListenerService() {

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
        release()
        // some phones unbind the listener to save battery; ask the system to connect it again
        MediaAccess.requestRebind(this)
    }

    override fun onDestroy() {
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
        if (bitmap != null && !bitmap.isRecycled) {
            var h = bitmap.width * 31 + bitmap.height
            for (i in 0 until 8) {
                h = h * 31 + bitmap.getPixel((bitmap.width - 1) * i / 7, (bitmap.height - 1) * ((i * 5) % 8) / 7)
            }
            return "bmp:$h"
        }
        val uri = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: md.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
        return uri?.let { "uri:$it" }
    }

    private fun refresh() {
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
        if (sig != null) {
            if (sig != artSig || artOwnerKey != key) {
                val art = loadArt(md!!)
                if (art != null) {
                    MusicStore.saveArt(this, art)
                    artSig = sig
                    artOwnerKey = key
                    handler.removeCallbacks(clearRunnable)
                    pendingClearKey = ""
                }
            }
        } else if (artOwnerKey != key) {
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
        MusicStore.save(this, title, artist, pkg, isPlaying(controller))
        WidgetUpdater.updateKind(this, MusicKind)
    }

    private fun loadArt(md: MediaMetadata): Bitmap? {
        val bitmap = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        if (bitmap != null) return bitmap
        val uri = md.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: md.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
            ?: return null
        return try {
            val parsed = Uri.parse(uri)
            if (parsed.scheme == "content" || parsed.scheme == "file") {
                contentResolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it) }
            } else null
        } catch (_: Throwable) {
            null
        }
    }
}
