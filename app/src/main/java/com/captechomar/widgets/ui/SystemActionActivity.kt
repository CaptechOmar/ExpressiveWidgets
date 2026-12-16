package com.captechomar.widgets.ui

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import com.captechomar.widgets.data.TapAction
import com.captechomar.widgets.widgets.SearchIntents

/** The actions offered under "System actions" in the tap-action list. */
object SystemActions {
    data class Entry(val id: String, val label: String)

    val all = listOf(
        Entry("search", "Search (choose an app)"),
        Entry("assistant", "Assistant"),
        Entry("voice", "Voice search"),
        Entry("lens", "Google Lens"),
        Entry("incognito", "Incognito tab"),
        Entry("flashlight", "Toggle flashlight"),
        Entry("wifi", "Wi-Fi"),
        Entry("bluetooth", "Bluetooth"),
        Entry("data", "Mobile data"),
        Entry("sound", "Cycle sound mode"),
        Entry("battery", "Battery settings"),
    )

    fun action(context: Context, e: Entry) = TapAction.intent(
        Intent(context, SystemActionActivity::class.java).putExtra(SystemActionActivity.EXTRA, e.id), e.label,
    )
}

/** Runs one system action and closes. It has no screen. */
class SystemActionActivity : Activity() {
    private var paused = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when (val id = intent.getStringExtra(EXTRA)) {
            "search" -> chain(SearchIntents.search(this), false)
            "assistant" -> chain(SearchIntents.assistant(this), true)
            "voice" -> chain(SearchIntents.voice(), false)
            "lens" -> chain(SearchIntents.lens(this), false)
            "incognito" -> chain(SearchIntents.incognito(this), false)
            "flashlight" -> torch()
            "sound" -> { sound(); done() }
            "battery" -> {
                if (listOf(Intent(Intent.ACTION_POWER_USAGE_SUMMARY), Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)).none { tryStart(it) }) {
                    Toast.makeText(this, "Couldn't open that.", Toast.LENGTH_SHORT).show()
                }
                done()
            }
            "wifi", "bluetooth", "data" -> { settings(id); done() }
            else -> done()
        }
    }

    private fun done() {
        finish()
        overridePendingTransition(0, 0)
    }

    override fun onPause() {
        paused = true
        super.onPause()
    }

    private fun tryStart(i: Intent): Boolean = try {
        startActivity(Intent(i).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Throwable) {
        false
    }

    /** Starts the first intent that works; with [verify] a start that leaves this page unpaused counts as nothing opened. */
    private fun chain(tries: List<Intent>, verify: Boolean, from: Int = 0) {
        var i = from
        while (i < tries.size && !tryStart(tries[i])) i++
        if (i >= tries.size) {
            Toast.makeText(this, "Couldn't open that.", Toast.LENGTH_SHORT).show()
            done()
            return
        }
        if (!verify) { done(); return }
        val next = i + 1
        window.decorView.postDelayed({
            if (paused || isFinishing || next >= tries.size) done() else chain(tries, true, next)
        }, 700)
    }

    private fun settings(id: String) {
        // apps can't switch these on or off on current Android, so the system's own panel opens
        val tries = when (id) {
            "wifi" -> listOfNotNull(
                if (Build.VERSION.SDK_INT >= 30) Intent(Settings.Panel.ACTION_WIFI) else null,
                Intent(Settings.ACTION_WIFI_SETTINGS),
            )
            "bluetooth" -> listOf(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            else -> listOfNotNull(
                if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) else null,
                Intent(Settings.ACTION_DATA_ROAMING_SETTINGS),
                Intent(Settings.ACTION_WIRELESS_SETTINGS),
            )
        }
        if (tries.none { tryStart(it) }) Toast.makeText(this, "Couldn't open that.", Toast.LENGTH_SHORT).show()
    }

    private fun sound() {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val canSilence = (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).isNotificationPolicyAccessGranted
        val (mode, name) = when (am.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE to "Vibrate"
            AudioManager.RINGER_MODE_VIBRATE ->
                if (canSilence) AudioManager.RINGER_MODE_SILENT to "Silent" else AudioManager.RINGER_MODE_NORMAL to "Sound"
            else -> AudioManager.RINGER_MODE_NORMAL to "Sound"
        }
        try {
            am.ringerMode = mode
            Toast.makeText(this, name, Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) {
            Toast.makeText(this, "Couldn't change the sound mode.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun torch() {
        val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = try {
            cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        } catch (_: Throwable) {
            null
        }
        if (id == null) {
            Toast.makeText(this, "No flashlight on this device.", Toast.LENGTH_SHORT).show()
            done()
            return
        }
        // the callback reports the current state once as soon as it is registered
        var handled = false
        val cb = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId != id || handled) return
                handled = true
                cm.unregisterTorchCallback(this)
                try {
                    cm.setTorchMode(id, !enabled)
                } catch (_: CameraAccessException) {
                    Toast.makeText(this@SystemActionActivity, "Couldn't reach the flashlight.", Toast.LENGTH_SHORT).show()
                } catch (_: Throwable) {
                }
                done()
            }
        }
        val h = Handler(Looper.getMainLooper())
        cm.registerTorchCallback(cb, h)
        h.postDelayed({ if (!handled) { handled = true; cm.unregisterTorchCallback(cb); done() } }, 1500)
    }

    companion object {
        const val EXTRA = "system_action"
    }
}
